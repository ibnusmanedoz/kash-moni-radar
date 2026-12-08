package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.MonoNumber
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.news.NewsEvent
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The economic calendar the news pause runs on: this week's events, which of them touch the
 * markets your alerts watch, and whether a pause window is open right now.
 */
@Composable
fun NewsScreen(onBack: () -> Unit) {
    val rules by Radar.alerts.rules.collectAsState()
    val st by Radar.settings.settings.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    var trigger by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // Refresh once when the screen opens (and whenever the user taps refresh)…
    LaunchedEffect(trigger) {
        busy = true
        val ok = try {
            Radar.news.ensureFresh(System.currentTimeMillis() / 1000, maxAgeSec = 0)
        } catch (e: Exception) {
            false
        }
        busy = false
        message = when {
            ok -> null
            NewsCalendar.events.isEmpty() ->
                "Couldn't reach the calendar: " + (Radar.news.lastError ?: "no data — are you online?")
            else -> "Rates shown from the last download (${formatClock(NewsCalendar.loadedAt)})."
        }
    }

    // …and keep the countdowns honest.
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis() / 1000
        }
    }

    val watch = rules.filter { it.enabled && NewsCalendar.newsSensitive(it.symbol) }
    val currencies = watch.flatMap { NewsCalendar.currenciesOf(it.symbol) }.distinct().sorted()
    val next = NewsCalendar.upcoming(now, 24).firstOrNull()
    val paused = watch.filter { rule ->
        rule.newsPause && NewsCalendar.near(rule.symbol, now, st.newsBeforeMin, st.newsAfterMin) != null
    }
    val zone = ZoneId.systemDefault()
    val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault())
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    val shown = NewsCalendar.events
        .filter { it.timeSec >= now - 3600 && it.timeSec <= now + 7 * 86_400 }
        .sortedBy { it.timeSec }
    val days = shown.groupBy { Instant.ofEpochSecond(it.timeSec).atZone(zone).toLocalDate() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            ScreenTitle("News calendar", "High-impact events and the pause window")
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { trigger++ }) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh calendar")
                }
            }
        }

        SectionCard(title = "Right now", accent = if (paused.isEmpty()) OkGreen else WarnAmber) {
            if (paused.isNotEmpty()) {
                val names = paused.joinToString(", ") { it.name.ifBlank { it.symbol } }
                Text(
                    "News pause is active — $names stay quiet until ${formatClock(now + 60L * st.newsAfterMin)}.",
                    fontSize = 13.sp,
                    color = WarnAmber,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (next != null) {
                val inSec = next.timeSec - now
                Text(
                    "Next: ${next.currency} ${next.title} at ${timeFmt.format(Instant.ofEpochSecond(next.timeSec).atZone(zone))}",
                    fontSize = 13.sp,
                )
                Text("${untilText(inSec)} · high impact", fontSize = 12.sp, color = TextMid)
            } else {
                Text("No high-impact event in the next 24 hours.", fontSize = 13.sp)
            }
            Hint(
                "Calendar: ${NewsCalendar.events.size} events, last updated ${formatClock(NewsCalendar.loadedAt)}. " +
                    "Pause window: ${st.newsBeforeMin} min before, ${st.newsAfterMin} min after.",
            )
            message?.let { Text(it, fontSize = 12.sp, color = WarnAmber) }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Your alerts and this week") {
            if (currencies.isEmpty()) {
                Hint("None of your enabled alerts watch a market that reacts to news — Deriv synthetics ignore it completely.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    currencies.forEach { Pill(it, SignalTeal) }
                }
                Hint(
                    "These currencies move the symbols your alerts watch. " +
                        "${watch.count { it.newsPause }} of ${watch.size} alerts pause around them " +
                        "(the toggle is inside each alert).",
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (days.isEmpty()) {
            SectionCard(title = "This week") {
                Hint("Nothing in the next 7 days. Tap refresh — the feed is published once a week.")
            }
        } else {
            days.forEach { (day, list) ->
                SectionCard(title = day.format(dayFmt)) {
                    list.forEach { e -> NewsRow(e, watch, zone, timeFmt) }
                }
            Spacer(Modifier.height(12.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One calendar line: local time, currency, title and impact tag. */
@Composable
private fun NewsRow(
    e: NewsEvent,
    watch: List<AlertRule>,
    zone: ZoneId,
    timeFmt: DateTimeFormatter,
) {
    val impactColor = when {
        e.high -> DangerRed
        e.impact.equals("Medium", ignoreCase = true) -> WarnAmber
        else -> TextMid
    }
    val hit = if (!e.high) emptyList() else watch.filter {
        NewsCalendar.currenciesOf(it.symbol).contains(e.currency)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(timeFmt.format(Instant.ofEpochSecond(e.timeSec).atZone(zone)), style = MonoNumber, fontSize = 13.sp)
            Spacer(Modifier.width(10.dp))
            Pill(e.currency, SignalTeal)
            Spacer(Modifier.width(8.dp))
            Text(e.title, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Pill(e.impact, impactColor)
        }
        if (hit.isNotEmpty()) {
            Hint("  affects ${hit.joinToString(", ") { it.name.ifBlank { it.symbol } }}")
        }
    }
}

/** "in 2 h 15 m" / "in 40 m" / "now". */
private fun untilText(sec: Long): String {
    if (sec <= 0) return "now"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return when {
        h > 0 -> "in $h h $m m"
        m > 0 -> "in $m m"
        else -> "in under a minute"
    }
}
