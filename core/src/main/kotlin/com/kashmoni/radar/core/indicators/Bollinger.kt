package com.kashmoni.radar.core.indicators

import kotlin.math.sqrt

/**
 * Bollinger Bands — MT5's iBands(period 20, shift 0, deviation 2.0, PRICE_CLOSE).
 *
 * Basis is a SIMPLE moving average (not EMA) and the standard deviation is the population one
 * (divide by period, not period − 1), exactly as MT5 computes it.
 */
object Bollinger {

    const val DEFAULT_PERIOD = 20
    const val DEFAULT_DEVIATION = 2.0

    class Result(val middle: DoubleArray, val upper: DoubleArray, val lower: DoubleArray)

    fun compute(
        values: DoubleArray,
        period: Int = DEFAULT_PERIOD,
        deviation: Double = DEFAULT_DEVIATION,
    ): Result {
        require(period > 0) { "period must be > 0" }
        val n = values.size
        val mid = MovingAverage.sma(values, period)
        val up = DoubleArray(n) { Double.NaN }
        val lo = DoubleArray(n) { Double.NaN }
        for (i in period - 1 until n) {
            var acc = 0.0
            for (j in i - period + 1..i) {
                val d = values[j] - mid[i]
                acc += d * d
            }
            val sd = sqrt(acc / period)
            up[i] = mid[i] + deviation * sd
            lo[i] = mid[i] - deviation * sd
        }
        return Result(mid, up, lo)
    }
}
