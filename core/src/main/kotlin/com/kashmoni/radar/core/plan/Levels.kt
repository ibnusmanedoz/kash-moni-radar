package com.kashmoni.radar.core.plan

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Points
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.StrategyDef
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.min

/**
 * M7 — the levels an alert actually carries: entry, stop, target, in the market's own units.
 *
 * A fired alert used to say "Pullback EMA fired on EURUSD" and leave the trader to work out where
 * the stop goes. The strategy already knows: SPEC's exits are stop = [stopAtr] × ATR(14) and
 * target = [targetR] × that risk. This file turns those rules into prices, keeps them identical to
 * [Backtester] (a parity test in the test sources enforces that), and — the part that matters most —
 * re-derives them from the price YOU actually filled at, because a level you cannot get into at the
 * quoted price is not a plan.
 *
 * Nothing here is a prediction. The stop is where the strategy's rule says it is; the reward is
 * whatever the rule's target multiple makes it.
 */
@Serializable
enum class LevelSource(val label: String) {
    /** Taken straight off the signal bar's close — what the alert was quoted at. */
    SIGNAL("signal bar"),

    /** Your own fill; the stop and target stay where the signal bar put them. */
    YOURS("your fill"),

    /** Your own fill, with the risk distance re-anchored to it (stop = stopAtr × ATR from your fill). */
    REANCHORED("re-anchored to your fill"),
}

/**
 * One set of levels for one trade. Price fields are absolute; the risk multiples ([stopAtr],
 * [targetR]) are kept so the numbers can be re-derived later without the strategy at hand.
 */
@Serializable
data class LevelSet(
    /** true = long. Decides which side of the entry the stop and target sit on. */
    val buy: Boolean,
    /** The signal bar's close — the price the alert was quoted at. */
    val signalEntry: Double,
    /** The entry these levels are drawn from: the signal close, or your fill. */
    val entry: Double,
    val stop: Double,
    val target: Double,
    /** ATR(14) of the bar these levels were drawn on. */
    val atr: Double,
    /** Stop distance as a multiple of ATR — the strategy's own rule. */
    val stopAtr: Double,
    /** Target as a multiple of the risk — the strategy's own rule. */
    val targetR: Double,
    /** Round-trip cost assumption used by the backtest for this market, % of price. */
    val costPct: Double = 0.0,
    /** Bars after entry before the time-out closes the trade at market. */
    val maxBars: Int = 48,
    val source: LevelSource = LevelSource.SIGNAL,
    /**
     * v1.16 - set when the take-profit is a condition, not a price (e.g. "Stochastic reaches 80").
     * Then [target] is only a placeholder equal to the entry, [targetR] is 0, and settling closes the
     * trade at the close of the first bar this fires on.
     */
    val exitWhen: Condition? = null,
) {
    /** true when the take-profit is a condition ([exitWhen]) rather than a price. */
    val indicatorExit: Boolean get() = exitWhen != null

    /** Price distance from entry to stop — "1R" in every other number the app shows. */
    val risk: Double get() = abs(entry - stop)

    val reward: Double get() = if (indicatorExit) 0.0 else abs(target - entry)

    /** Reward ÷ risk, measured from this entry. Late fills shrink it; that is the honest number. */
    val rr: Double get() = if (risk <= 0.0) 0.0 else reward / risk

    val riskPctOfPrice: Double get() = if (entry == 0.0) 0.0 else risk / entry * 100.0

    /** +1 long, −1 short. */
    val sign: Int get() = if (buy) 1 else -1

    /** How much further from the signal bar your fill was, in R. Positive = you entered worse. */
    val slippageR: Double get() = if (risk <= 0.0) 0.0 else sign * (entry - signalEntry) / risk

    /** The same thing in price, signed the same way (positive = worse than the signal bar). */
    val slippagePrice: Double get() = sign * (entry - signalEntry)

    /** The R a given exit price produces from this entry, net of the same cost the backtest pays. */
    fun rFor(exit: Double, cost: Boolean = true): Double {
        if (risk <= 0.0) return 0.0
        val raw = sign * (exit - entry) / risk
        return if (!cost) raw else raw - entry * costPct / 100.0 / risk
    }

    /** The cost this trade is charged, expressed in R. */
    val costR: Double get() = if (risk <= 0.0) 0.0 else entry * costPct / 100.0 / risk

    /** You filled at [fill]; the stop and target stay where the signal bar put them. */
    fun atYourFill(fill: Double): LevelSet = copy(entry = fill, source = LevelSource.YOURS)

    /** You filled at [fill] and the risk is re-anchored to it, so every trade risks the same distance. */
    fun reanchored(fill: Double, atrAtFill: Double): LevelSet {
        val risk = stopAtr * atrAtFill
        return copy(
            entry = fill,
            stop = fill - sign * risk,
            target = fill + sign * targetR * risk,
            atr = atrAtFill,
            source = LevelSource.REANCHORED,
        )
    }
}

