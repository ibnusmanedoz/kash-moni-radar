package com.kashmoni.radar.core.indicators

/**
 * Moving averages, MT5-compatible.
 *
 * MT5's built-in iMA() seeds an EMA with the SMA of the first [period] values and then applies
 * the usual k = 2 / (period + 1) recursion — it does NOT seed with the first value. Matching that
 * seed is what makes the line land on the same place as MT5's.
 *
 * Output arrays are the same length as the input. Positions that MT5 leaves undefined during
 * warm-up hold [Double.NaN]; use [defined] / [valueOrNull] rather than comparing to zero.
 */
object MovingAverage {

    fun sma(values: DoubleArray, period: Int): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size < period) return out
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    fun ema(values: DoubleArray, period: Int): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size < period) return out
        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var prev = sum / period            // SMA seed, as in MT5
        out[period - 1] = prev
        val k = 2.0 / (period + 1.0)
        for (i in period until values.size) {
            prev = (values[i] - prev) * k + prev
            out[i] = prev
        }
        return out
    }

    /** Smoothed MA: MT5's MODE_SMMA (i.e. a Wilder-smoothed average). */
    fun smma(values: DoubleArray, period: Int): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size < period) return out
        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var prev = sum / period
        out[period - 1] = prev
        for (i in period until values.size) {
            prev = (prev * (period - 1) + values[i]) / period
            out[i] = prev
        }
        return out
    }

    /** Linear-weighted MA, MT5's MODE_LWMA. */
    fun lwma(values: DoubleArray, period: Int): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size < period) return out
        val denom = period * (period + 1) / 2.0
        for (i in period - 1 until values.size) {
            var acc = 0.0
            for (j in 0 until period) acc += values[i - period + 1 + j] * (j + 1)
            out[i] = acc / denom
        }
        return out
    }
}

/** Small helpers for the NaN-padded arrays all indicators return. */
object Series {
    fun defined(v: Double): Boolean = !v.isNaN() && v.isFinite()

    fun valueOrNull(v: Double): Double? = if (defined(v)) v else null

    /** The most recent defined value, or null if the series is still warming up. */
    fun lastDefined(values: DoubleArray): Double? {
        for (i in values.indices.reversed()) if (defined(values[i])) return values[i]
        return null
    }

    fun crossedAbove(a: DoubleArray, b: DoubleArray, index: Int): Boolean {
        if (index < 1) return false
        val a0 = a[index - 1]; val b0 = b[index - 1]
        val a1 = a[index]; val b1 = b[index]
        if (!defined(a0) || !defined(b0) || !defined(a1) || !defined(b1)) return false
        return a0 <= b0 && a1 > b1
    }

    fun crossedBelow(a: DoubleArray, b: DoubleArray, index: Int): Boolean {
        if (index < 1) return false
        val a0 = a[index - 1]; val b0 = b[index - 1]
        val a1 = a[index]; val b1 = b[index]
        if (!defined(a0) || !defined(b0) || !defined(a1) || !defined(b1)) return false
        return a0 >= b0 && a1 < b1
    }
}
