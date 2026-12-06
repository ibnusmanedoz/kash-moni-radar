package com.kashmoni.radar.core.indicators

/**
 * MACD — MT5's iMACD(fast 12, slow 26, signal 9, PRICE_CLOSE).
 *
 *     main   = EMA(fast) − EMA(slow)
 *     signal = SMA(main, signal)        ← MT5 uses a SIMPLE average for the signal line
 *     hist   = main − signal            (MT5 draws "main" as the histogram; this is the
 *                                        conventional histogram used by "hist crosses zero")
 */
object Macd {

    const val DEFAULT_FAST = 12
    const val DEFAULT_SLOW = 26
    const val DEFAULT_SIGNAL = 9

    class Result(val main: DoubleArray, val signal: DoubleArray, val hist: DoubleArray)

    fun compute(
        values: DoubleArray,
        fast: Int = DEFAULT_FAST,
        slow: Int = DEFAULT_SLOW,
        signal: Int = DEFAULT_SIGNAL,
    ): Result {
        require(fast > 0 && slow > 0 && signal > 0) { "periods must be > 0" }
        val n = values.size
        val f = MovingAverage.ema(values, fast)
        val s = MovingAverage.ema(values, slow)
        val main = DoubleArray(n) { i ->
            if (Series.defined(f[i]) && Series.defined(s[i])) f[i] - s[i] else Double.NaN
        }

        val sig = DoubleArray(n) { Double.NaN }
        val firstMain = main.indexOfFirst { Series.defined(it) }
        if (firstMain >= 0) {
            for (i in firstMain + signal - 1 until n) {
                var acc = 0.0
                for (j in i - signal + 1..i) acc += main[j]
                sig[i] = acc / signal
            }
        }
        val hist = DoubleArray(n) { i ->
            if (Series.defined(main[i]) && Series.defined(sig[i])) main[i] - sig[i] else Double.NaN
        }
        return Result(main, sig, hist)
    }
}
