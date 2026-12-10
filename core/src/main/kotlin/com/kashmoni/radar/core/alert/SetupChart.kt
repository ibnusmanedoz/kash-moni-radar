package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries

/**
 * v1.20 — what a condition can show on the chart: where its trend held, where price sat in its
 * zone, and its Stochastic (all per bar of the entry chart).
 */
class ChartLayers(
    val trend: BooleanArray? = null,
    val trendLabel: String? = null,
    val zone: BooleanArray? = null,
    val zoneLabel: String? = null,
    val stoch: Stochastic.Result? = null,
    val stochLabel: String? = null,
    val oversold: Double = 20.0,
    val overbought: Double = 80.0,
)

/**
 * v1.20 — the last [bars] candles of an alert's or strategy's chart with what the app saw on each:
 * trend held (shading), in the zone (amber), entry fired (arrow), plus the Stochastic panel.
 * Only closed candles should be passed in, so the chart shows exactly what the alert judged.
 */
class SetupChart(
    val candles: List<Candle>,
    val trend: BooleanArray?,
    val trendLabel: String?,
    val zone: BooleanArray?,
    val zoneLabel: String?,
    val signals: BooleanArray,
    val stochK: DoubleArray?,
    val stochD: DoubleArray?,
    val stochLabel: String?,
    val oversold: Double,
    val overbought: Double,
) {
    val size get() = candles.size

    /** Index of the candle that holds [timeSec] (the alert's bar), or -1. */
    fun indexOf(timeSec: Long): Int {
        if (candles.isEmpty()) return -1
        val span = if (candles.size > 1) candles[1].timeSec - candles[0].timeSec else 60L
        return candles.indexOfLast { it.timeSec <= timeSec && timeSec < it.timeSec + span }
    }

    companion object {
        fun of(s: CandleSeries, conditions: List<Condition>, bars: Int = 80): SetupChart {
            val n = s.size
            val from = (n - bars).coerceAtLeast(0)
            fun BooleanArray.cut() = copyOfRange(from, n)
            fun DoubleArray.cut() = copyOfRange(from, n)
            val layers = conditions.mapNotNull { runCatching { it.layers(s) }.getOrNull() }
            val signals = BooleanArray(n) { conditions.isNotEmpty() }
            for (c in conditions) {
                val sig = runCatching { c.signal(s) }.getOrElse { BooleanArray(n) }
                for (i in 0 until n) signals[i] = signals[i] && sig[i]
            }
            val t = layers.firstOrNull { it.trend != null }
            val z = layers.firstOrNull { it.zone != null }
            val st = layers.firstOrNull { it.stoch != null }
            return SetupChart(
                candles = s.candles.subList(from, n),
                trend = t?.trend?.cut(), trendLabel = t?.trendLabel,
                zone = z?.zone?.cut(), zoneLabel = z?.zoneLabel,
                signals = signals.cut(),
                stochK = st?.stoch?.k?.cut(), stochD = st?.stoch?.d?.cut(), stochLabel = st?.stochLabel,
                oversold = st?.oversold ?: 20.0, overbought = st?.overbought ?: 80.0,
            )
        }
    }
}
