package com.kashmoni.radar.app.ui

import androidx.compose.runtime.remember
import com.kashmoni.radar.core.alert.AlertDirection
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.market.Timeframe

/**
 * v1.19 — "Getting ready": alerts that are one step from firing (e.g. trend ✓ zone ✓, waiting for
 * the entry), oldest first, so you know which market to open. Hidden when there are none.
 */
@Composable
fun GettingReady() {
    val list by Radar.engine.upcoming.collectAsState()
    if (list.isEmpty()) return
    val pro by Radar.isPro.collectAsState()
    if (!pro) {
        // v2.0 free plan: say that setups are forming, show what with Pro
        SectionCard(title = "🔒 ${list.size} market${if (list.size == 1) "" else "s"} getting ready", accent = WarnAmber) {
            Text(
                "One step from an alert: ${list.joinToString(" · ") { it.symbol }}. See which steps are done and what it's waiting for with Radar Pro.",
                fontSize = 13.sp,
                modifier = Modifier.clickable { Radar.requirePro("\"Getting ready\"") },
            )
        }
        return
    }
    var open by rememberSaveable { mutableStateOf(true) }
    var chartOf by remember { mutableStateOf<String?>(null) }
    chartOf?.let { id ->
        val u = list.firstOrNull { it.ruleId == id }
        val rule = Radar.alerts.rules.value.firstOrNull { it.id == id }
        if (u != null && rule != null) ChartSheet(
            title = "⏳ ${u.symbol} · ${u.ruleName}",
            symbol = u.symbol, tfMin = u.timeframeMin, conditions = rule.conditions,
            buy = u.direction != AlertDirection.SELL,
            onDismiss = { chartOf = null },
        )
    }
    Spacer(Modifier.height(4.dp))
    SectionCard(title = "Getting ready (${list.size}) — one step from an alert", accent = WarnAmber) {
        Text(if (open) "Hide list" else "Show list", fontSize = 11.sp, color = TextMid, modifier = Modifier.clickable { open = !open })
        if (!open) {
            Text(list.joinToString(" · ") { it.symbol }, fontSize = 13.sp, modifier = Modifier.clickable { open = true })
            return@SectionCard
        }
        for (u in list) {
            Column(Modifier.clickable { chartOf = u.ruleId }) {
                Text(
                    "${u.direction.prefix} ${u.symbol} · ${Timeframe.of(u.timeframeMin).label} · ${u.ruleName}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                for (m in u.met) Text("✓ $m", fontSize = 12.sp, color = OkGreen)
                Text("⏳ waiting for ${u.waiting}", fontSize = 12.sp, color = WarnAmber)
                Text("@ ${Condition.fmt(u.price)} · ready since ${formatClock(u.since)} · tap for chart 📈", fontSize = 11.sp, color = TextMid)
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}
