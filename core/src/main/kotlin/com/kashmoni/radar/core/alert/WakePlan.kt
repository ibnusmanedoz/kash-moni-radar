package com.kashmoni.radar.core.alert

import kotlin.math.max

/**
 * v1.21 — when Radar has to wake up. Instead of checking every 15 s with the phone held awake,
 * it sleeps until the next candle close any switched-on alert needs, wakes a few seconds after
 * it, checks, and sleeps again.
 *
 * The trader says which timeframes they set alerts on ([chosen]); the smallest one is the
 * fastest Radar will ever check. An alert on a smaller timeframe is checked at that pace instead
 * (cheaper, but later). null = not set: match the alerts exactly.
 */
object WakePlan {

    /** Seconds after a candle closes before checking it, so the feed has the closed candle. */
    const val GRACE_SEC = 6L

    val CHOICES = listOf(1, 5, 15, 30, 60, 240, 1440)

    /** Fastest timeframe Radar will check, in minutes (1 = no limit). */
    fun floorMin(chosen: List<Int>?): Int = chosen?.minOrNull() ?: 1

    /** The pace an alert on [ruleTf] is really checked at. */
    fun effectiveTf(ruleTf: Int, chosen: List<Int>?): Int = max(ruleTf, floorMin(chosen))

    /** Live-price ("intra-candle") alerts: every minute for fast traders, every 5 minutes otherwise. */
    fun liveEverySec(chosen: List<Int>?): Long = if (floorMin(chosen) <= 5) 60L else 300L

    /** Fast mode (1m / 5m): an exact alarm Android won't postpone, at a battery cost. */
    fun fast(chosen: List<Int>?): Boolean = floorMin(chosen) <= 5

    /** The next moment to wake for [rules] after [nowSec]; null when no alert is switched on. */
    fun nextWake(nowSec: Long, rules: List<AlertRule>, chosen: List<Int>?): Long? {
        var best: Long? = null
        for (r in rules) {
            if (!r.enabled) continue
            val t = if (!r.isWatch && r.trigger == Trigger.INTRABAR) {
                nowSec + liveEverySec(chosen)
            } else {
                nextClose(nowSec, effectiveTf(r.timeframeMin, chosen))
            }
            if (best == null || t < best) best = t
        }
        return best
    }

    /** First "candle close + grace" strictly after [nowSec] on a [tfMin] chart (UTC-aligned, like the feeds). */
    fun nextClose(nowSec: Long, tfMin: Int): Long {
        val span = tfMin * 60L
        val base = Math.floorDiv(nowSec - GRACE_SEC, span) * span + span + GRACE_SEC
        return if (base > nowSec) base else base + span
    }

    /** How many times an hour Radar wakes for these alerts (counted over a real hour). */
    fun wakesPerHour(rules: List<AlertRule>, chosen: List<Int>?, fromSec: Long = 1_767_225_600L): Int {
        var t = fromSec
        var n = 0
        while (true) {
            val next = nextWake(t, rules, chosen) ?: return 0
            if (next > fromSec + 3600) return n
            n++
            t = next
        }
    }

    /** Wakes per hour if alerts used exactly the timeframes [chosen] (for the setup question). */
    fun wakesPerHourFor(chosen: List<Int>): Int {
        if (chosen.isEmpty()) return 0
        val fake = chosen.map { AlertRule(id = "tf$it", name = "", symbol = "X", timeframeMin = it, conditions = emptyList()) }
        return wakesPerHour(fake, chosen)
    }

    fun batteryWord(wakesPerHour: Int): String = when {
        wakesPerHour <= 1 -> "very low"
        wakesPerHour <= 4 -> "low"
        wakesPerHour <= 12 -> "medium"
        else -> "high"
    }
}
