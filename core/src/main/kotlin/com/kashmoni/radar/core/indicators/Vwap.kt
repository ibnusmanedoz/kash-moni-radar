package com.kashmoni.radar.core.indicators

import com.kashmoni.radar.core.model.CandleSeries

/**
 * Session VWAP anchored to the start of each UTC day (shifted by [offsetMinutes] to match a broker
 * server day if wanted). Price = typical (H+L+C)/3.
 *
 * Deriv's forex/metals/synthetic candles carry no volume; for those every bar weighs 1, which makes
 * this a time-weighted average (TWAP) — still a fair "fair value of the day" line.
 */
object Vwap {

    fun compute(s: CandleSeries, offsetMinutes: Int = 0): DoubleArray {
        val out = DoubleArray(s.size) { Double.NaN }
        val noVolume = s.candles.all { it.volume <= 0.0 }
        var day = Long.MIN_VALUE
        var pv = 0.0
        var vol = 0.0
        for (i in 0 until s.size) {
            val c = s.candles[i]
            val d = Math.floorDiv(c.timeSec + offsetMinutes * 60L, 86_400L)
            if (d != day) {
                day = d
                pv = 0.0
                vol = 0.0
            }
            val w = if (noVolume) 1.0 else c.volume
            pv += (c.high + c.low + c.close) / 3.0 * w
            vol += w
            out[i] = if (vol > 0) pv / vol else Double.NaN
        }
        return out
    }
}
