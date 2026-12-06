package com.kashmoni.radar.core.indicators

/**
 * Supertrend (the TradingView / common-EA version): bands at hl2 ± factor × ATR(period), each band
 * only allowed to tighten while price stays on its side; the trend flips when a close crosses the
 * opposite band. ATR is Wilder's, as in MT5's iATR.
 *
 * [dir] is +1 (up, line under price), −1 (down, line above price) or 0 while ATR warms up.
 */
object Supertrend {

    class Result(val line: DoubleArray, val dir: IntArray)

    fun compute(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray, period: Int = 10, factor: Double = 3.0): Result {
        val n = closes.size
        val atr = Atr.compute(highs, lows, closes, period)
        val line = DoubleArray(n) { Double.NaN }
        val dir = IntArray(n)
        var up = Double.NaN
        var dn = Double.NaN
        var trend = 0
        for (i in 0 until n) {
            val a = atr[i]
            if (!Series.defined(a)) continue
            val hl2 = (highs[i] + lows[i]) / 2.0
            var newUp = hl2 - factor * a
            var newDn = hl2 + factor * a
            if (trend == 0) {
                up = newUp; dn = newDn; trend = 1
                line[i] = up; dir[i] = trend
                continue
            }
            val prevClose = closes[i - 1]
            if (prevClose > up) newUp = maxOf(newUp, up)
            if (prevClose < dn) newDn = minOf(newDn, dn)
            trend = when {
                trend == -1 && closes[i] > dn -> 1
                trend == 1 && closes[i] < up -> -1
                else -> trend
            }
            up = newUp; dn = newDn
            line[i] = if (trend == 1) up else dn
            dir[i] = trend
        }
        return Result(line, dir)
    }
}
