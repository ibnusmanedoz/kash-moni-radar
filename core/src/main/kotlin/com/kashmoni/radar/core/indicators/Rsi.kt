package com.kashmoni.radar.core.indicators

/**
 * RSI with Wilder smoothing — MT5's iRSI().
 *
 * MT5: first value at index [period] uses the simple average of the first [period] gains/losses,
 * then every later value is Wilder-smoothed: avg = (avg * (period - 1) + current) / period.
 * If there are no losses at all, MT5 reports 100 (and 0 if there are no gains).
 */
object Rsi {

    const val DEFAULT_PERIOD = 14

    fun compute(values: DoubleArray, period: Int = DEFAULT_PERIOD): DoubleArray {
        require(period > 0) { "period must be > 0" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size <= period) return out

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val d = values[i] - values[i - 1]
            if (d > 0) gainSum += d else lossSum -= d
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = fromAverages(avgGain, avgLoss)

        for (i in period + 1 until values.size) {
            val d = values[i] - values[i - 1]
            avgGain = (avgGain * (period - 1) + if (d > 0) d else 0.0) / period
            avgLoss = (avgLoss * (period - 1) + if (d < 0) -d else 0.0) / period
            out[i] = fromAverages(avgGain, avgLoss)
        }
        return out
    }

    private fun fromAverages(avgGain: Double, avgLoss: Double): Double = when {
        avgLoss == 0.0 && avgGain == 0.0 -> 50.0     // perfectly flat tape
        avgLoss == 0.0 -> 100.0
        avgGain == 0.0 -> 0.0
        else -> 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
    }
}
