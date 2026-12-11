package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.plan.SettleReason

/**
 * v2.0 — the strategy scoreboard. Every alert that fired with a plan (entry, stop, target) is
 * settled from the candles that came after it, exactly like the backtester and the Journal do
 * (stop before target when a bar touches both, time-out after the plan's bars, costs included) —
 * whether or not you took the trade. That's the alert's own honest live record.
 */
object Scoreboard {

    data class Line(
        val name: String,
        val fired: Int,
        val wins: Int,
        val losses: Int,
        val open: Int,
        val totalR: Double,
    ) {
        val settled get() = wins + losses
        val winRate get() = if (settled == 0) 0.0 else wins.toDouble() / settled
        val avgR get() = if (settled == 0) 0.0 else totalR / settled
    }

    /** Settles [event] from [series] (candles of the alert's own timeframe). null = still running. */
    fun settle(event: FireEvent, series: CandleSeries): FireEvent? {
        val lv = event.levels ?: return null
        val res = Levels.settleAt(lv, series, event.barTime)
        if (res.reason == SettleReason.OPEN) return null
        val how = when (res.reason) {
            SettleReason.TARGET -> "target"
            SettleReason.STOP -> "stop"
            else -> "time"
        }
        return event.copy(autoHow = how, autoR = res.r, autoAt = res.exitAt ?: event.firedAt)
    }

    /** Fired alerts that can be scored and aren't settled yet. */
    fun pending(events: List<FireEvent>, nowSec: Long, maxAgeDays: Int = 45): List<FireEvent> =
        events.filter { it.levels != null && it.autoHow == null && nowSec - it.firedAt <= maxAgeDays * 86_400L }

    /** One line per alert (by name), newest activity first. Only alerts with a plan are counted. */
    fun lines(events: List<FireEvent>, sinceSec: Long = 0): List<Line> =
        events.filter { it.levels != null && it.firedAt >= sinceSec }
            .groupBy { it.alertName }
            .map { (name, list) ->
                val done = list.filter { it.autoHow != null }
                Line(
                    name = name,
                    fired = list.size,
                    wins = done.count { (it.autoR ?: 0.0) > 0 },
                    losses = done.count { (it.autoR ?: 0.0) <= 0 },
                    open = list.size - done.size,
                    totalR = done.sumOf { it.autoR ?: 0.0 },
                )
            }
            .sortedByDescending { it.fired }

    /** "6 ✓ 4 ✗ · 60% · +3.4R" */
    fun short(l: Line): String =
        if (l.settled == 0) "${l.fired} fired · none settled yet"
        else "${l.wins} ✓ ${l.losses} ✗ · ${"%.0f".format(l.winRate * 100)}% · ${"%+.1f".format(l.totalR)}R" +
            (if (l.open > 0) " · ${l.open} open" else "")
}
