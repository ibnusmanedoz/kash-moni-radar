package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How the conditions combine. */
@Serializable
enum class Match(val label: String) { ALL("all conditions (AND)"), ANY("any condition (OR)") }

/** When the alert is checked. */
@Serializable
enum class Trigger(val label: String) {
    /** On the bar that just closed — matches MT5's "new bar" behaviour. Default. */
    ON_CLOSE("on candle close"),
    /** On the bar that is still forming — fires as soon as it happens, at most once per bar. */
    INTRABAR("intra-candle"),
}

/** What the alert means for a trade — decides the alarm's title and vibration. */
@Serializable
enum class AlertDirection(val label: String, val prefix: String) {
    BUY("Buy", "🟢 BUY"), SELL("Sell", "🔴 SELL"), NONE("Just alert", "🔔")
}

/** App-wide preferences (alarm behaviour, Telegram copy, quiet hours). */
@Serializable
data class AppSettings(
    /** Re-ring an alarm you haven't stopped after this many minutes (0 = never). */
    val reRingMinutes: Int = 5,
    /** How long one ring lasts before it stops by itself. */
    val ringSeconds: Int = 60,
    val telegramToken: String = "",
    val telegramChatId: String = "",
    /** Quiet hours (phone's local time): alarms become silent notifications. from == to = off. */
    val quietFromHour: Int = 0,
    val quietToHour: Int = 0,
) {
    val telegramOn: Boolean get() = telegramToken.isNotBlank() && telegramChatId.isNotBlank()

    fun isQuiet(localHour: Int): Boolean = when {
        quietFromHour == quietToHour -> false
        quietFromHour < quietToHour -> localHour in quietFromHour until quietToHour
        else -> localHour >= quietFromHour || localHour < quietToHour      // e.g. 23 → 6
    }
}

/**
 * A saved alert. Everything the background engine needs, serialisable to JSON.
 *
 * [lastFiredBar] is the open time of the bar that last fired, so an alert never fires twice on the
 * same bar. With [repeat] = false the alert switches itself off after the first fire.
 */
@Serializable
data class AlertRule(
    val id: String,
    val name: String,
    val symbol: String,
    val timeframeMin: Int,
    val conditions: List<Condition>,
    val match: Match = Match.ALL,
    val trigger: Trigger = Trigger.ON_CLOSE,
    val repeat: Boolean = true,
    val cooldownMin: Int = 0,
    val enabled: Boolean = true,
    val createdAt: Long = 0,
    val lastFiredBar: Long = 0,
    val lastFiredAt: Long = 0,
    val fireCount: Int = 0,
    val direction: AlertDirection = AlertDirection.NONE,
    /** Ring like an alarm (full screen, alarm sound until stopped). Off = a normal notification. */
    val ring: Boolean = true,
) {
    fun summary(): String {
        val joiner = if (match == Match.ALL) " AND " else " OR "
        return conditions.joinToString(joiner) { it.describe() }
    }
}

/** One time an alert fired — the journal entry. */
@Serializable
data class FireEvent(
    val id: String,
    val direction: AlertDirection = AlertDirection.NONE,
    val alertId: String,
    val alertName: String,
    val symbol: String,
    val timeframeMin: Int,
    val barTime: Long,
    val firedAt: Long,
    val price: Double,
    val details: List<String>,
)

object AlertEvaluator {

    class Outcome(
        val fired: Boolean,
        val barTime: Long,
        val price: Double,
        /** Description of every condition and whether it held, e.g. "✓ RSI(14) crosses below 30". */
        val checks: List<Pair<String, Boolean>>,
    ) {
        val firedDetails: List<String> get() = checks.filter { it.second }.map { it.first }
    }

    /**
     * Bars that are fully closed at [nowSec]. Feeds also deliver the bar that is still forming;
     * we drop it by time rather than by position so a feed that hasn't started the new bar yet
     * can't make us evaluate the wrong one.
     */
    fun closedBars(series: CandleSeries, nowSec: Long): CandleSeries {
        val tf = series.timeframeMinutes * 60L
        return CandleSeries(series.symbol, series.timeframeMinutes, series.candles.filter { it.timeSec + tf <= nowSec })
    }

    /** Evaluates the rule's conditions without any de-duplication — used by "Test now". */
    fun check(rule: AlertRule, series: CandleSeries, nowSec: Long): Outcome? {
        val s = if (rule.trigger == Trigger.ON_CLOSE) closedBars(series, nowSec) else series
        if (s.size < 2 || rule.conditions.isEmpty()) return null
        val i = s.size - 1
        val checks = rule.conditions.map { it.describe() to it.test(s, i) }
        val fired = if (rule.match == Match.ALL) checks.all { it.second } else checks.any { it.second }
        return Outcome(fired, s.candles[i].timeSec, s.candles[i].close, checks)
    }

    /**
     * What the background engine calls. Returns an outcome only when the alert should fire NOW:
     * enabled, conditions met, not already fired on this bar, outside its cooldown.
     */
    fun evaluate(rule: AlertRule, series: CandleSeries, nowSec: Long): Outcome? {
        if (!rule.enabled) return null
        if (!rule.repeat && rule.fireCount > 0) return null
        if (rule.cooldownMin > 0 && rule.lastFiredAt > 0 && nowSec - rule.lastFiredAt < rule.cooldownMin * 60L) return null
        val out = check(rule, series, nowSec) ?: return null
        if (!out.fired) return null
        if (out.barTime == rule.lastFiredBar) return null
        return out
    }

    /** The rule after it fired: remembers the bar, counts, and switches off one-shot alerts. */
    fun afterFire(rule: AlertRule, out: Outcome, nowSec: Long): AlertRule = rule.copy(
        lastFiredBar = out.barTime,
        lastFiredAt = nowSec,
        fireCount = rule.fireCount + 1,
        enabled = rule.enabled && rule.repeat,
    )
}

/** JSON settings shared by the stores, so saved alerts survive app updates. */
val RadarJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
    prettyPrint = false
}
