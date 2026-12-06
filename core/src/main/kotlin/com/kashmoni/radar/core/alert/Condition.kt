package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Bollinger
import com.kashmoni.radar.core.indicators.Macd
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.model.CandleSeries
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

/**
 * One test against a symbol's candles. Every condition is evaluated at bar index [i] of a series
 * (the just-closed bar for "on candle close" alerts, the forming bar for "intra-candle" ones).
 *
 * Parameters default to MT5's defaults, so a freshly added condition behaves like MT5 out of the box.
 */
@Serializable
sealed class Condition {
    /** True when the condition holds at bar [i]. Never throws on short data — returns false instead. */
    abstract fun test(s: CandleSeries, i: Int): Boolean

    /** Plain-English description, e.g. "RSI(14) crosses below 30". */
    abstract fun describe(): String

    /** Bars needed before the condition can be true at all. */
    abstract val warmUp: Int

    protected fun ok(s: CandleSeries, i: Int): Boolean = i in 1 until s.size && s.size > warmUp

    // -------------------------------------------------------------------------------- price

    @Serializable
    @SerialName("price_cross")
    data class PriceCross(val level: Double, val cross: Cross) : Condition() {
        override val warmUp get() = 2
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            return crossesLevel(s.closes, level, i, cross)
        }
        override fun describe() = "Price ${cross.label} ${fmt(level)}"
    }

    @Serializable
    @SerialName("price_compare")
    data class PriceCompare(val level: Double, val compare: Compare) : Condition() {
        override val warmUp get() = 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (i !in 0 until s.size) return false
            return holds(s.closes[i], level, compare)
        }
        override fun describe() = "Price ${compare.label} ${fmt(level)}"
    }

    /** The bar's high–low range touched the level (useful intra-candle). */
    @Serializable
    @SerialName("price_touch")
    data class PriceTouch(val level: Double) : Condition() {
        override val warmUp get() = 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (i !in 0 until s.size) return false
            val c = s.candles[i]
            return c.low <= level && level <= c.high
        }
        override fun describe() = "Price touches ${fmt(level)}"
    }

    // -------------------------------------------------------------------------------- RSI

    @Serializable
    @SerialName("rsi_cross")
    data class RsiCross(val level: Double = 30.0, val cross: Cross = Cross.ABOVE, val period: Int = 14) : Condition() {
        override val warmUp get() = period + 2
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            return crossesLevel(Rsi.compute(s.closes, period), level, i, cross)
        }
        override fun describe() = "RSI($period) ${cross.label} ${fmt(level)}"
    }

    @Serializable
    @SerialName("rsi_compare")
    data class RsiCompare(val level: Double = 30.0, val compare: Compare = Compare.LESS, val period: Int = 14) : Condition() {
        override val warmUp get() = period + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val v = Rsi.compute(s.closes, period)[i]
            return Series.defined(v) && holds(v, level, compare)
        }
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
        override val warmUp get() = k + slowing + d
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val r = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing)
            val crossed = if (cross == Cross.ABOVE) Series.crossedAbove(r.k, r.d, i) else Series.crossedBelow(r.k, r.d, i)
            if (!crossed || zone == null) return crossed
            val prevK = r.k[i - 1]
            return if (cross == Cross.ABOVE) prevK < zone else prevK > 100.0 - zone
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
        override val warmUp get() = k + slowing + d
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val r = Stochastic.compute(s.highs, s.lows, s.closes, k, d, slowing)
            val v = if (line == StochLine.K) r.k[i] else r.d[i]
            return Series.defined(v) && holds(v, level, compare)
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
        override val warmUp get() = slow + signal + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val r = Macd.compute(s.closes, fast, slow, signal)
            return if (cross == Cross.ABOVE) Series.crossedAbove(r.main, r.signal, i) else Series.crossedBelow(r.main, r.signal, i)
        }
        override fun describe() = "MACD($fast,$slow,$signal) line ${cross.label} signal"
    }

    @Serializable
    @SerialName("macd_zero_cross")
    data class MacdZeroCross(
        val cross: Cross = Cross.ABOVE,
        val fast: Int = 12, val slow: Int = 26, val signal: Int = 9,
    ) : Condition() {
        override val warmUp get() = slow + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            return crossesLevel(Macd.compute(s.closes, fast, slow, signal).main, 0.0, i, cross)
        }
        override fun describe() = "MACD($fast,$slow,$signal) line ${cross.label} zero"
    }

    // -------------------------------------------------------------------------------- moving averages

    @Serializable
    @SerialName("ma_cross")
    data class MaCross(
        val fast: Int = 20, val slow: Int = 50,
        val cross: Cross = Cross.ABOVE,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override val warmUp get() = maxOf(fast, slow) + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val a = ma(s.closes, fast, kind)
            val b = ma(s.closes, slow, kind)
            return if (cross == Cross.ABOVE) Series.crossedAbove(a, b, i) else Series.crossedBelow(a, b, i)
        }
        override fun describe() = "$kind($fast) ${cross.label} $kind($slow)"
    }

    @Serializable
    @SerialName("price_ma_cross")
    data class PriceMaCross(
        val period: Int = 20,
        val cross: Cross = Cross.ABOVE,
        val kind: MaKind = MaKind.EMA,
    ) : Condition() {
        override val warmUp get() = period + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val m = ma(s.closes, period, kind)
            return if (cross == Cross.ABOVE) Series.crossedAbove(s.closes, m, i) else Series.crossedBelow(s.closes, m, i)
        }
        override fun describe() = "Price ${cross.label} $kind($period)"
    }

    // -------------------------------------------------------------------------------- Bollinger

    @Serializable
    @SerialName("bollinger_cross")
    data class BollingerCross(
        val band: Band = Band.LOWER,
        val cross: Cross = Cross.BELOW,
        val period: Int = 20, val deviation: Double = 2.0,
    ) : Condition() {
        override val warmUp get() = period + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val r = Bollinger.compute(s.closes, period, deviation)
            val line = when (band) { Band.UPPER -> r.upper; Band.MIDDLE -> r.middle; Band.LOWER -> r.lower }
            return if (cross == Cross.ABOVE) Series.crossedAbove(s.closes, line, i) else Series.crossedBelow(s.closes, line, i)
        }
        override fun describe() = "Price ${cross.label} Bollinger($period,${fmt(deviation)}) ${band.label}"
    }

    // -------------------------------------------------------------------------------- ADX

    @Serializable
    @SerialName("adx_compare")
    data class AdxCompare(val level: Double = 25.0, val compare: Compare = Compare.GREATER, val period: Int = 14) : Condition() {
        override val warmUp get() = 2 * period + 1
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val v = Adx.compute(s.highs, s.lows, s.closes, period).adx[i]
            return Series.defined(v) && holds(v, level, compare)
        }
        override fun describe() = "ADX($period) ${compare.label} ${fmt(level)}"
    }

    /** +DI crosses −DI (ABOVE = bullish: +DI crosses above −DI). */
    @Serializable
    @SerialName("di_cross")
    data class DiCross(val cross: Cross = Cross.ABOVE, val period: Int = 14) : Condition() {
        override val warmUp get() = 2 * period + 2
        override fun test(s: CandleSeries, i: Int): Boolean {
            if (!ok(s, i)) return false
            val r = Adx.compute(s.highs, s.lows, s.closes, period)
            return if (cross == Cross.ABOVE) Series.crossedAbove(r.plusDi, r.minusDi, i) else Series.crossedBelow(r.plusDi, r.minusDi, i)
        }
        override fun describe() = "+DI($period) ${cross.label} −DI"
    }

    companion object {
        internal fun crossesLevel(values: DoubleArray, level: Double, i: Int, cross: Cross): Boolean {
            if (i < 1 || i >= values.size) return false
            val a = values[i - 1]
            val b = values[i]
            if (!Series.defined(a) || !Series.defined(b)) return false
            return if (cross == Cross.ABOVE) a <= level && b > level else a >= level && b < level
        }

        internal fun holds(v: Double, level: Double, compare: Compare): Boolean =
            if (compare == Compare.GREATER) v > level else v < level

        internal fun ma(values: DoubleArray, period: Int, kind: MaKind): DoubleArray =
            if (kind == MaKind.EMA) MovingAverage.ema(values, period) else MovingAverage.sma(values, period)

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