/** How a trade ended when the candles were replayed. */
@Serializable
enum class SettleReason(val label: String) {
    STOP("stopped out"),
    TARGET("target hit"),
    TIMEOUT("time-out"),
    OPEN("still open"),
}

@Serializable
data class SettleResult(
    val reason: SettleReason,
    val exitPrice: Double,
    /** Net R, cost included. Negative on a stop, positive on a target. */
    val r: Double,
    /** Bars held (0 while [SettleReason.OPEN] and nothing has happened yet). */
    val bars: Int,
    /** Open time of the exit bar, null while it is still open. */
    val exitAt: Long? = null,
)

/**
 * M7 — levels off the chart, and settling a trade from it. Every number is derived with the same
 * arithmetic [Backtester] uses, so "the alert said the stop was 53 points" and "the backtest assumed
 * the stop was 53 points" can never quietly disagree.
 */
object Levels {

    /** ATR(14) at [index], or null when the series is too short or the value is still a placeholder. */
    fun atrAt(series: CandleSeries, index: Int): Double? {
        if (index !in 0 until series.size) return null
        val v = Atr.compute(series.highs, series.lows, series.closes)[index]
        return if (Series.defined(v) && v > 0.0) v else null
    }

    /**
     * The levels a strategy's own exit rules produce on bar [index]. null when ATR(14) is not
     * defined there yet — in which case the app says the levels are unavailable instead of inventing
     * them.
     */
    fun fromStrategy(
        strategy: StrategyDef,
        buy: Boolean,
        series: CandleSeries,
        market: MarketClass,
        index: Int = series.size - 1,
        /** v2.2 — override the market's default cost (a Bybit perp pays fees, not a broker spread). */
        costPct: Double? = null,
    ): LevelSet? {
        val atr = atrAt(series, index) ?: return null
        val cost = costPct ?: Backtester.costPct(market)
        val entry = series.closes[index]
        if (entry <= 0.0) return null
        // Structure strategies: the same per-bar stop/target the backtest used (no ATR multiples).
        val structure = strategy.conditions(if (buy) Direction.LONG else Direction.SHORT)
            .firstNotNullOfOrNull { it as? com.kashmoni.radar.core.alert.StructureExits }
        val exitRule = structure?.exitWhen()
        if (structure != null && exitRule != null) {
            val stop = structure.exits(series).first.getOrNull(index) ?: return null
            if (!stop.isFinite() || (if (buy) stop >= entry else stop <= entry)) return null
            return LevelSet(
                buy = buy, signalEntry = entry, entry = entry, stop = stop, target = entry, atr = atr,
                stopAtr = abs(entry - stop) / atr, targetR = 0.0,
                costPct = cost, maxBars = strategy.maxBars, exitWhen = exitRule,
            )
        }
        if (structure != null) {
            val (stops, targets) = structure.exits(series)
            val stop = stops.getOrNull(index) ?: return null
            val target = targets.getOrNull(index) ?: return null
            val ok = stop.isFinite() && target.isFinite() && (if (buy) stop < entry && target > entry else stop > entry && target < entry)
            if (!ok) return null
            val r = abs(entry - stop)
            return LevelSet(
                buy = buy, signalEntry = entry, entry = entry, stop = stop, target = target, atr = atr,
                stopAtr = r / atr, targetR = abs(target - entry) / r,
                costPct = cost, maxBars = strategy.maxBars,
            )
        }
        val risk = strategy.stopAtr * atr
        if (risk <= 0.0) return null
        val sign = if (buy) 1.0 else -1.0
        return LevelSet(
            buy = buy,
            signalEntry = entry,
            entry = entry,
            stop = entry - sign * risk,
            target = entry + sign * strategy.targetR * risk,
            atr = atr,
            stopAtr = strategy.stopAtr,
            targetR = strategy.targetR,
            costPct = cost,
            maxBars = strategy.maxBars,
        )
    }

