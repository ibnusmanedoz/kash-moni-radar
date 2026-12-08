package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.CandleSeries

/**
 * Trend tag (SPEC §6).
 *
 * [UNKNOWN] means the app could not read the trend at all — not enough bars, or no ADX. It must never
 * be shown or scored as "ranging": three strategies *like* ranging, so folding "I don't know" into
 * RANGE quietly offered range trades on data the app could not actually read.
 */
enum class TrendTag(val tag: String, val label: String) {
    UP("trending_up", "Trending up"),
    RANGE("ranging", "Ranging"),
    DOWN("trending_down", "Trending down"),
    UNKNOWN("trend_unknown", "Trend unknown"),
}

/** Strength of the trend: ADX ≥ 25 strong, 20–25 weak. */
enum class TrendStrength(val tag: String?, val label: String) {
    NONE(null, "No trend"),
    WEAK("weak_trend", "Weak trend"),
    STRONG("strong_trend", "Strong trend"),
}

/** Whether a trend is fresh or tiring: ADX still rising = early, ADX rolling over = mature. */
enum class TrendAge(val tag: String?, val label: String) {
    NONE(null, "—"),
    EARLY("early_trend", "Early"),
    MATURE("mature_trend", "Mature"),
}

enum class VolTag(val tag: String, val label: String) {
    QUIET("quiet", "Quiet"), NORMAL("normal", "Normal volatility"), WILD("wild", "Wild")
}

enum class BiasTag(val label: String) { UP("up"), NEUTRAL("neutral"), DOWN("down") }

/**
 * The market condition tag of SPEC §6 for one symbol on one timeframe, e.g.
 * `trending_up · normal · london · htf_up · btc_up`. Strategies "like" or "avoid" these tags.
 */
data class MarketState(
    val trend: TrendTag,
    val volatility: VolTag,
    val session: Session,
    val htf: BiasTag?,
    val btc: BiasTag?,
    val adx: Double?,
    val atrRatio: Double?,
    val strength: TrendStrength = TrendStrength.NONE,
    val age: TrendAge = TrendAge.NONE,
    /** Consecutive closed bars where the EMA20/50 order has agreed with the trend. */
    val ageBars: Int = 0,
    /** A squeeze: quiet ATR *and* a 20-bar span that is small versus ATR — pre-breakout consolidation. */
    val compression: Boolean = false,
    /** Volatility far outside normal (ATR > 2× its average) — readings here deserve suspicion. */
    val erratic: Boolean = false,
    /** Inputs that could not be computed, e.g. "ADX". Empty = the whole state can be trusted. */
    val missing: List<String> = emptyList(),
) {
    val reliable: Boolean get() = missing.isEmpty()

    /** 0..1 — the share of the state that could actually be computed. */
    val confidence: Double get() = 1.0 - missing.size / 3.0

    val tags: Set<String> = buildSet {
        add(trend.tag)
        add(volatility.tag)
        add(session.tag)
        strength.tag?.let { add(it) }
        age.tag?.let { add(it) }
        if (compression) add("compression")
        if (erratic) add("erratic")
        htf?.let { add("htf_" + it.name.lowercase()) }
        btc?.let { add(if (it == BiasTag.NEUTRAL) "btc_flat" else "btc_" + it.name.lowercase()) }
    }
}

object MarketReader {

    /** ADX at or above this = a trend exists. */
    const val ADX_TREND = 20.0

    /** ADX at or above this = a strong trend. */
    const val ADX_STRONG = 25.0

    /** Compression test: the period-bar span must fit inside this many ATRs. */
    private const val SQUEEZE_SPAN_ATRS = 3.0

    private const val SQUEEZE_MAX_ATR_RATIO = 0.7

    private const val ERRATIC_ATR_RATIO = 2.0

