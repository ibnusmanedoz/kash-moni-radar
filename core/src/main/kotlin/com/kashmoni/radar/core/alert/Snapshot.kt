package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Bollinger
import com.kashmoni.radar.core.indicators.Macd
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.model.CandleSeries

/** Trend read used on the Markets screen (SPEC §6, trend part): ADX(14) + EMA 20/50 order. */
@kotlinx.serialization.Serializable
enum class Trend(val label: String) { UP("trending up"), DOWN("trending down"), RANGE("ranging"), WARMING("warming up") }

/**
 * Every MT5-default indicator value at one bar — what the app shows for a symbol and what
 * "Test now" prints next to an alert. Null = not enough bars yet.
 */
@kotlinx.serialization.Serializable
data class Snapshot(
    val price: Double,
    val changePct: Double?,
    val rsi: Double?,
    val stochK: Double?,
    val stochD: Double?,
    val macd: Double?,
    val macdSignal: Double?,
    val macdHist: Double?,
    val adx: Double?,
    val plusDi: Double?,
    val minusDi: Double?,
    val ema20: Double?,
    val ema50: Double?,
    val bbUpper: Double?,
    val bbLower: Double?,
    val atr: Double?,
    val trend: Trend,
) {
    companion object {
        fun of(s: CandleSeries, index: Int = s.size - 1): Snapshot? {
            if (s.isEmpty || index !in 0 until s.size) return null
            val c = s.closes
            fun at(a: DoubleArray) = Series.valueOrNull(a[index])
            val stoch = Stochastic.compute(s.highs, s.lows, c)
            val macd = Macd.compute(c)
            val adx = Adx.compute(s.highs, s.lows, c)
            val bb = Bollinger.compute(c)
            val e20 = at(MovingAverage.ema(c, 20))
            val e50 = at(MovingAverage.ema(c, 50))
            val adxV = at(adx.adx)
            val trend = when {
                e20 == null || e50 == null || adxV == null -> Trend.WARMING
                adxV >= 20.0 && e20 > e50 -> Trend.UP
                adxV >= 20.0 && e20 < e50 -> Trend.DOWN
                else -> Trend.RANGE
            }
            val first = s.candles.first().open
            return Snapshot(
                price = c[index],
                changePct = if (first != 0.0) (c[index] - first) / first * 100.0 else null,
                rsi = at(Rsi.compute(c)),
                stochK = at(stoch.k),
                stochD = at(stoch.d),
                macd = at(macd.main),
                macdSignal = at(macd.signal),
                macdHist = at(macd.hist),
                adx = adxV,
                plusDi = at(adx.plusDi),
                minusDi = at(adx.minusDi),
                ema20 = e20,
                ema50 = e50,
                bbUpper = at(bb.upper),
                bbLower = at(bb.lower),
                atr = at(Atr.compute(s.highs, s.lows, c)),
                trend = trend,
            )
        }
    }
}