    /**
     * Your real fill. [reanchor] = false keeps the stop and target where the signal bar put them —
     * your fill is simply a different way into the same trade. true moves both to your fill so the
     * risk distance stays [LevelSet.stopAtr] × ATR, which is what the backtest assumed.
     */
    fun atYourFill(levels: LevelSet, fill: Double, atrAtFill: Double? = null, reanchor: Boolean = false): LevelSet =
        if (reanchor && atrAtFill != null && atrAtFill > 0.0) levels.reanchored(fill, atrAtFill)
        else levels.atYourFill(fill)

    /**
     * Why [fill] can't be used as your entry, or null when it can. A fill past the stop (long below it,
     * short above it) used to be accepted, and then settling scored the "stop" as a +1R win and the
     * typed-exit maths flipped the trade's direction. Both quietly flattered the journal. So the
     * journal now refuses it and says why, and the same goes for an obvious typo (a fill wildly
     * away from the signal price, usually a missing or extra digit or decimal point).
     *
     * [reanchor] = true moves the stop and target to the fill, so only the typo check applies.
     */
    fun fillProblem(levels: LevelSet, fill: Double, reanchor: Boolean = false): String? {
        if (fill.isNaN() || fill.isInfinite() || fill <= 0.0) return "Enter a price above zero."
        val ref = levels.signalEntry
        if (ref > 0.0) {
            val ratio = fill / ref
            if (ratio > 1.25 || ratio < 0.8) {
                return "That is %.0f%% away from the signal price - check for a typo (a missing or extra digit, or the decimal point)."
                    .format(abs(ratio - 1.0) * 100.0)
            }
        }
        if (reanchor) return null
        val pastStop = if (levels.buy) fill <= levels.stop else fill >= levels.stop
        if (pastStop) {
            return "That fill is already past the stop, so this trade was stopped out the moment it opened. " +
                "Check the price, or re-anchor the stop and target to your fill."
        }
        val pastTarget = !levels.indicatorExit && (if (levels.buy) fill >= levels.target else fill <= levels.target)
        if (pastTarget) return "That fill is already past the target, so there was nothing left to win from it. Check the price."
        return null
    }

    /** The bar whose open time is [timeSec] — the entry bar of an alert — or the last bar if it has scrolled off. */
    fun indexOfBar(series: CandleSeries, timeSec: Long): Int {
        val i = series.candles.indexOfFirst { it.timeSec >= timeSec }
        return if (i >= 0) i else series.size - 1
    }

    /** Settle the trade that started on bar [entryBarTime], from candles fetched after the fact. */
    fun settleAt(levels: LevelSet, series: CandleSeries, entryBarTime: Long): SettleResult =
        settle(levels, series, indexOfBar(series, entryBarTime))

    /**
     * Replay the bars after the entry bar exactly as [Backtester] does: stop before target when a bar
     * touches both (the conservative reading), a time-out after [LevelSet.maxBars] bars, and the
     * round-trip cost taken off the result. An unfinished trade comes back as OPEN with the R so far.
     */
    fun settle(levels: LevelSet, series: CandleSeries, entryIndex: Int): SettleResult {
        val n = series.size
        // An entry on the wrong side of its own stop is not a trade (see [fillProblem]): never
        // replay it, or the "stop" would be scored as a win.
        val wrongSide = if (levels.buy) levels.entry <= levels.stop else levels.entry >= levels.stop
        if (levels.risk <= 0.0 || wrongSide) return SettleResult(SettleReason.OPEN, levels.entry, 0.0, 0, null)
        val i = entryIndex.coerceIn(0, maxOf(0, n - 1))
        if (n == 0 || i >= n - 1) {
            val price = series.candles.getOrNull(i)?.close ?: levels.entry
            return SettleResult(SettleReason.OPEN, price, levels.rFor(price), 0, null)
        }
        val long = levels.buy
        val last = min(n - 1, i + levels.maxBars)
        val exitSig = levels.exitWhen?.signal(series)
        for (j in i + 1..last) {
            val hitStop = if (long) series.lows[j] <= levels.stop else series.highs[j] >= levels.stop
            val hitTarget = exitSig == null && (if (long) series.highs[j] >= levels.target else series.lows[j] <= levels.target)
            if (hitStop) {
                return SettleResult(SettleReason.STOP, levels.stop, levels.rFor(levels.stop), j - i, series.candles[j].timeSec)
            }
            if (hitTarget) {
                return SettleResult(SettleReason.TARGET, levels.target, levels.rFor(levels.target), j - i, series.candles[j].timeSec)
            }
            if (exitSig != null && exitSig[j]) {
                val px = series.closes[j]
                return SettleResult(SettleReason.TARGET, px, levels.rFor(px), j - i, series.candles[j].timeSec)
            }
        }
        if (last == n - 1 && last - i < levels.maxBars) {
            // Still running: the data simply stops here.
            return SettleResult(SettleReason.OPEN, series.closes[last], levels.rFor(series.closes[last]), last - i, null)
        }
        return SettleResult(SettleReason.TIMEOUT, series.closes[last], levels.rFor(series.closes[last]), last - i, series.candles[last].timeSec)
    }

