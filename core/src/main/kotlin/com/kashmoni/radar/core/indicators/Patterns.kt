package com.kashmoni.radar.core.indicators

import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Classic candle patterns on bar i (same rules as the old Kash Moni Trader app).
 * Each returns the pattern's name, or null.
 */
object Patterns {

    @Serializable
    enum class Kind(val label: String) {
        ANY("Any pattern"),
        ENGULFING("Engulfing"),
        PIN_BAR("Pin bar / hammer"),
        STAR("Morning / evening star"),
        STRONG_CLOSE("Strong close beyond previous bar"),
    }

    private fun body(s: CandleSeries, i: Int) = abs(s.closes[i] - s.opens[i])
    private fun range(s: CandleSeries, i: Int) = s.highs[i] - s.lows[i]
    private fun upper(s: CandleSeries, i: Int) = s.highs[i] - maxOf(s.opens[i], s.closes[i])
    private fun lower(s: CandleSeries, i: Int) = minOf(s.opens[i], s.closes[i]) - s.lows[i]
    private fun bull(s: CandleSeries, i: Int) = s.closes[i] > s.opens[i]
    private fun bear(s: CandleSeries, i: Int) = s.closes[i] < s.opens[i]

    fun bullish(s: CandleSeries, i: Int, kind: Kind = Kind.ANY): String? {
        if (i < 2 || i >= s.size) return null
        val r = range(s, i)
        if (r <= 0) return null
        val p = i - 1
        val pp = i - 2
        fun on(k: Kind) = kind == Kind.ANY || kind == k
        if (on(Kind.ENGULFING) && bear(s, p) && bull(s, i) && s.closes[i] >= s.opens[p] && s.opens[i] <= s.closes[p] && body(s, i) > body(s, p))
            return "Bullish engulfing"
        if (on(Kind.PIN_BAR) && lower(s, i) >= 2 * body(s, i) && lower(s, i) >= 0.6 * r && upper(s, i) <= 0.25 * r)
            return "Bullish pin bar"
        if (on(Kind.STAR) && bear(s, pp) && range(s, pp) > 0 && body(s, pp) >= 0.5 * range(s, pp) &&
            body(s, p) <= 0.5 * body(s, pp) && bull(s, i) && s.closes[i] > (s.opens[pp] + s.closes[pp]) / 2
        ) return "Morning star"
        if (on(Kind.STRONG_CLOSE) && bull(s, i) && s.closes[i] > s.highs[p] && body(s, i) >= 0.5 * r)
            return "Strong close above previous high"
        return null
    }

    fun bearish(s: CandleSeries, i: Int, kind: Kind = Kind.ANY): String? {
        if (i < 2 || i >= s.size) return null
        val r = range(s, i)
        if (r <= 0) return null
        val p = i - 1
        val pp = i - 2
        fun on(k: Kind) = kind == Kind.ANY || kind == k
        if (on(Kind.ENGULFING) && bull(s, p) && bear(s, i) && s.closes[i] <= s.opens[p] && s.opens[i] >= s.closes[p] && body(s, i) > body(s, p))
            return "Bearish engulfing"
        if (on(Kind.PIN_BAR) && upper(s, i) >= 2 * body(s, i) && upper(s, i) >= 0.6 * r && lower(s, i) <= 0.25 * r)
            return "Bearish pin bar"
        if (on(Kind.STAR) && bull(s, pp) && range(s, pp) > 0 && body(s, pp) >= 0.5 * range(s, pp) &&
            body(s, p) <= 0.5 * body(s, pp) && bear(s, i) && s.closes[i] < (s.opens[pp] + s.closes[pp]) / 2
        ) return "Evening star"
        if (on(Kind.STRONG_CLOSE) && bear(s, i) && s.closes[i] < s.lows[p] && body(s, i) >= 0.5 * r)
            return "Strong close below previous low"
        return null
    }

    /** Volume of bar i ≥ [mult] × the average of the [period] bars before it. Never true without volume (Deriv). */
    fun volumeSpike(s: CandleSeries, i: Int, mult: Double = 1.5, period: Int = 20): Boolean {
        if (i < period || i >= s.size) return false
        val v = s.volumes[i]
        if (v <= 0) return false
        var sum = 0.0
        for (j in i - period until i) sum += s.volumes[j]
        val avg = sum / period
        return avg > 0 && v >= mult * avg
    }
}
