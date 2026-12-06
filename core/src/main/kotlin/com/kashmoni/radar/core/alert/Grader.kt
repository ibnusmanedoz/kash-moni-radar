package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.BiasTag
import com.kashmoni.radar.core.strategy.MarketReader

/**
 * Grades a signal A/B/C by how many independent confirmations agree with its direction:
 * higher-timeframe trend, a candle pattern, a strong trend (ADX ≥ 25), a volume spike (when the
 * feed has volume) and — for altcoins — strength against BTC. Confirmations that can't be judged
 * (no volume, no higher-TF data) are left out rather than counted as failures.
 */
object Grader {

    class Result(val grade: Grade, val ok: List<String>, val missing: List<String>) {
        fun line(): String = buildString {
            append("Grade ").append(grade.name)
            if (ok.isNotEmpty()) append(" · ✓ ").append(ok.joinToString(", "))
            if (missing.isNotEmpty()) append(" · ✗ ").append(missing.joinToString(", "))
        }
    }

    /** The timeframe used as "higher timeframe" for a rule on [tfMin]. */
    fun higherTf(tfMin: Int): Int? = when {
        tfMin < 15 -> 60
        tfMin < 240 -> 240
        tfMin < 1440 -> 1440
        else -> null
    }

    /**
     * [s] = the bars the alert was judged on, signal on its last bar. [buy] = signal direction.
     * [htf] = higher-timeframe closed bars; [btc] = BTCUSDT on the same timeframe (crypto only, not BTC itself).
     */
    fun grade(s: CandleSeries, buy: Boolean, htf: CandleSeries?, btc: CandleSeries?): Result? {
        if (s.size < 30) return null
        val i = s.size - 1
        val ok = ArrayList<String>()
        val missing = ArrayList<String>()
        fun add(name: String, pass: Boolean) = if (pass) ok.add(name) else missing.add(name)

        htf?.let { MarketReader.bias(it) }?.let { b ->
            add("higher-TF trend", if (buy) b == BiasTag.UP else b == BiasTag.DOWN)
        }
        val pattern = if (buy) Patterns.bullish(s, i) else Patterns.bearish(s, i)
        add(pattern?.lowercase() ?: "candle pattern", pattern != null)
        Series.valueOrNull(Adx.compute(s.highs, s.lows, s.closes).adx[i])?.let { adx ->
            add("strong trend (ADX %.0f)".format(java.util.Locale.US, adx), adx >= 25.0)
        }
        if (s.volumes[i] > 0) add("volume spike", Patterns.volumeSpike(s, i))
        if (btc != null && btc.size > 25 && s.size > 25) {
            val coin = pct(s, 24)
            val b = pct(btc, 24)
            if (coin != null && b != null) add(if (buy) "stronger than BTC" else "weaker than BTC", if (buy) coin > b else coin < b)
        }
        val avail = ok.size + missing.size
        val r = if (avail == 0) 0.5 else ok.size.toDouble() / avail
        val g = when {
            r >= 0.75 && avail >= 2 -> Grade.A
            r >= 0.5 -> Grade.B
            else -> Grade.C
        }
        return Result(g, ok, missing)
    }

    private fun pct(s: CandleSeries, bars: Int): Double? {
        val a = s.closes[s.size - 1 - bars]
        val b = s.closes[s.size - 1]
        return if (a > 0) (b / a - 1) * 100 else null
    }
}
