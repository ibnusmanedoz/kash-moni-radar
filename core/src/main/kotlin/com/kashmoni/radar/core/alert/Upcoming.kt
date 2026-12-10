package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.CandleSeries

/**
 * v1.19 — an alert that is one step from firing: every part of it holds except one.
 * For Trend + Zone + Entry that is "trend ✓, zone ✓, waiting for the entry".
 */
data class Upcoming(
    val ruleId: String,
    val ruleName: String,
    val symbol: String,
    val timeframeMin: Int,
    val direction: AlertDirection,
    /** The parts that already hold, in order. */
    val met: List<String>,
    /** The one part still missing. */
    val waiting: String,
    val price: Double,
    val barTime: Long,
    /** When it first became ready (kept while the same part is missing). */
    val since: Long,
)

object Readiness {

    /**
     * The rule's parts on its latest bar (closed bar for on-close alerts). Returns an [Upcoming]
     * only when there are at least two parts and exactly one is missing; null when it is further
     * away, already firing, or not a chart alert.
     */
    fun of(rule: AlertRule, series: CandleSeries, nowSec: Long, others: Map<Int, CandleSeries> = emptyMap()): Upcoming? {
        val p = parts(rule, series, nowSec, others) ?: return null
        if (p.size < 2) return null
        val missing = p.filter { !it.second }
        if (missing.size != 1) return null
        val s = if (rule.trigger == Trigger.ON_CLOSE) AlertEvaluator.closedBars(series, nowSec) else series
        val last = s.candles.lastOrNull() ?: return null
        return Upcoming(
            ruleId = rule.id,
            ruleName = rule.name.ifBlank { rule.symbol },
            symbol = rule.symbol,
            timeframeMin = rule.timeframeMin,
            direction = rule.direction,
            met = p.filter { it.second }.map { it.first },
            waiting = missing.single().first,
            price = last.close,
            barTime = last.timeSec,
            since = nowSec,
        )
    }

    /** Every part of the rule and whether it holds now; multi-part conditions are split into their steps. */
    fun parts(rule: AlertRule, series: CandleSeries, nowSec: Long, others: Map<Int, CandleSeries> = emptyMap()): List<Pair<String, Boolean>>? {
        if (rule.isWatch || !rule.enabled || rule.conditions.isEmpty()) return null
        if (!rule.repeat && rule.fireCount > 0) return null
        if (rule.step2.isNotEmpty()) return AlertEvaluator.check(rule, series, nowSec, others)?.checks
        // "any of" alerts fire on whichever part comes first: there is no single missing step
        if (rule.match != Match.ALL && rule.conditions.size > 1) return null
        val s = if (rule.trigger == Trigger.ON_CLOSE) AlertEvaluator.closedBars(series, nowSec) else series
        if (s.size < 3) return null
        val i = s.size - 1
        val out = ArrayList<Pair<String, Boolean>>()
        for (c in rule.conditions) out += c.stages(s, i) ?: listOf(c.describe() to c.test(s, i))
        for (tc in rule.confirm) {
            val o = others[tc.timeframeMin]?.let { AlertEvaluator.closedBars(it, nowSec) }
            out += tc.describe() to (o != null && o.size >= 2 && tc.condition.test(o, o.size - 1))
        }
        return out
    }
}
