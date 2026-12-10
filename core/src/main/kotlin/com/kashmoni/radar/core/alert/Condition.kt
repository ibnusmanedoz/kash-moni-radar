package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Bollinger
import com.kashmoni.radar.core.indicators.Macd
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.indicators.Supertrend
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.indicators.Vwap
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.strategy.TrendTag
import com.kashmoni.radar.core.strategy.VolTag
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Direction of a cross: "crosses above" or "crosses below". */
@Serializable
enum class Cross(val label: String) { ABOVE("crosses above"), BELOW("crosses below") }

/** A comparison: "is above" or "is below". */
@Serializable
enum class Compare(val label: String, val symbol: String) { GREATER("is above", ">"), LESS("is below", "<") }

@Serializable
enum class MaKind { SMA, EMA }

@Serializable
enum class Band(val label: String) { UPPER("upper band"), MIDDLE("middle band"), LOWER("lower band") }

@Serializable
enum class StochLine(val label: String) { K("%K"), D("%D") }

/** Bullish or bearish flavour of a pattern-type condition. */
@Serializable
enum class Side(val label: String) { BULLISH("bullish"), BEARISH("bearish") }

/**
 * A condition that also knows where its own trade's stop and target are (chart structure), so the
 * backtest, the alert's levels and the journal all use those instead of ATR multiples.
 * Both arrays are indexed like the series; NaN where the condition doesn't fire.
 */
interface StructureExits {
    fun exits(s: CandleSeries): Pair<DoubleArray, DoubleArray>

    /**
     * v1.16 — an exit that is a condition, not a price (e.g. "Stochastic reaches 80"). When set, the
     * target array is ignored and the trade closes at the close of the first bar this fires on.
     */
    fun exitWhen(): Condition? = null
}

/**
 * One test against a symbol's candles.
 *
 * [signal] computes the answer for EVERY bar in one pass (indicators are calculated once), which is
 * what makes a 1000-bar backtest cheap; [test] is the single-bar view the live alert engine uses.
 * Bars still warming up are simply false.
 *
 * Parameters default to MT5's defaults. The @SerialName values are stored in the user's saved alerts —
 * never rename them.
 */
@Serializable
sealed class Condition {
    /** v1.18 — higher timeframes (minutes) this condition reads; the engines attach those candles. */
    open fun higherTimeframes(): Set<Int> = emptySet()

    /**
     * v1.19 — for conditions made of steps (trend, zone, entry): each step on bar [i] and whether it
     * holds, so the app can say "one step away". Null = a single step ([describe] / [test]).
     */
    open fun stages(s: CandleSeries, i: Int): List<Pair<String, Boolean>>? = null

    /** v1.20 — what this condition draws on the setup chart (trend, zone, Stochastic). */
    open fun layers(s: CandleSeries): ChartLayers? = null

    abstract fun signal(s: CandleSeries): BooleanArray

    /** Plain-English description, e.g. "RSI(14) crosses below 30". */
    abstract fun describe(): String

    fun test(s: CandleSeries, i: Int): Boolean = i in 0 until s.size && signal(s)[i]

    // -------------------------------------------------------------------------------- price

    @Serializable
    @SerialName("price_cross")
    data class PriceCross(val level: Double, val cross: Cross) : Condition() {
        override fun signal(s: CandleSeries) = crossLevel(s.closes, level, cross)
        override fun describe() = "Price ${cross.label} ${fmt(level)}"
    }

    @Serializable
    @SerialName("price_compare")
    data class PriceCompare(val level: Double, val compare: Compare) : Condition() {
        override fun signal(s: CandleSeries) = cmpLevel(s.closes, level, compare)
        override fun describe() = "Price ${compare.label} ${fmt(level)}"
    }

    /** The bar's high–low range touched the level (useful intra-candle). */
    @Serializable
    @SerialName("price_touch")
    data class PriceTouch(val level: Double) : Condition() {
        override fun signal(s: CandleSeries) = BooleanArray(s.size) { s.lows[it] <= level && level <= s.highs[it] }
        override fun describe() = "Price touches ${fmt(level)}"
    }