    // ---------- words ----------

    /** One line for a notification, a Telegram copy or the ringing screen. */
    fun planLine(levels: LevelSet, instrument: Instrument?): String {
        val p = { v: Double -> Points.price(instrument, v, levels.entry) }
        val tp = levels.exitWhen?.let { "TP when ${it.describe()}" } ?: "TP ${p(levels.target)}"
        val parts = mutableListOf("SL ${p(levels.stop)}", tp)
        parts += "risk ${Points.distance(instrument, levels.risk, levels.entry)} (${"%.2f".format(levels.riskPctOfPrice)}%)"
        if (!levels.indicatorExit) parts += "R:R ${"%.1f".format(levels.rr)}"
        if (levels.source != LevelSource.SIGNAL) parts += "from your fill ${p(levels.entry)}"
        if (levels.costPct > 0.0) parts += "costs ${"%.2f".format(levels.costPct)}%"
        return parts.joinToString(" · ")
    }

    /** The block an alert card or a journal entry shows. Every assumption is spelled out. */
    fun lines(levels: LevelSet, instrument: Instrument?): List<String> {
        val p = { v: Double -> Points.price(instrument, v, levels.entry) }
        val out = ArrayList<String>()
        out += if (levels.source == LevelSource.SIGNAL) {
            "Plan at the signal bar — entry ${p(levels.signalEntry)}"
        } else {
            "Your fill ${p(levels.entry)} · signal bar was ${p(levels.signalEntry)}"
        }
        out += if (levels.indicatorExit) "SL ${p(levels.stop)} · TP when ${levels.exitWhen!!.describe()}"
        else "SL ${p(levels.stop)} · TP ${p(levels.target)}"
        out += "risk ${Points.distance(instrument, levels.risk, levels.entry)} " +
            "(${"%.2f".format(levels.riskPctOfPrice)}% of price) · " +
            (if (levels.indicatorExit) "" else "R:R ${"%.2f".format(levels.rr)} · ") +
            "ATR(14) ${Points.distance(instrument, levels.atr, levels.entry)}"
        slippageText(levels, instrument)?.let { out += it }
        out += "stop = ${"%.1f".format(levels.stopAtr)}×ATR · " +
            (if (levels.indicatorExit) "take profit on the indicator · " else "target = ${"%.1f".format(levels.targetR)}R · ") +
            "time-out after ${levels.maxBars} bars" +
            (if (levels.costPct > 0.0) " · includes ${"%.2f".format(levels.costPct)}% round-trip costs" else "")
        if (levels.source == LevelSource.REANCHORED) out += "Stop and target re-anchored to your fill, so the risk distance stays the same."
        return out
    }

    /** "you filled 0.12R worse (34 pts)" — null when the fill was on the signal bar. */
    fun slippageText(levels: LevelSet, instrument: Instrument?): String? {
        val s = levels.slippageR
        if (abs(s) < 0.005) return null
        val word = if (s > 0) "worse" else "better"
        return "You filled ${"%.2f".format(abs(s))}R $word than the signal bar " +
            "(${Points.distance(instrument, abs(levels.slippagePrice), levels.entry)} $word)"
    }

    /** One line for a settled trade. */
    fun settleText(res: SettleResult, levels: LevelSet, instrument: Instrument?): String {
        val p = { v: Double -> Points.price(instrument, v, levels.entry) }
        val r = "%+.2fR".format(res.r)
        return when (res.reason) {
            SettleReason.STOP -> "Stopped out at ${p(res.exitPrice)} → $r"
            SettleReason.TARGET -> "Target hit at ${p(res.exitPrice)} → $r"
            SettleReason.TIMEOUT -> "Time-out after ${res.bars} bars at ${p(res.exitPrice)} → $r"
            SettleReason.OPEN -> "Still open after ${res.bars} bars (${p(res.exitPrice)} now) → $r so far"
        }
    }
}
