package com.kashmoni.radar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.news.NewsCalendar
import kotlinx.coroutines.delay

/**
 * v1.13 — the news calendar comes to you instead of hiding in Settings. A thin strip at the top of
 * Markets and Alerts, shown ONLY when a high-impact event for your markets (watchlist + enabled
 * alerts) is within the next 3 hours or its pause window is open. Tap it for the full calendar.
 * No event coming = nothing drawn at all.
 */
@Composable
fun NewsStrip(onOpen: () -> Unit) {
    val st by Radar.settings.settings.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    var loaded by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        // Uses the cached calendar when it's fresh (6 h); one download otherwise.
        try { Radar.news.ensureFresh(System.currentTimeMillis() / 1000) } catch (_: Exception) { }
        loaded++
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis() / 1000
        }
    }

    val symbols = (st.watchlist.orEmpty() + rules.filter { it.enabled }.map { it.symbol }).distinct()
    val currencies = remember(symbols, loaded) { symbols.flatMap { NewsCalendar.currenciesOf(it) }.toSet() }
    if (currencies.isEmpty()) return
    val event = remember(now, currencies, loaded) {
        NewsCalendar.upcoming(now, withinHours = 3, currencies = currencies).firstOrNull()
    } ?: return

    val minsTo = (event.timeSec - now) / 60
    val pauseOpen = now >= event.timeSec - st.newsBeforeMin * 60L && now <= event.timeSec + st.newsAfterMin * 60L
    val whenText = when {
        minsTo > 90 -> "in ${minsTo / 60} h ${minsTo % 60} min"
        minsTo > 0 -> "in $minsTo min"
        minsTo == 0L -> "now"
        else -> "${-minsTo} min ago"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(DangerRed.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            "🔴 ${event.currency} · ${event.title} $whenText",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            (if (pauseOpen) "News pause is on now for alerts that use it · " else "") + "Tap for the calendar",
            fontSize = 11.sp,
            color = TextMid,
        )
    }
}