    /** Close breaks out of the previous [period]-bar high (ABOVE) or low (BELOW) — a Donchian breakout. */
    @Serializable
    @SerialName("range_break")
    data class RangeBreak(val period: Int = 20, val cross: Cross = Cross.ABOVE) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val n = s.size
            val edge = DoubleArray(n) { Double.NaN }
            for (i in period until n) {
                var e = if (cross == Cross.ABOVE) s.highs[i - period] else s.lows[i - period]
                for (j in i - period until i) {
                    e = if (cross == Cross.ABOVE) maxOf(e, s.highs[j]) else minOf(e, s.lows[j])
                }
                edge[i] = e
            }
            return crossArr(s.closes, edge, cross)
        }
        override fun describe() =
            if (cross == Cross.ABOVE) "Close breaks above the $period-bar high" else "Close breaks below the $period-bar low"
    }

    // -------------------------------------------------------------------------------- RSI

    @Serializable
    @SerialName("rsi_cross")
    data class RsiCross(val level: Double = 30.0, val cross: Cross = Cross.ABOVE, val period: Int = 14) : Condition() {
        override fun signal(s: CandleSeries) = crossLevel(Rsi.compute(s.closes, period), level, cross)
        override fun describe() = "RSI($period) ${cross.label} ${fmt(level)}"
    }

    @Serializable
    @SerialName("rsi_compare")
    data class RsiCompare(val level: Double = 30.0, val compare: Compare = Compare.LESS, val period: Int = 14) : Condition() {
        override fun signal(s: CandleSeries) = cmpLevel(Rsi.compute(s.closes, period), level, compare)
        override fun describe() = "RSI($period) ${compare.label} ${fmt(level)}"
    }

    // -------------------------------------------------------------------------------- Stochastic

    /** %K crosses %D. With [zone] set, an upward cross only counts when %K was below it (oversold),
     *  a downward cross only when %K was above 100 − zone (overbought). */
    @Serializable
    @SerialName("stoch_cross")
    data class StochCross(
        val cross: Cross = Cross.ABOVE,
        val zone: Double? = null,
        val k: Int = 14, val d: Int = 3, val slowing: Int = 3,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing)
            val crossed = crossArr(r.k, r.d, cross)
            val z = zone ?: return crossed
            return BooleanArray(s.size) { i ->
                crossed[i] && i >= 1 && (if (cross == Cross.ABOVE) r.k[i - 1] < z else r.k[i - 1] > 100.0 - z)
            }
        }
        override fun describe(): String {
            val z = zone?.let { if (cross == Cross.ABOVE) " from below ${fmt(it)}" else " from above ${fmt(100.0 - it)}" } ?: ""
            return "Stoch($k,$d,$slowing) %K ${cross.label} %D$z"
        }
    }

    @Serializable
    @SerialName("stoch_compare")
    data class StochCompare(
        val level: Double = 20.0,
        val compare: Compare = Compare.LESS,
        val line: StochLine = StochLine.K,
        val k: Int = 14, val d: Int = 3, val slowing: Int = 3,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing)
            return cmpLevel(if (line == StochLine.K) r.k else r.d, level, compare)
        }
        override fun describe() = "Stoch($k,$d,$slowing) ${line.label} ${compare.label} ${fmt(level)}"
    }

    // -------------------------------------------------------------------------------- MACD

    @Serializable
    @SerialName("macd_signal_cross")
    data class MacdSignalCross(
        val cross: Cross = Cross.ABOVE,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Macd.compute(s.closes, fast, slow, signal)
            return crossArr(r.main, r.signal, cross)
        }
        override fun describe() = "MACD($fast,$slow,$signal) line ${cross.label} signal"
    }

    @Serializable
    @SerialName("macd_zero_cross")
    data class MacdZeroCross(
        val cross: Cross = Cross.ABOVE,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override fun signal(s: CandleSeries) = crossLevel(Macd.compute(s.closes, fast, slow, signal).main, 0.0, cross)
        override fun describe() = "MACD($fast,$slow,$signal) line ${cross.label} zero"
    }

    /** Histogram (MACD − signal) crosses zero: ABOVE = bars flip from red to green. */
    @Serializable
    @SerialName("macd_hist_cross")
    data class MacdHistCross(
        val cross: Cross = Cross.ABOVE,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override fun signal(s: CandleSeries) = crossLevel(Macd.compute(s.closes, fast, slow, signal).hist, 0.0, cross)
        override fun describe() = "MACD($fast,$slow,$signal) histogram ${cross.label} zero"
    }

    @Serializable
    @SerialName("macd_hist_compare")
    data class MacdHistCompare(
        val level: Double = 0.0,
        val compare: Compare = Compare.GREATER,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override fun signal(s: CandleSeries) = cmpLevel(Macd.compute(s.closes, fast, slow, signal).hist, level, compare)
        override fun describe() = "MACD($fast,$slow,$signal) histogram ${compare.label} ${fmt(level)}"
    }

    /** Histogram turns: BULLISH = it was falling and now rises (momentum turning up). */
    @Serializable
    @SerialName("macd_hist_turn")
    data class MacdHistTurn(
        val side: Side = Side.BULLISH,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val h = Macd.compute(s.closes, fast, slow, signal).hist
            return BooleanArray(s.size) { i ->
                i >= 2 && Series.defined(h[i - 2]) && Series.defined(h[i - 1]) && Series.defined(h[i]) &&
                    if (side == Side.BULLISH) h[i - 1] <= h[i - 2] && h[i] > h[i - 1] else h[i - 1] >= h[i - 2] && h[i] < h[i - 1]
            }
        }
        override fun describe() = "MACD($fast,$slow,$signal) histogram turns ${if (side == Side.BULLISH) "up" else "down"}"
    }

    // -------------------------------------------------------------------------------- moving averages

    @Serializable
    @SerialName("ma_cross")
    data class MaCross(
        val fast: Int = 20, val slow: Int = 50,
        val cross: Cross = Cross.ABOVE,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override fun signal(s: CandleSeries) = crossArr(ma(s.closes, fast, kind), ma(s.closes, slow, kind), cross)
        override fun describe() = "$kind($fast) ${cross.label} $kind($slow)"
    }

    /** Fast MA is above / below slow MA — the trend filter (e.g. EMA20 > EMA50). */
    @Serializable
    @SerialName("ma_compare")
    data class MaCompare(
        val fast: Int = 20, val slow: Int = 50,
        val compare: Compare = Compare.GREATER,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override fun signal(s: CandleSeries) = cmpArr(ma(s.closes, fast, kind), ma(s.closes, slow, kind), compare)
        override fun describe() = "$kind($fast) ${compare.label} $kind($slow)"
    }

    @Serializable
    @SerialName("price_ma_cross")
    data class PriceMaCross(
        val period: Int = 20,
        val cross: Cross = Cross.ABOVE,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override fun signal(s: CandleSeries) = crossArr(s.closes, ma(s.closes, period, kind), cross)
        override fun describe() = "Price ${cross.label} $kind($period)"
    }

    @Serializable
    @SerialName("price_ma_compare")
    data class PriceMaCompare(
        val period: Int = 20,
        val compare: Compare = Compare.GREATER,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override fun signal(s: CandleSeries) = cmpArr(s.closes, ma(s.closes, period, kind), compare)
        override fun describe() = "Price ${compare.label} $kind($period)"
    }

    @Serializable
    @SerialName("vwap_cross")
    data class VwapCross(val cross: Cross = Cross.ABOVE) : Condition() {
        override fun signal(s: CandleSeries) = crossArr(s.closes, Vwap.compute(s), cross)
        override fun describe() = "Price ${cross.label} session VWAP"
    }

    // -------------------------------------------------------------------------------- Bollinger

    @Serializable
    @SerialName("bollinger_cross")
    data class BollingerCross(
        val band: Band = Band.LOWER,
        val cross: Cross = Cross.BELOW,
        val period: Int = 20, val deviation: Double = 2.0,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Bollinger.compute(s.closes, period, deviation)
            val line = when (band) { Band.UPPER -> r.upper; Band.MIDDLE -> r.middle; Band.LOWER -> r.lower }
            return crossArr(s.closes, line, cross)
        }
        override fun describe() = "Price ${cross.label} Bollinger($period,${fmt(deviation)}) ${band.label}"
    }

    // -------------------------------------------------------------------------------- ADX / volatility

    @Serializable
    @SerialName("adx_compare")
    data class AdxCompare(val level: Double = 25.0, val compare: Compare = Compare.GREATER, val period: Int = 14) : Condition() {
        override fun signal(s: CandleSeries) = cmpLevel(Adx.compute(s.highs, s.lows, s.closes, period).adx, level, compare)
        override fun describe() = "ADX($period) ${compare.label} ${fmt(level)}"
    }

    /** +DI crosses −DI (ABOVE = bullish: +DI crosses above −DI). */
    @Serializable
    @SerialName("di_cross")
    data class DiCross(val cross: Cross = Cross.ABOVE, val period: Int = 14) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Adx.compute(s.highs, s.lows, s.closes, period)
            return crossArr(r.plusDi, r.minusDi, cross)
        }
        override fun describe() = "+DI($period) ${cross.label} −DI"
    }

    /** ATR(14) ÷ its 50-bar average: > 1.5 = wild, < 0.7 = quiet (SPEC §6 volatility buckets). */
    @Serializable
    @SerialName("atr_ratio_compare")
    data class AtrRatioCompare(
        val level: Double = 1.5,
        val compare: Compare = Compare.GREATER,
        val period: Int = 14,
        val base: Int = 50,
    ) : Condition() {
        override fun signal(s: CandleSeries) = cmpLevel(atrRatio(s, period, base), level, compare)
        override fun describe() = "Volatility (ATR $period ÷ $base-bar avg) ${compare.label} ${fmt(level)}"
    }

    // -------------------------------------------------------------------------------- session / structure

    @Serializable
    @SerialName("session_is")
    data class SessionIs(val sessions: List<Session> = listOf(Session.LONDON, Session.NY)) : Condition() {
        override fun signal(s: CandleSeries) = BooleanArray(s.size) { Session.at(s.candles[it].timeSec) in sessions }
        override fun describe() = "Session is " + sessions.joinToString(" or ") { it.label }
    }

    /**
     * ICT fair-value-gap retracement. BULLISH: within the last [lookback] bars a 3-candle gap formed
     * (high of candle 1 < low of candle 3, at least [minAtr] × ATR wide) that is still unfilled; this
     * bar dips into the gap and closes above its bottom. BEARISH is the mirror.
     */
    @Serializable
    @SerialName("fvg_retrace")
    data class FvgRetrace(val side: Side = Side.BULLISH, val lookback: Int = 20, val minAtr: Double = 0.25) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val n = s.size
            val atr = Atr.compute(s.highs, s.lows, s.closes)
            val out = BooleanArray(n)
            for (i in 3 until n) {
                for (k in maxOf(2, i - lookback) until i) {
                    val a = atr[k]
                    if (!Series.defined(a)) continue
                    if (side == Side.BULLISH) {
                        val bottom = s.highs[k - 2]
                        val top = s.lows[k]
                        if (top - bottom < minAtr * a) continue
                        var filled = false
                        for (j in k + 1 until i) if (s.lows[j] <= bottom) { filled = true; break }
                        if (!filled && s.lows[i] <= top && s.closes[i] > bottom) { out[i] = true; break }
                    } else {
                        val top = s.lows[k - 2]
                        val bottom = s.highs[k]
                        if (top - bottom < minAtr * a) continue
                        var filled = false
                        for (j in k + 1 until i) if (s.highs[j] >= top) { filled = true; break }
                        if (!filled && s.highs[i] >= bottom && s.closes[i] < top) { out[i] = true; break }
                    }
                }
            }
            return out
        }
        override fun describe() = "Price retraces into a ${side.label} fair-value gap (last $lookback bars)"
    }

    /**
     * v1.15 — the user's own 1h strategy: an impulsive leg that breaks structure (BOS/CHoCH), a
     * pullback past its 0.5 level but not beyond 0.786, then a reversal candle (engulfing, pin bar or
     * star) in that zone. Stop just beyond the leg's start, target the leg's end, so the reward:risk
     * comes from the chart (about 1:1 at 0.5 up to about 3.7:1 at 0.786), not from ATR.
     *
     * Swings are [pivot]-bar pivots and only count once confirmed (no look-ahead). A leg must be at
     * least [minLegAtr] × ATR(14) long and its end must break the previous swing (BOS). The leg stays
     * live through minor bounces until price makes a new extreme (a new leg forms) or breaks the
     * leg's start (it failed). One trade per leg.
     */
    @Serializable
    @SerialName("fib_pullback")
    data class FibPullback(
        val side: Side = Side.BULLISH,
        val pivot: Int = 3,
        val minLegAtr: Double = 2.0,
        val shallow: Double = 0.5,
        val deep: Double = 0.786,
        /** true (default since v1.15.1) = tight stop just beyond the entry candle; false = beyond the leg's start. */
        val stopAtCandle: Boolean = true,
        /** false = only "is price in the Fib zone of a live leg" (used as the Fib zone of Trend + Zone + Entry). */
        val needCandle: Boolean = true,
    ) : Condition(), StructureExits {
        override fun signal(s: CandleSeries): BooleanArray = scan(s).signal
        override fun exits(s: CandleSeries): Pair<DoubleArray, DoubleArray> = scan(s).let { it.stop to it.target }
        override fun describe() =
            "${if (side == Side.BULLISH) "Bullish" else "Bearish"} impulse leg (breaks structure), pullback past " +
                "${fmt(shallow)} up to ${fmt(deep)}, then a reversal candle · stop past the " +
                (if (stopAtCandle) "entry candle" else "leg's start") + ", target the leg's end"

        private class Scan(val signal: BooleanArray, val stop: DoubleArray, val target: DoubleArray)

        private fun scan(s: CandleSeries): Scan {
            val n = s.size
            val sig = BooleanArray(n)
            val stop = DoubleArray(n) { Double.NaN }
            val target = DoubleArray(n) { Double.NaN }
            if (n < 2 * pivot + 20) return Scan(sig, stop, target)
            val atr = Atr.compute(s.highs, s.lows, s.closes)
            val bull = side == Side.BULLISH
            // ext[] = the extreme the leg ENDS on (highs for a bullish leg), opp[] = where it starts.
            val ext = if (bull) s.highs else s.lows
            val opp = if (bull) s.lows else s.highs
            fun beyond(a: Double, b: Double) = if (bull) a > b else a < b       // a is further in the leg's direction
            // pivots of the leg's END side, confirmed `pivot` bars later
            val pivots = ArrayList<Int>()
            for (k in pivot until n - pivot) {
                // strictly beyond the bars before it, never exceeded by the bars after it
                var ok = true
                for (j in k - pivot until k) if (!beyond(ext[k], ext[j])) { ok = false; break }
                if (ok) for (j in k + 1..k + pivot) if (beyond(ext[j], ext[k])) { ok = false; break }
                if (ok) pivots += k
            }
            var pi = 0                     // next pivot not yet confirmed
            var lastPivot = -1             // last confirmed pivot index (any)
            var legEndIdx = -1             // active leg
            var legEnd = Double.NaN
            var legStart = Double.NaN
            var used = false
            var deepest = Double.NaN       // furthest pullback since the leg's end
            for (i in 0 until n) {
                // confirm pivots whose window has closed by bar i
                while (pi < pivots.size && pivots[pi] + pivot <= i) {
                    val k = pivots[pi++]
                    val prev = lastPivot
                    lastPivot = k
                    if (prev < 0) continue
                    // BOS: this swing goes beyond the previous one
                    if (!beyond(ext[k], ext[prev])) continue
                    // leg start = the opposite extreme between the previous swing and this one
                    var startIdx = prev + 1
                    for (j in prev + 1..k) if (beyond(opp[startIdx], opp[j])) startIdx = j
                    val start = opp[startIdx]
                    val a = atr[k]
                    if (!Series.defined(a) || a <= 0.0) continue
                    if (kotlin.math.abs(ext[k] - start) < minLegAtr * a) continue
                    var broken = false
                    var d = Double.NaN
                    for (j in k + 1 until i) {
                        if (beyond(start, opp[j])) { broken = true; break }       // start already broken
                        d = if (d.isNaN() || beyond(d, opp[j])) opp[j] else d
                    }
                    if (broken) continue
                    legEndIdx = k; legEnd = ext[k]; legStart = start; used = false
                    deepest = d
                }
                if (legEndIdx < 0 || i <= legEndIdx) continue
                // invalidations: a new extreme (the leg extended) or the leg's start broken (it failed)
                if (beyond(ext[i], legEnd) || beyond(legStart, opp[i])) {
                    legEndIdx = -1
                    continue
                }
                deepest = if (deepest.isNaN() || beyond(deepest, opp[i])) opp[i] else deepest
                if (used) continue
                val size = legEnd - legStart                         // signed: + for bull, − for bear
                val lvlShallow = legEnd - shallow * size
                val lvlDeep = legEnd - deep * size
                // the pullback has reached past 0.5 but never beyond 0.786
                if (!(!beyond(deepest, lvlShallow) && !beyond(lvlDeep, deepest))) continue
                // the reversal candle sits in the zone and closes back inside it
                val near = minOf(3, i + 1)
                var touched = false
                for (j in i - near + 1..i) if (!beyond(opp[j], lvlShallow)) touched = true
                if (!touched || !beyond(s.closes[i], lvlDeep)) continue
                if (!needCandle) { sig[i] = true; continue }
                fun found(k: Patterns.Kind) = if (bull) Patterns.bullish(s, i, k) != null else Patterns.bearish(s, i, k) != null
                // which candles make up the entry pattern: the entry candle, or all three for a star
                val first = when {
                    found(Patterns.Kind.ENGULFING) || found(Patterns.Kind.PIN_BAR) -> i
                    found(Patterns.Kind.STAR) -> maxOf(0, i - 2)
                    else -> -1
                }
                if (first < 0) continue
                val buf = if (Series.defined(atr[i])) 0.1 * atr[i] else 0.0
                val anchor = if (stopAtCandle) {
                    var a = opp[first]
                    for (j in first..i) if (beyond(a, opp[j])) a = opp[j]   // lowest low (bull) of the pattern
                    a
                } else legStart
                sig[i] = true
                stop[i] = if (bull) anchor - buf else anchor + buf
                target[i] = legEnd
                used = true
            }
            return Scan(sig, stop, target)
        }
    }

    /**
     * v1.16 — the higher-timeframe trend from inside a lower-timeframe series: the candles are grouped
     * into [htfMinutes] buckets and the moving averages are read on CLOSED buckets only (a bucket
     * counts once its whole hour has ended by this bar's close), so there is no look-ahead.
     */
    @Serializable
    @SerialName("htf_trend")
    data class HtfTrend(
        val up: Boolean = true,
        val htfMinutes: Int = 60,
        val fast: Int = 20,
        val slow: Int = 50,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override fun higherTimeframes() = setOf(htfMinutes)
        override fun layers(s: CandleSeries) =
            ChartLayers(trend = signal(s), trendLabel = "${tfWord(htfMinutes)} trend ${if (up) "up" else "down"} (EMA$fast over EMA$slow)")
        override fun signal(s: CandleSeries): BooleanArray {
            val n = s.size
            val out = BooleanArray(n)
            if (n == 0) return out
            if (htfMinutes > s.timeframeMinutes) {
                val b = HtfBars.build(s, htfMinutes)
                val f = ma(b.c, fast, kind)
                val sl = ma(b.c, slow, kind)
                for (i in 0 until n) {
                    val d = b.done[i]
                    if (d >= 0 && Series.defined(f[d]) && Series.defined(sl[d])) out[i] = if (up) f[d] > sl[d] else f[d] < sl[d]
                }
                return out
            }
            if (htfMinutes <= s.timeframeMinutes) {
                val f = ma(s.closes, fast, kind)
                val sl = ma(s.closes, slow, kind)
                for (i in 0 until n) if (Series.defined(f[i]) && Series.defined(sl[i])) out[i] = if (up) f[i] > sl[i] else f[i] < sl[i]
                return out
            }
            val span = htfMinutes * 60L
            val starts = ArrayList<Long>()
            val closes = ArrayList<Double>()
            for (c in s.candles) {
                val b = Math.floorDiv(c.timeSec, span) * span
                if (starts.isEmpty() || starts[starts.size - 1] != b) { starts += b; closes += c.close } else closes[closes.size - 1] = c.close
            }
            val hc = closes.toDoubleArray()
            val f = ma(hc, fast, kind)
            val sl = ma(hc, slow, kind)
            var done = -1                                   // latest bucket fully closed by bar i
            for (i in 0 until n) {
                val barClose = s.candles[i].timeSec + s.timeframeMinutes * 60L
                while (done + 1 < starts.size && starts[done + 1] + span <= barClose) done++
                if (done >= 0 && Series.defined(f[done]) && Series.defined(sl[done])) {
                    out[i] = if (up) f[done] > sl[done] else f[done] < sl[done]
                }
            }
            return out
        }
        override fun describe() =
            "${htfMinutes / 60}h trend ${if (up) "up" else "down"}: $kind($fast) ${if (up) ">" else "<"} $kind($slow) on closed ${htfMinutes / 60}h candles"
    }

    /**
     * v1.16 — the user's stochastic trade: %K crosses %D inside the oversold zone (bullish) or the
     * overbought zone (bearish). Stop just beyond the candle that made the cross; take profit when
     * %K reaches the opposite zone (closed at that bar's close). Pair it with [HtfTrend].
     */
    @Serializable
    @SerialName("stoch_zone_trade")
    data class StochZoneTrade(
        val side: Side = Side.BULLISH,
        val oversold: Double = 20.0,
        val overbought: Double = 80.0,
        val k: Int = 14, val d: Int = 3, val slowing: Int = 3,
    ) : Condition(), StructureExits {
        override fun layers(s: CandleSeries) = ChartLayers(
            stoch = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing),
            stochLabel = "Stochastic $k,$d,$slowing", oversold = oversold, overbought = overbought,
        )
        override fun signal(s: CandleSeries): BooleanArray {
            val r = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing)
            val n = s.size
            return BooleanArray(n) { i ->
                if (i < 1) return@BooleanArray false
                val k0 = r.k[i - 1]; val d0 = r.d[i - 1]; val k1 = r.k[i]; val d1 = r.d[i]
                if (!(Series.defined(k0) && Series.defined(d0) && Series.defined(k1) && Series.defined(d1))) return@BooleanArray false
                if (side == Side.BULLISH) k0 <= d0 && k1 > d1 && k0 < oversold
                else k0 >= d0 && k1 < d1 && k0 > overbought
            }
        }
        override fun exits(s: CandleSeries): Pair<DoubleArray, DoubleArray> {
            val sig = signal(s)
            val atr = Atr.compute(s.highs, s.lows, s.closes)
            val stop = DoubleArray(s.size) { Double.NaN }
            for (i in 0 until s.size) if (sig[i]) {
                val buf = if (Series.defined(atr[i])) 0.1 * atr[i] else 0.0
                stop[i] = if (side == Side.BULLISH) s.lows[i] - buf else s.highs[i] + buf
            }
            return stop to DoubleArray(s.size) { Double.NaN }
        }
        override fun exitWhen(): Condition =
            if (side == Side.BULLISH) StochCompare(overbought, Compare.GREATER, StochLine.K, k, d, slowing)
            else StochCompare(oversold, Compare.LESS, StochLine.K, k, d, slowing)
        override fun describe() =
            "Stoch($k,$d,$slowing) %K crosses %D in the " + (if (side == Side.BULLISH) "oversold zone (< ${fmt(oversold)})" else "overbought zone (> ${fmt(overbought)})") +
                " · stop beyond that candle, take profit when %K reaches " + (if (side == Side.BULLISH) fmt(overbought) else fmt(oversold))
    }

    // -------------------------------------------------------------------------------- candles / volume / trend

    /** A classic reversal/continuation candle on this bar (engulfing, pin bar, star, strong close). */
    @Serializable
    @SerialName("candle_pattern")
    data class CandlePattern(val side: Side = Side.BULLISH, val pattern: Patterns.Kind = Patterns.Kind.ANY) : Condition() {
        override fun signal(s: CandleSeries) = BooleanArray(s.size) { i ->
            (if (side == Side.BULLISH) Patterns.bullish(s, i, pattern) else Patterns.bearish(s, i, pattern)) != null
        }
        override fun describe() =
            if (pattern == Patterns.Kind.ANY) "A ${side.label} candle pattern" else "${side.label.replaceFirstChar { it.uppercase() }} ${pattern.label.lowercase()}"
    }

    /** Supertrend flips: BULLISH = it turns up (line jumps below price). */
    @Serializable
    @SerialName("supertrend_flip")
    data class SupertrendFlip(val side: Side = Side.BULLISH, val period: Int = 10, val factor: Double = 3.0) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val d = Supertrend.compute(s.highs, s.lows, s.closes, period, factor).dir
            val want = if (side == Side.BULLISH) 1 else -1
            return BooleanArray(s.size) { i -> i >= 1 && d[i - 1] != 0 && d[i] == want && d[i - 1] == -want }
        }
        override fun describe() = "Supertrend($period,${fmt(factor)}) flips ${if (side == Side.BULLISH) "up" else "down"}"
    }

    /** Supertrend currently points up (BULLISH) or down. */
    @Serializable
    @SerialName("supertrend_dir")
    data class SupertrendDir(val side: Side = Side.BULLISH, val period: Int = 10, val factor: Double = 3.0) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val d = Supertrend.compute(s.highs, s.lows, s.closes, period, factor).dir
            val want = if (side == Side.BULLISH) 1 else -1
            return BooleanArray(s.size) { d[it] == want }
        }
        override fun describe() = "Supertrend($period,${fmt(factor)}) is ${if (side == Side.BULLISH) "up" else "down"}"
    }

    /** Volume ≥ [mult] × its [period]-bar average. Deriv has no volume, so this is never true there. */
    @Serializable
    @SerialName("volume_spike")
    data class VolumeSpike(val mult: Double = 2.0, val period: Int = 20) : Condition() {
        override fun signal(s: CandleSeries) = BooleanArray(s.size) { Patterns.volumeSpike(s, it, mult, period) }
        override fun describe() = "Volume ≥ ${fmt(mult)}× its $period-bar average"
    }

    /**
     * A high-impact news event for this symbol's currencies is between [beforeMin] minutes ahead and
     * [afterMin] minutes ago. Uses the calendar the app has loaded (this week), so older bars are false.
     */
    @Serializable
    @SerialName("news_near")
    data class NewsNear(val beforeMin: Int = 0, val afterMin: Int = 30) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val events = NewsCalendar.events
            val tf = s.timeframeMinutes * 60L
            return BooleanArray(s.size) { i ->
                // judged at the bar's close — the moment an on-close alert looks at it
                NewsCalendar.near(s.symbol, s.candles[i].timeSec + tf, beforeMin, afterMin, events) != null
            }
        }
        override fun describe() = when {
            beforeMin == 0 -> "Within $afterMin min after high-impact news"
            afterMin == 0 -> "Within $beforeMin min before high-impact news"
            else -> "From $beforeMin min before to $afterMin min after high-impact news"
        }
    }

    // ------------------------------------------------------------------------ market condition (v1.7)

    /**
     * The app's own trend read (SPEC §6): EMA20/50 order plus ADX ≥ [minAdx]. [TrendTag.UNKNOWN] means
     * "the app cannot read this", which never matches UP/DOWN/RANGE — the opposite of the old behaviour
     * where missing data silently became "ranging".
     */
    @Serializable
    @SerialName("trend_is")
    data class TrendIs(val trend: TrendTag = TrendTag.UP, val minAdx: Double = 20.0) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            if (s.size < 60) return BooleanArray(s.size)
            val e20 = MovingAverage.ema(s.closes, 20)
            val e50 = MovingAverage.ema(s.closes, 50)
            val adx = Adx.compute(s.highs, s.lows, s.closes).adx
            return BooleanArray(s.size) { i ->
                val a = Series.valueOrNull(e20[i])
                val b = Series.valueOrNull(e50[i])
                val x = Series.valueOrNull(adx[i])
                when (trend) {
                    TrendTag.UP -> a != null && b != null && x != null && x >= minAdx && a > b
                    TrendTag.DOWN -> a != null && b != null && x != null && x >= minAdx && a < b
                    TrendTag.RANGE -> x != null && x < minAdx
                    TrendTag.UNKNOWN -> a == null || b == null || x == null
                }
            }
        }

        override fun describe() = when (trend) {
            TrendTag.UP -> "Trend is up (ADX ≥ ${fmt(minAdx)})"
            TrendTag.DOWN -> "Trend is down (ADX ≥ ${fmt(minAdx)})"
            TrendTag.RANGE -> "No trend — ADX below ${fmt(minAdx)}"
            TrendTag.UNKNOWN -> "Trend can't be read (data problem)"
        }
    }

    /** The volatility bucket of SPEC §6: ATR14 versus its 50-bar average. */
    @Serializable
    @SerialName("volatility_is")
    data class VolatilityIs(val tag: VolTag = VolTag.WILD) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = atrRatio(s)
            return BooleanArray(s.size) { i ->
                val v = Series.valueOrNull(r[i])
                v != null && when (tag) {
                    VolTag.QUIET -> v < 0.7
                    VolTag.NORMAL -> v in 0.7..1.5
                    VolTag.WILD -> v > 1.5
                }
            }
        }

        override fun describe() = "Volatility is ${tag.label.lowercase()}"
    }

    /**
     * A squeeze: quiet ATR *and* the last [period] bars inside [spanAtrMult]× ATR. This is the state a
     * volatility-breakout strategy should be waiting in — note it is the opposite of `volatility is wild`,
     * so "wild" alone structurally misses the bar right before the break.
     */
    @Serializable
    @SerialName("compression")
    data class CompressionIs(
        val period: Int = 20,
        val maxAtrRatio: Double = 0.7,
        val spanAtrMult: Double = 3.0,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val r = atrRatio(s)
            val atr = Atr.compute(s.highs, s.lows, s.closes, 14)
            return BooleanArray(s.size) { i ->
                val ratio = Series.valueOrNull(r[i])
                val a = Series.valueOrNull(atr[i])
                if (i < period || ratio == null || a == null) false
                else {
                    var hh = Double.NEGATIVE_INFINITY
                    var ll = Double.POSITIVE_INFINITY
                    for (j in i - period + 1..i) {
                        hh = maxOf(hh, s.highs[j])
                        ll = minOf(ll, s.lows[j])
                    }
                    ratio < maxAtrRatio && (hh - ll) < spanAtrMult * a
                }
            }
        }

        override fun describe() =
            "Squeeze: $period-bar range inside ${fmt(spanAtrMult)}× ATR while ATR is below ${fmt(maxAtrRatio)}× normal"
    }

    /**
     * The composite trend-shift signal: a new structure extreme, a Supertrend flip inside the last
     * [flipWithin] bars, and ADX ≥ [minAdx]. The structure break is a one-bar event, so this fires once
     * per shift rather than on every new high — the difference between "the trend changed" and "the
     * trend continued".
     */
    @Serializable
    @SerialName("trend_shift")
    data class TrendShift(
        val side: Side = Side.BULLISH,
        val lookback: Int = 20,
        val flipWithin: Int = 5,
        val minAdx: Double = 20.0,
        val stPeriod: Int = 10,
        val stFactor: Double = 3.0,
    ) : Condition() {
        override fun signal(s: CandleSeries): BooleanArray {
            val out = BooleanArray(s.size)
            if (s.size < lookback + 2) return out
            val adx = Adx.compute(s.highs, s.lows, s.closes).adx
            val dir = Supertrend.compute(s.highs, s.lows, s.closes, stPeriod, stFactor).dir
            val want = if (side == Side.BULLISH) 1 else -1
            for (i in 1 until s.size) {
                val a = Series.valueOrNull(adx[i]) ?: continue
                if (a < minAdx || dir[i] != want) continue
                var flipped = false
                for (k in 1..flipWithin) {
                    val j = i - k
                    if (j < 1) break
                    if (dir[j] == want && dir[j - 1] == -want) {
                        flipped = true
                        break
                    }
                }
                if (!flipped) continue
                out[i] = if (side == Side.BULLISH) {
                    var hh = Double.NEGATIVE_INFINITY
                    for (j in maxOf(0, i - lookback) until i) hh = maxOf(hh, s.highs[j])
                    s.closes[i] > hh
                } else {
                    var ll = Double.POSITIVE_INFINITY
                    for (j in maxOf(0, i - lookback) until i) ll = minOf(ll, s.lows[j])
                    s.closes[i] < ll
                }
            }
            return out
        }

        override fun describe(): String {
            val dir = if (side == Side.BULLISH) "up" else "down"
            val edge = if (side == Side.BULLISH) "high" else "low"
            return "Trend shift $dir: new $lookback-bar $edge + Supertrend($stPeriod,${fmt(stFactor)}) flip " +
                "within $flipWithin bars + ADX ≥ ${fmt(minAdx)}"
        }
    }

    companion object {
        internal fun crossLevel(values: DoubleArray, level: Double, cross: Cross): BooleanArray =
            BooleanArray(values.size) { i ->
                i >= 1 && Series.defined(values[i - 1]) && Series.defined(values[i]) &&
                    if (cross == Cross.ABOVE) values[i - 1] <= level && values[i] > level
                    else values[i - 1] >= level && values[i] < level
            }

        internal fun crossArr(a: DoubleArray, b: DoubleArray, cross: Cross): BooleanArray =
            BooleanArray(a.size) { i ->
                if (cross == Cross.ABOVE) Series.crossedAbove(a, b, i) else Series.crossedBelow(a, b, i)
            }

        internal fun cmpLevel(values: DoubleArray, level: Double, compare: Compare): BooleanArray =
            BooleanArray(values.size) { i ->
                Series.defined(values[i]) && if (compare == Compare.GREATER) values[i] > level else values[i] < level
            }

        internal fun cmpArr(a: DoubleArray, b: DoubleArray, compare: Compare): BooleanArray =
            BooleanArray(a.size) { i ->
                Series.defined(a[i]) && Series.defined(b[i]) && if (compare == Compare.GREATER) a[i] > b[i] else a[i] < b[i]
            }

        internal fun ma(values: DoubleArray, period: Int, kind: MaKind): DoubleArray =
            if (kind == MaKind.EMA) MovingAverage.ema(values, period) else MovingAverage.sma(values, period)

        fun atrRatio(s: CandleSeries, period: Int = 14, base: Int = 50): DoubleArray {
            val atr = Atr.compute(s.highs, s.lows, s.closes, period)
            val first = atr.indexOfFirst { Series.defined(it) }
            val out = DoubleArray(s.size) { Double.NaN }
            if (first < 0) return out
            for (i in first + base - 1 until s.size) {
                var sum = 0.0
                for (j in i - base + 1..i) sum += atr[j]
                val avg = sum / base
                if (avg > 0) out[i] = atr[i] / avg
            }
            return out
        }

        fun fmt(v: Double): String {
            if (v == Math.floor(v) && kotlin.math.abs(v) < 1e9) return v.toLong().toString()
            val digits = when {
                kotlin.math.abs(v) >= 1000 -> 2
                kotlin.math.abs(v) >= 1 -> 4
                else -> 6
            }
            return "%.${digits}f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
        }
    }
}
