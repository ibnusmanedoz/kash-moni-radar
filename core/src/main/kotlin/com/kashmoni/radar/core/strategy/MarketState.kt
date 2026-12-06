package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.CandleSeries

enum class TrendTag(val tag: String, val label: String) {
    UP("trending_up", "Trending up"), RANGE("ranging", "Ranging"), DOWN("trending_down", "Trending down")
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
) {
    val tags: Set<String> = buildSet {
        add(trend.tag)
        add(volatility.tag)
        add(session.tag)
        htf?.let { add("htf_" + it.name.lowercase()) }
        btc?.let { add(if (it == BiasTag.NEUTRAL) "btc_flat" else "btc_" + it.name.lowercase()) }
    }
}

object MarketReader {

    /**
     * Reads the condition tag at the last bar of [entry] (pass CLOSED bars). [htf] is the strategy's
     * trend timeframe, [btc] BTCUSDT on 4h for crypto symbols. Null when there are too few bars.
     */
    fun read(entry: CandleSeries, htf: CandleSeries? = null, btc: CandleSeries? = null): MarketState? {
        if (entry.size < 60) return null
        val i = entry.size - 1
        val c = entry.closes
        val e20 = MovingAverage.ema(c, 20)[i]
        val e50 = MovingAverage.ema(c, 50)[i]
        val adx = Series.valueOrNull(Adx.compute(entry.highs, entry.lows, c).adx[i])
        val trend = when {
            adx == null || !Series.defined(e20) || !Series.defined(e50) -> TrendTag.RANGE
            adx >= 20.0 && e20 > e50 -> TrendTag.UP
            adx >= 20.0 && e20 < e50 -> TrendTag.DOWN
            else -> TrendTag.RANGE
        }
        val ratio = Series.valueOrNull(Condition.atrRatio(entry)[i])
        val vol = when {
            ratio == null -> VolTag.NORMAL
            ratio < 0.7 -> VolTag.QUIET
            ratio > 1.5 -> VolTag.WILD
            else -> VolTag.NORMAL
        }
        return MarketState(
            trend = trend,
            volatility = vol,
            session = Session.at(entry.candles[i].timeSec),
            htf = htf?.let { bias(it) },
            btc = btc?.let { bias(it) },
            adx = adx,
            atrRatio = ratio,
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
