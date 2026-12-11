package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.StructureExits
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.CandleSeries
import kotlin.math.max

/**
 * Bar-by-bar replay of a strategy on one symbol's CLOSED bars, through the very same [Condition]
 * code the live alerts use — so a backtest win is a real win for these rules.
 *
 * Rules: enter at the close of a signal bar; stop = stopAtr × ATR(14); target = targetR × risk;
 * one trade at a time; if a bar touches both stop and target we assume the STOP hit first
 * (conservative); after maxBars the trade is closed at that bar's close.
 */
object Backtester {

    /** Typical round-trip cost (taker fees or spread) per market, % of price. */
    fun costPct(market: MarketClass): Double = when (market) {
        MarketClass.CRYPTO_SPOT -> 0.20     // 0.1% taker fee each way
        MarketClass.CRYPTO_FUT -> 0.10      // 0.05% each way
        MarketClass.FOREX -> 0.012          // ~1–1.5 pip spread on majors
        MarketClass.METALS -> 0.035         // gold ~30–40 cents spread
        MarketClass.SYNTHETICS -> 0.03
        MarketClass.INDICES -> 0.02         // ~1-3 pt spread on US30/US100/GER40
    }

    /**
     * v2.2 — the same, but for an instrument that pays exchange fees instead of a broker spread:
     * Bybit's gold/silver perps cost ~0.10% round trip, not the 0.035% spot-metal spread.
     */
    fun costPct(inst: Instrument): Double =
        if (inst.feed == FeedId.BYBIT) 0.10 else costPct(inst.market)

    data class Trade(val entryBar: Int, val exitBar: Int, val r: Double)

    data class Result(
        val trades: Int,
        val wins: Int,
        val winRate: Double,
        val profitFactor: Double,
        val expectancyR: Double,
        val totalR: Double,
        val maxDrawdownR: Double,
        val bars: Int,
        /** The entry conditions are all true on the most recent closed bar. */
        val signalNow: Boolean,
        /** Trades that started in the most recent third of the data, and their average R. */
        val recentTrades: Int = 0,
        val recentExpectancyR: Double = 0.0,
        /** Round-trip trading cost assumed, as a % of price. */
        val costPct: Double = 0.0,
        /** v1.20 — running total in R after each trade, for the equity curve. */
        val curve: List<Double> = emptyList(),
    )

    /** All conditions true at once (AND). */
    fun entries(s: CandleSeries, conditions: List<Condition>): BooleanArray {
        if (conditions.isEmpty()) return BooleanArray(s.size)
        val acc = BooleanArray(s.size) { true }
        for (c in conditions) {
            val sig = c.signal(s)
            for (i in acc.indices) acc[i] = acc[i] && sig[i]
        }
        return acc
    }

    /**
     * [costPct] = round-trip cost (fees + spread) as a % of price; it is taken off every trade's R
     * (cost ÷ risk), so tight-stop scalps pay for their many small trades.
     */
    fun trades(
        s: CandleSeries, conditions: List<Condition>, direction: Direction, stopAtr: Double, targetR: Double, maxBars: Int,
        costPct: Double = 0.0,
    ): List<Trade> {
        val n = s.size
        if (n < 3 || conditions.isEmpty()) return emptyList()
        val signal = entries(s, conditions)
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        // A structure strategy (e.g. the Fib pullback) brings its own stop and target per bar.
        val structCond = conditions.firstNotNullOfOrNull { it as? StructureExits }
        val structure = structCond?.exits(s)
        // v1.16: an exit that is a condition (e.g. Stochastic reaches 80) instead of a price target
        val exitSig = structCond?.exitWhen()?.signal(s)
        val out = ArrayList<Trade>()
        var i = 0
        while (i < n - 1) {
            if (!signal[i] || !Series.defined(atr[i]) || atr[i] <= 0.0) { i++; continue }
            val entry = s.closes[i]
            val long = direction == Direction.LONG
            val stop: Double
            val target: Double
            if (structure != null) {
                stop = structure.first[i]
                target = structure.second[i]
                val sane = stop.isFinite() && (if (long) stop < entry else stop > entry) &&
                    (exitSig != null || target.isFinite() && (if (long) target > entry else target < entry))
                if (!sane) { i++; continue }
            } else {
                stop = if (long) entry - stopAtr * atr[i] else entry + stopAtr * atr[i]
                target = if (long) entry + targetR * stopAtr * atr[i] else entry - targetR * stopAtr * atr[i]
            }
            val risk = kotlin.math.abs(entry - stop)
            val rTarget = if (target.isFinite()) kotlin.math.abs(target - entry) / risk else 0.0
            var exit = -1
            var r = 0.0
            val last = minOf(n - 1, i + maxBars)
            for (j in i + 1..last) {
                val hitStop = if (long) s.lows[j] <= stop else s.highs[j] >= stop
                val hitTarget = exitSig == null && (if (long) s.highs[j] >= target else s.lows[j] <= target)
                if (hitStop) { exit = j; r = -1.0; break }
                if (hitTarget) { exit = j; r = rTarget; break }
                if (exitSig != null && exitSig[j]) {
                    exit = j
                    r = (if (long) s.closes[j] - entry else entry - s.closes[j]) / risk
                    break
                }
            }
            if (exit < 0) {
                if (last == n - 1 && last - i < maxBars) break   // still open at the end of the data: don't count it
                exit = last
                r = (if (long) s.closes[exit] - entry else entry - s.closes[exit]) / risk
            }
            val cost = entry * costPct / 100.0 / risk
            out += Trade(i, exit, r - cost)
            i = exit + 1
        }
        return out
    }

    fun run(
        s: CandleSeries, conditions: List<Condition>, direction: Direction, stopAtr: Double, targetR: Double, maxBars: Int,
        costPct: Double = 0.0,
    ): Result {
        val list = trades(s, conditions, direction, stopAtr, targetR, maxBars, costPct)
        val recent = list.filter { it.entryBar >= s.size * 2 / 3 }
        val wins = list.count { it.r > 0 }
        val grossWin = list.filter { it.r > 0 }.sumOf { it.r }
        val grossLoss = -list.filter { it.r < 0 }.sumOf { it.r }
        var equity = 0.0
        var peak = 0.0
        var dd = 0.0
        val curve = ArrayList<Double>(list.size)
        for (t in list) {
            equity += t.r
            curve += equity
            peak = max(peak, equity)
            dd = max(dd, peak - equity)
        }
        val signalNow = s.size > 0 && conditions.isNotEmpty() && entries(s, conditions)[s.size - 1]
        return Result(
            trades = list.size,
            wins = wins,
            winRate = if (list.isEmpty()) 0.0 else wins.toDouble() / list.size,
            profitFactor = when {
                grossLoss > 0 -> grossWin / grossLoss
                grossWin > 0 -> 99.0
                else -> 0.0
            },
            expectancyR = if (list.isEmpty()) 0.0 else list.sumOf { it.r } / list.size,
            totalR = list.sumOf { it.r },
            maxDrawdownR = dd,
            bars = s.size,
            signalNow = signalNow,
            recentTrades = recent.size,
            recentExpectancyR = if (recent.isEmpty()) 0.0 else recent.sumOf { it.r } / recent.size,
            costPct = costPct,
            curve = curve,
        )
    }
}
