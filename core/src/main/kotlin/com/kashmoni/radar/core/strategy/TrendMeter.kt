package com.kashmoni.radar.core.strategy

import kotlin.math.roundToInt

/**
 * The Markets-list trend glyph (v1.10.1): how much of a bar a trend reading fills, and how many of
 * [BARS] signal bars stand up for it.
 *
 * Length is deliberately **not** `adx / 100`. Raw ADX on FX, metals and indices lives between roughly
 * 8 and 60, so a linear scale would leave every bar in the bottom third of the track and read as
 * broken. This curve spreads the readings that matter apart and puts the app's own thresholds on the
 * bar — [MarketReader.ADX_TREND] (a trend exists) at 45% of the track, [MarketReader.ADX_STRONG] at
 * 65% — so crossing the 20/25 line is visible instead of hiding at a fifth of a bar, and a "strong"
 * reading always stands at least three of the four bars up. Past [ADX_FULL] the bar is simply full.
 *
 * What the glyph says is **movement strength, nothing else**. It is not a probability of the next
 * trade working and must never be labelled as one; direction comes from the trend tag beside it.
 */
object TrendMeter {

    /** Bars in the glyph. */
    const val BARS = 4

    /** ADX at or above this fills the bar completely. */
    const val ADX_FULL = 45.0

    /**
     * Fraction of the track an [adx] reading fills, 0..1. A missing reading is 0 — callers draw that
     * dashed, because "no reading" must never be rendered as "flat".
     */
    fun fill(adx: Double?): Double {
        val a = adx ?: return 0.0
        if (a.isNaN() || a <= 0.0) return 0.0
        val trend = MarketReader.ADX_TREND   // 20.0 -> 45%, 2 of 4 bars
        val strong = MarketReader.ADX_STRONG // 25.0 -> 65%, 3 of 4 bars
        val f = when {
            a >= ADX_FULL -> 1.0
            a <= trend -> 0.45 * (a / trend)
            a <= strong -> 0.45 + 0.20 * ((a - trend) / (strong - trend))
            else -> 0.65 + 0.35 * ((a - strong) / (ADX_FULL - strong))
        }
        return f.coerceIn(0.0, 1.0)
    }

    /** How many of [BARS] bars stand up for [adx]: 0..[BARS]. */
    fun bars(adx: Double?): Int {
        val f = fill(adx)
        if (f <= 0.05) return 0
        return (f * BARS).roundToInt().coerceIn(1, BARS)
    }
}
