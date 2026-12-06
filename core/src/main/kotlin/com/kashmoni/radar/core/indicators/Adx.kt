package com.kashmoni.radar.core.indicators

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * ADX with +DI / −DI — MT5's built-in iADX() (ADX.mq5), which is NOT Wilder's version
 * (that one is iADXWilder). MT5's algorithm:
 *
 *  1. per bar: +DM = high − prevHigh, −DM = prevLow − low (negative → 0; only the larger survives,
 *     both 0 on a tie);  TR = max(high, prevClose) − min(low, prevClose)
 *  2. per bar: +DI_raw = 100·(+DM)/TR, −DI_raw = 100·(−DM)/TR   (0 when TR = 0)
 *  3. +DI, −DI = EMA(period) of the raw values;  DX = 100·|+DI − −DI| / (+DI + −DI)
 *  4. ADX = EMA(period) of DX
 *
 * The EMAs are MT5's ExponentialMA() recursion started from 0 at bar 0, so early values are biased;
 * we therefore report NaN for the first 2·period bars (warm-up), like the rest of the engine.
 */
object Adx {

    const val DEFAULT_PERIOD = 14

    class Result(val adx: DoubleArray, val plusDi: DoubleArray, val minusDi: DoubleArray)

    fun compute(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        period: Int = DEFAULT_PERIOD,
    ): Result {
        require(period > 0) { "period must be > 0" }
        require(highs.size == lows.size && lows.size == closes.size) { "OHLC arrays must be the same length" }
        val n = closes.size
        val k = 2.0 / (period + 1.0)
        val pd = DoubleArray(n)
        val md = DoubleArray(n)
        val ax = DoubleArray(n)

        for (i in 1 until n) {
            var plusDm = highs[i] - highs[i - 1]
            var minusDm = lows[i - 1] - lows[i]
            if (plusDm < 0) plusDm = 0.0
            if (minusDm < 0) minusDm = 0.0
            when {
                plusDm > minusDm -> minusDm = 0.0
                minusDm > plusDm -> plusDm = 0.0
                else -> { plusDm = 0.0; minusDm = 0.0 }
            }
            val tr = max(highs[i], closes[i - 1]) - min(lows[i], closes[i - 1])
            val pdiRaw = if (tr != 0.0) 100.0 * plusDm / tr else 0.0
            val mdiRaw = if (tr != 0.0) 100.0 * minusDm / tr else 0.0

            pd[i] = pdiRaw * k + pd[i - 1] * (1 - k)
            md[i] = mdiRaw * k + md[i - 1] * (1 - k)
            val sum = pd[i] + md[i]
            val dx = if (sum != 0.0) 100.0 * abs(pd[i] - md[i]) / sum else 0.0
            ax[i] = dx * k + ax[i - 1] * (1 - k)
        }

        val warm = 2 * period
        val adx = DoubleArray(n) { if (it >= warm) ax[it] else Double.NaN }
        val plus = DoubleArray(n) { if (it >= warm) pd[it] else Double.NaN }
        val minus = DoubleArray(n) { if (it >= warm) md[it] else Double.NaN }
        return Result(adx, plus, minus)
    }
}
