package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Series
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

    fun trades(s: CandleSeries, conditions: List<Condition>, direction: Direction, stopAtr: Double, targetR: Double, maxBars: Int): List<Trade> {
        val n = s.size
        if (n < 3 || conditions.isEmpty()) return emptyList()
        val signal = entries(s, conditions)
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        val out = ArrayList<Trade>()
        var i = 0
        while (i < n - 1) {
            if (!signal[i] || !Series.defined(atr[i]) || atr[i] <= 0.0) { i++; continue }
            val entry = s.closes[i]
            val risk = stopAtr * atr[i]
            val long = direction == Direction.LONG
            val stop = if (long) entry - risk else entry + risk
            val target = if (long) entry + targetR * risk else entry - targetR * risk
            var exit = -1
            var r = 0.0
            val last = minOf(n - 1, i + maxBars)
            for (j in i + 1..last) {
                val hitStop = if (long) s.lows[j] <= stop else s.highs[j] >= stop
                val hitTarget = if (long) s.highs[j] >= target else s.lows[j] <= target
                if (hitStop) { exit = j; r = -1.0; break }
                if (hitTarget) { exit = j; r = targetR; break }
            }
            if (exit < 0) {
                if (last == n - 1 && last - i < maxBars) break   // still open at the end of the data: don't count it
                exit = last
                r = (if (long) s.closes[exit] - entry else entry - s.closes[exit]) / risk
            }
            out += Trade(i, exit, r)
            i = exit + 1
        }
        return out
    }

    fun run(s: CandleSeries, conditions: List<Condition>, direction: Direction, stopAtr: Double, targetR: Double, maxBars: Int): Result {
        val list = trades(s, conditions, direction, stopAtr, targetR, maxBars)
        val wins = list.count { it.r > 0 }
        val grossWin = list.filter { it.r > 0 }.sumOf { it.r }
        val grossLoss = -list.filter { it.r < 0 }.sumOf { it.r }
        var equity = 0.0
        var peak = 0.0
        var dd = 0.0
        for (t in list) {
            equity += t.r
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
        )
    }
}
