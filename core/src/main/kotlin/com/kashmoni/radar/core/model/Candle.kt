package com.kashmoni.radar.core.model

/**
 * One OHLC bar.
 *
 * [timeSec] is the bar's OPEN time in Unix seconds (UTC). Session logic (London/NY/Asia) is
 * applied later by adding the per-symbol server offset from settings, exactly like MT5.
 */
data class Candle(
    val timeSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0,
) {
    val range: Double get() = high - low
    val isBullish: Boolean get() = close >= open
}

/**
 * Which price an indicator is applied to. Mirrors MT5's "Apply to" dropdown so a user can
 * reproduce any MT5 indicator exactly.
 */
enum class AppliedPrice {
    CLOSE,
    OPEN,
    HIGH,
    LOW,
    /** (high + low) / 2 */
    MEDIAN,
    /** (high + low + close) / 3 */
    TYPICAL,
    /** (high + low + 2 * close) / 4 */
    WEIGHTED;

    fun of(c: Candle): Double = when (this) {
        CLOSE -> c.close
        OPEN -> c.open
        HIGH -> c.high
        LOW -> c.low
        MEDIAN -> (c.high + c.low) / 2.0
        TYPICAL -> (c.high + c.low + c.close) / 3.0
        WEIGHTED -> (c.high + c.low + 2.0 * c.close) / 4.0
    }

    fun series(candles: List<Candle>): DoubleArray = DoubleArray(candles.size) { of(candles[it]) }
}

/**
 * A symbol's bars on one timeframe, oldest first. The last element is the bar currently
 * forming (intra-candle) unless the feed only delivers closed bars.
 */
class CandleSeries(
    val symbol: String,
    val timeframeMinutes: Int,
    val candles: List<Candle>,
    /**
     * v1.18 — real candles of higher timeframes (minutes → series) that conditions reading a trend
     * timeframe use instead of rebuilding it from these candles. Empty = rebuild (always works, but
     * needs many more of these candles for a big gap such as 1h over 1m).
     */
    val higher: Map<Int, CandleSeries> = emptyMap(),
) {
    /** The same candles with [extra] higher-timeframe series attached. */
    fun withHigher(extra: Map<Int, CandleSeries>): CandleSeries =
        if (extra.isEmpty()) this else CandleSeries(symbol, timeframeMinutes, candles, higher + extra)

    val size: Int get() = candles.size
    val isEmpty: Boolean get() = candles.isEmpty()

    val closes: DoubleArray = DoubleArray(candles.size) { candles[it].close }
    val opens: DoubleArray = DoubleArray(candles.size) { candles[it].open }
    val highs: DoubleArray = DoubleArray(candles.size) { candles[it].high }
    val lows: DoubleArray = DoubleArray(candles.size) { candles[it].low }
    val volumes: DoubleArray = DoubleArray(candles.size) { candles[it].volume }

    fun last(): Candle? = candles.lastOrNull()

    /** Bars after dropping the still-forming last one — what a "candle close" alert evaluates on. */
    fun closedOnly(): CandleSeries =
        if (candles.isEmpty()) this else CandleSeries(symbol, timeframeMinutes, candles.dropLast(1), higher)
}
