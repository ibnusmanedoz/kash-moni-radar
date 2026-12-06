package com.kashmoni.radar.core.indicators

import kotlin.math.abs
import kotlin.math.max

/**
 * ATR and true range — MT5's iATR().
 *
 * TR(i) = max(high(i) - low(i), |high(i) - close(i-1)|, |low(i) - close(i-1)|)
 * The first ATR (index = period) is the simple mean of TR(1..period); every later value is
 * Wilder-smoothed. TR(0) is undefined, so index 0 is always NaN.
 */
object Atr {

    const val DEFAULT_PERIOD = 14

    fun trueRange(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray): DoubleArray {
        require(highs.size == lows.size && lows.size == closes.size) { "OHLC arrays must be the same length" }
        val out = DoubleArray(highs.size) { Double.NaN }
        for (i in 1 until highs.size) {
            val prevClose = closes[i - 1]
            out[i] = max(highs[i] - lows[i], max(abs(highs[i] - prevClose), abs(lows[i] - prevClose)))
        }
        return out
    }

    fun compute(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        period: Int = DEFAULT_PERIOD,
    ): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val tr = trueRange(highs, lows, closes)
        val out = DoubleArray(closes.size) { Double.NaN }
        if (closes.size <= period) return out

        var sum = 0.0
        for (i in 1..period) sum += tr[i]
        var prev = sum / period
        out[period] = prev
        for (i in period + 1 until closes.size) {
            prev = (prev * (period - 1) + tr[i]) / period
            out[i] = prev
        }
        return out
    }
}
