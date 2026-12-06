package com.kashmoni.radar.core.indicators

/**
 * Stochastic Oscillator — MT5's iStochastic(K, D, slowing, MODE_SMA, STO_LOWHIGH).
 *
 * MT5 does NOT take an SMA of a "fast %K". Its main line is a ratio of sums over the slowing window:
 *
 *     %K(i) = 100 * Σ(close − lowestLow(K)) / Σ(highestHigh(K) − lowestLow(K))   over [slowing] bars
 *     %D(i) = SMA(%K, D)
 *
 * If the summed range is zero (a perfectly flat tape) MT5 reports 100.
 */
object Stochastic {

    const val DEFAULT_K = 14
    const val DEFAULT_D = 3
    const val DEFAULT_SLOWING = 3

    class Result(val k: DoubleArray, val d: DoubleArray)

    fun compute(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        kPeriod: Int = DEFAULT_K,
        dPeriod: Int = DEFAULT_D,
        slowing: Int = DEFAULT_SLOWING,
    ): Result {
        require(kPeriod > 0 && dPeriod > 0 && slowing > 0) { "periods must be > 0" }
        require(highs.size == lows.size && lows.size == closes.size) { "OHLC arrays must be the same length" }
        val n = closes.size
        val num = DoubleArray(n) { Double.NaN }   // close − lowestLow
        val den = DoubleArray(n) { Double.NaN }   // highestHigh − lowestLow
        for (i in kPeriod - 1 until n) {
            var hh = highs[i]
            var ll = lows[i]
            for (j in i - kPeriod + 1..i) {
                if (highs[j] > hh) hh = highs[j]
                if (lows[j] < ll) ll = lows[j]
            }
            num[i] = closes[i] - ll
            den[i] = hh - ll
        }

        val k = DoubleArray(n) { Double.NaN }
        val firstK = kPeriod - 1 + slowing - 1
        for (i in firstK until n) {
            var sNum = 0.0
            var sDen = 0.0
            for (j in i - slowing + 1..i) {
                sNum += num[j]
                sDen += den[j]
            }
            k[i] = if (sDen == 0.0) 100.0 else 100.0 * sNum / sDen
        }

        val d = DoubleArray(n) { Double.NaN }
        for (i in firstK + dPeriod - 1 until n) {
            var s = 0.0
            for (j in i - dPeriod + 1..i) s += k[j]
            d[i] = s / dPeriod
        }
        return Result(k, d)
    }
}
