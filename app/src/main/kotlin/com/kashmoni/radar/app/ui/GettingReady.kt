package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Upcoming
import com.kashmoni.radar.core.market.Timeframe

/**
 * v1.19 — "Getting ready": alerts that are one step from firing (e.g. trend ✓ zone ✓, waiting for
 * the entry), oldest first, so you know which market to open. Hidden when there are none.
 *
 * v2.5.1 — this card can be long (24+ rows on a busy day). It must be placed INSIDE the scrolling
 * list of the screen that shows it, never above one: as a fixed block it pushed the market list off
 * the screen and left the list with no height to scroll in (the Markets tab showed only the card).
 * [defaultOpen] is false on Markets (the markets come first) and true on Alerts.
 */
@Composable
fun GettingReady(defaultOpen: Boolean = false) {
    val list by Radar.engine.upcoming.collectAsState()
    if (list.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(defaultOpen) }
    Spacer(Modifier.height(4.dp))
    SectionCard(title = "Getting ready (${list.size}) — one step from an alert", accent = WarnAmber) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open) "Hide list" else "Show list (${list.size})",
                fontSize = 11.sp,
                color = TextMid,
                modifier = Modifier.clickable { open = !open },
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (open) "waiting on an entry" else preview(list),
                fontSize = 12.sp,
                color = TextMid,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable { open = !open },
            )
        }
        if (!open) return@SectionCard
        for (u in list) {
            Column {
                Text(
                    "${u.direction.prefix} ${u.symbol} · ${Timeframe.of(u.timeframeMin).label} · ${u.ruleName}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                for (m in u.met) Text("✓ $m", fontSize = 12.sp, color = OkGreen)
                Text("⏳ waiting for ${u.waiting}", fontSize = 12.sp, color = WarnAmber)
                Text("@ ${Condition.fmt(u.price)} · ready since ${formatClock(u.since)}", fontSize = 11.sp, color = TextMid)
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** "BTCUSDT.P, ETHUSDT.P, SOLUSDT.P +21 more" — one glance without opening the list. */
private fun preview(list: List<Upcoming>): String {
    val head = list.take(3).joinToString(", ") { it.symbol }
    val rest = list.size - 3
    return if (rest > 0) "$head +$rest more" else head
}
