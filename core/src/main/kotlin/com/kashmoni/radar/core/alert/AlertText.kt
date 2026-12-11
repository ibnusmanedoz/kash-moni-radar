package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.news.NewsEvent
import com.kashmoni.radar.core.plan.Levels

/**
 * v2.0 — how a fired alert is worded, shared by the phone notification and the server's Telegram
 * message so both always say exactly the same thing.
 */
object AlertText {

    fun title(rule: AlertRule, event: FireEvent): String {
        val tf = Timeframe.of(event.timeframeMin).label
        val grade = event.grade?.let { " · Grade ${it.name}" } ?: ""
        return "${rule.direction.prefix} ${event.symbol} $tf · ${rule.name}$grade"
    }

    /** The stop / target line, or null when the alert carried no plan. */
    fun planLine(event: FireEvent): String? =
        event.levels?.let { Levels.planLine(it, Instruments.resolve(event.symbol)) }

    /**
     * "⚠️ High-impact USD news in 25 min: CPI" — when a high-impact event for this market is within
     * [withinMin] minutes of [nowSec] (ahead, or up to 10 minutes after). Null when none.
     */
    fun newsLine(symbol: String, nowSec: Long, withinMin: Int = 60, list: List<NewsEvent> = NewsCalendar.events): String? {
        val cur = NewsCalendar.currenciesOf(symbol)
        if (cur.isEmpty()) return null
        val e = list.filter { it.high && it.currency in cur && it.timeSec in (nowSec - 10 * 60)..(nowSec + withinMin * 60L) }
            .minByOrNull { it.timeSec } ?: return null
        val mins = (e.timeSec - nowSec) / 60
        val whenText = when {
            mins > 0 -> "in $mins min"
            mins == 0L -> "now"
            else -> "${-mins} min ago"
        }
        return "⚠️ High-impact ${e.currency} news $whenText: ${e.title}"
    }

    fun body(event: FireEvent, nowSec: Long = event.firedAt): String {
        val lines = ArrayList<String>()
        lines += "@ ${Condition.fmt(event.price)} — " + event.details.joinToString(" · ")
        planLine(event)?.let { lines += it }
        if (event.gradeNotes.isNotEmpty()) lines += event.gradeNotes.joinToString("  ")
        newsLine(event.symbol, nowSec)?.let { lines += it }
        return lines.joinToString("\n")
    }

    /** One message (title + body), as sent to Telegram. */
    fun message(rule: AlertRule, event: FireEvent): String = title(rule, event) + "\n" + body(event)
}