    /**
     * Reads the condition tag at the last bar of [entry] (pass CLOSED bars). [htf] is the strategy's
     * trend timeframe, [btc] BTCUSDT on 4h for crypto symbols. Null when there are too few bars.
     */
    fun read(entry: CandleSeries, htf: CandleSeries? = null, btc: CandleSeries? = null): MarketState? {
        if (entry.size < 60) return null
        val i = entry.size - 1
        val c = entry.closes
        val e20All = MovingAverage.ema(c, 20)
        val e50All = MovingAverage.ema(c, 50)
        val e20 = e20All[i]
        val e50 = e50All[i]
        val adxArr = Adx.compute(entry.highs, entry.lows, c).adx
        val adx = Series.valueOrNull(adxArr[i])

        val missing = ArrayList<String>(2)
        val emaOk = Series.defined(e20) && Series.defined(e50)
        if (!emaOk) missing += "EMA20/50"
        if (adx == null) missing += "ADX"

        val up = emaOk && e20 > e50
        val down = emaOk && e20 < e50
        val trend = when {
            !emaOk || adx == null -> TrendTag.UNKNOWN
            adx!! >= ADX_TREND && up -> TrendTag.UP
            adx >= ADX_TREND && down -> TrendTag.DOWN
            else -> TrendTag.RANGE
        }
        val strength = when {
            adx == null || trend == TrendTag.RANGE || trend == TrendTag.UNKNOWN -> TrendStrength.NONE
            adx!! >= ADX_STRONG -> TrendStrength.STRONG
            else -> TrendStrength.WEAK
        }
        // Maturity: is ADX still climbing, or has it started to roll over?
        val adxBack = if (i >= 3) Series.valueOrNull(adxArr[i - 3]) else null
        val age = when {
            strength == TrendStrength.NONE -> TrendAge.NONE
            adx == null -> TrendAge.EARLY
            adxBack == null || adx!! > adxBack -> TrendAge.EARLY
            else -> TrendAge.MATURE
        }
        // How long has the EMA order held? A 3-bar-old "trend" and a 60-bar-old one are not the same trade.
        // Only meaningful when there is a trend: in a range the EMAs can still be crossed.
        var ageBars = 0
        if (trend == TrendTag.UP || trend == TrendTag.DOWN) {
            var j = i
            while (j >= 0) {
                val a = e20All[j]
                val b = e50All[j]
                if (!Series.defined(a) || !Series.defined(b)) break
                if (if (up) a > b else a < b) ageBars++ else break
                j--
            }
        }

        val ratio = Series.valueOrNull(Condition.atrRatio(entry)[i])
        if (ratio == null && "ATR" !in missing) missing += "ATR"
        val vol = when {
            ratio == null -> VolTag.NORMAL
            ratio < 0.7 -> VolTag.QUIET
            ratio > 1.5 -> VolTag.WILD
            else -> VolTag.NORMAL
        }

        val atr = Series.valueOrNull(Atr.compute(entry.highs, entry.lows, c, 14)[i])
        var compression = false
        var erratic = false
        if (ratio != null && atr != null && i >= 20) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in i - 19..i) {
                hh = maxOf(hh, entry.highs[j])
                ll = minOf(ll, entry.lows[j])
            }
            compression = ratio < SQUEEZE_MAX_ATR_RATIO && (hh - ll) < SQUEEZE_SPAN_ATRS * atr
            erratic = ratio > ERRATIC_ATR_RATIO
        }

        return MarketState(
            trend = trend,
            volatility = vol,
            session = Session.at(entry.candles[i].timeSec),
            htf = htf?.let { bias(it) },
            btc = btc?.let { bias(it) },
            adx = adx,
            atrRatio = ratio,
            strength = strength,
            age = age,
            ageBars = ageBars,
            compression = compression,
            erratic = erratic,
            missing = missing,
        )
    }

    /** EMA20 vs EMA50 with price on the same side = a directional bias; anything else is neutral. */
    fun bias(s: CandleSeries): BiasTag? {
        if (s.size < 50) return null
        val i = s.size - 1
        val e20 = MovingAverage.ema(s.closes, 20)[i]
        val e50 = MovingAverage.ema(s.closes, 50)[i]
        val close = s.closes[i]
        return when {
            e20 > e50 && close > e20 -> BiasTag.UP
            e20 < e50 && close < e20 -> BiasTag.DOWN
            else -> BiasTag.NEUTRAL
        }
    }
}
