package com.kashmoni.radar.core.server

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AppSettings
import com.kashmoni.radar.core.model.Candle
import kotlinx.serialization.Serializable

// v2.0 — the app ↔ Radar server contract (JSON), shared by both sides.

@Serializable data class RegisterReply(val userId: String, val token: String, val linkUrl: String)

@Serializable
data class MeReply(
    val userId: String,
    val linked: Boolean,
    val linkUrl: String,
    val active: Boolean,
    val alerts: Int,
    val lastCheckAt: Long,
    /**
     * v2.1 — there is no Pro any more: server alerts are free, so the server always answers
     * `pro = true, beta = true`. The three fields are kept only so app builds from before the change
     * (v2.0.x, which still had the Play paywall) keep reading this reply instead of erroring.
     * Radar 2.1 ignores them completely.
     */
    val pro: Boolean = true,
    val beta: Boolean = true,
    val proUntil: Long = 0,
)

@Serializable data class SyncBody(val rules: List<AlertRule>, val settings: AppSettings? = null)
@Serializable data class SyncReply(val ok: Boolean, val alerts: Int, val running: Boolean)
@Serializable data class ActiveBody(val active: Boolean)
@Serializable data class OkReply(val ok: Boolean, val message: String = "")

// ---------------------------------------------------------------- v2.3 · chart bars (GET /v1/candles)

/**
 * v2.3 — one bar on the wire, kept short so a 500-bar reply stays small on mobile data.
 */
@Serializable
data class CandleDto(
    /** Bar OPEN time, Unix seconds, UTC. */
    val t: Long,
    val o: Double,
    val h: Double,
    val l: Double,
    val c: Double,
    val v: Double = 0.0,
)

/**
 * v2.3 — the chart tab's data. The phone asks the server for bars instead of reaching an exchange
 * itself: the same cached download then feeds the chart, the scanner and the server alerts, so the
 * three can never disagree about what a bar closed at. Oldest first, the last bar still forming.
 */
@Serializable
data class CandleReply(
    val symbol: String,
    /** Canonical label, e.g. "H4". */
    val tf: String,
    val tfMin: Int,
    /** Server time when these bars were fetched or read from cache (Unix seconds). */
    val at: Long,
    /** True when the server answered from its cache rather than downloading again. */
    val cached: Boolean = false,
    val bars: List<CandleDto> = emptyList(),
)

/** v2.3 — the wire format for chart bars, shared by the server and the app. */
object CandleWire {

    /** Accepted forms: "H4", "h4", "4H", "240", "M15", "15m", "D1", "1d". Null = not a timeframe. */
    fun tfMinutes(tf: String): Int? {
        val m = TF.matchEntire(tf.trim().lowercase()) ?: return null
        val unit = m.groupValues[1].ifEmpty { m.groupValues[3] }
        val n = m.groupValues[2].toIntOrNull() ?: return null
        if (n <= 0) return null
        return when (unit) {
            "" -> if (n in 1..1440) n else null          // plain minutes
            "m" -> if (n in 1..59) n else null           // M15 / 15m
            "h" -> if (n in 1..24) n * 60 else null      // H4 / 4h
            "d" -> if (n in 1..7) n * 1440 else null     // D1 / 1d
            else -> null
        }
    }

    /** unit-prefix + digits + unit-suffix, nothing else — so junk is refused, never guessed at. */
    private val TF = Regex("^(m|h|d)?(\\d{1,4})(m|h|d)?$")

    /** "M15", "H1", "H4", "D1" — or "240m" for anything unusual. */
    fun label(minutes: Int): String = when {
        minutes % 1440 == 0 && minutes / 1440 in 1..7 -> "D${minutes / 1440}"
        minutes % 60 == 0 && minutes / 60 in 1..24 -> "H${minutes / 60}"
        minutes in 1..59 -> "M$minutes"
        else -> "${minutes}m"
    }

    fun toDto(c: Candle) = CandleDto(c.timeSec, c.open, c.high, c.low, c.close, c.volume)

    fun toCandle(d: CandleDto) = Candle(d.t, d.o, d.h, d.l, d.c, d.v)
}
