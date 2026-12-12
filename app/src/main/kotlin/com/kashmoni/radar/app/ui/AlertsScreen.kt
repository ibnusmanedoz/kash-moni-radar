package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.market.Timeframe

/** Alerts tab: every saved alert with an on/off switch. Tap one to edit it. */
@Composable
fun AlertsScreen(onEdit: (AlertRule) -> Unit, onNew: () -> Unit, onOpenSettings: () -> Unit, onNews: () -> Unit = {}) {
    val context = LocalContext.current
    val rules by Radar.alerts.rules.collectAsState()
    val status by Radar.engine.status.collectAsState()
    val ready by Radar.engine.upcoming.collectAsState()
    val setupOk = rememberSetupOk()
    var confirmDelete by remember { mutableStateOf<AlertRule?>(null) }
    // v2.5.2 — bulk delete: the basket makes 52 alerts in one tap, so one tap must be able to clear them
    var menu by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var editWatch by remember { mutableStateOf<AlertRule?>(null) }
    val st by Radar.settings.settings.collectAsState()
    val fires by Radar.log.events.collectAsState()
    val score = remember(fires) {
        com.kashmoni.radar.core.alert.Scoreboard.lines(fires, System.currentTimeMillis() / 1000 - 30 * 86_400L).associateBy { it.name }
    }
    val serverMode = Radar.serverRunsAlerts()
    AlertSpeedQuestion()

    Column(Modifier.fillMaxSize()) {
    // Monitoring bar: one line of status + a nudge when the phone isn't set up for background alerts.
    Row(
        Modifier.fillMaxWidth().clickable { onOpenSettings() }.padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pill(
            when {
                serverMode -> "● Server"
                status.running -> "● Watching"
                else -> "○ Off"
            },
            if (serverMode || status.running) OkGreen else TextMid,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                !setupOk -> "Tap to finish phone setup so alerts can reach you"
                status.lastCheckAt > 0 -> "Last check ${formatClock(status.lastCheckAt)}"
                else -> "Switch an alert on to start"
            },
            fontSize = 12.sp,
            color = if (!setupOk) WarnAmber else TextMid,
            modifier = Modifier.weight(1f),
        )
        // v2.5.2 — bulk actions live behind this ⋮, so nothing destructive is one stray tap away.
        if (rules.isNotEmpty()) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More actions", tint = TextMid)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Delete all ${rules.size} alert${if (rules.size == 1) "" else "s"}",
                                color = DangerRed,
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = DangerRed) },
                        onClick = { menu = false; confirmDeleteAll = true },
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (rules.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No alerts yet", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Hint("Tap “New alert” to watch a price level or any indicator combination — MT5 settings by default.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                item { NewsStrip(onOpen = onNews) }
                item { GettingReady(defaultOpen = true) }
                if (score.isNotEmpty()) item { ScoreboardCard(score.values.toList()) }
                items(rules, key = { it.id }) { rule ->
                    // A strategy watch has no conditions to edit, so it opens its own small dialog
                    // instead of the condition builder (SPEC §17.2).
                    SectionCard(modifier = Modifier.clickable { if (rule.isWatch) editWatch = rule else onEdit(rule) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rule.name.ifBlank { rule.symbol }, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(
                                    "${rule.symbol} · ${Timeframe.of(rule.timeframeMin).label} · ${rule.trigger.label}" +
                                        if (!rule.repeat) " · once" else "",
                                    fontSize = 12.sp,
                                    color = TextMid,
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { on ->
                                    Radar.alerts.setEnabled(rule.id, on)
                                    Radar.engine.reset()
                                    if (on) RadarService.start(context)
                                },
                            )
                        }
                        Text(rule.summary(), fontSize = 13.sp, lineHeight = 18.sp)
                        st.alertTfs?.let { tfs ->
                            val floor = com.kashmoni.radar.core.alert.WakePlan.floorMin(tfs.ifEmpty { null })
                            if (rule.timeframeMin < floor) Text(
                                "🔋 Checked every ${com.kashmoni.radar.core.market.Timeframe.of(floor).label} (battery setting), so it can be late",
                                fontSize = 12.sp, color = WarnAmber,
                            )
                        }
                        score[rule.name]?.let { l ->
                            Text("Scoreboard (30 days): " + com.kashmoni.radar.core.alert.Scoreboard.short(l), fontSize = 12.sp, color = TextMid)
                        }
                        ready.firstOrNull { it.ruleId == rule.id }?.let { u ->
                            Text("⏳ One step away · waiting for ${u.waiting}", fontSize = 12.sp, color = WarnAmber)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (rule.fireCount > 0) "Fired ${rule.fireCount}× · last ${formatTime(rule.lastFiredAt)}" else "Not fired yet",
                                fontSize = 11.sp,
                                color = if (rule.fireCount > 0) SignalTeal else TextMid,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { confirmDelete = rule }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = TextMid)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onNew,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("New alert") },
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    }

    editWatch?.let { rule -> WatchDialog(rule) { editWatch = null } }

    confirmDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete alert?") },
            text = { Text("“${rule.name.ifBlank { rule.symbol }}” will be removed. Its journal entries stay.") },
            confirmButton = {
                TextButton(onClick = {
                    Radar.alerts.delete(rule.id)
                    Radar.engine.reset()
                    confirmDelete = null
                }) { Text("Delete", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }

    // v2.5.2 — "delete all": typed out plainly so nobody clears 52 alerts by accident.
    if (confirmDeleteAll) {
        val n = rules.size
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all $n alert${if (n == 1) "" else "s"}?") },
            text = {
                Text(
                    "Every alert is removed from this phone, and the server is told to stop running " +
                        "them too. Fired-alert history, journal entries and the scoreboard stay. " +
                        "Settings → Backup can save a copy first if you are unsure.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Radar.alerts.deleteAll()
                    Radar.engine.reset()
                    if (RadarService.isRunning) RadarService.stop(context)
                    confirmDeleteAll = false
                }) { Text("Delete all", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } },
        )
    }
}

/** True when an alert would be checked on the forming bar. */
val AlertRule.isIntrabar: Boolean get() = trigger == Trigger.INTRABAR


/**
 * v2.0 — the scoreboard: what each alert's own plan did over the last 30 days (whether or not you
 * took the trades), settled from the candles exactly like the backtests.
 */
@Composable
private fun ScoreboardCard(lines: List<com.kashmoni.radar.core.alert.Scoreboard.Line>) {
    val total = lines.sumOf { it.totalR }
    val settled = lines.sumOf { it.settled }
    SectionCard(title = "Scoreboard · last 30 days", accent = if (total >= 0) OkGreen else DangerRed) {
        if (settled == 0) {
            Text("Alerts with a stop and target are scored here once their trades play out.", fontSize = 12.sp, color = TextMid)
        } else {
            Text("All alerts: ${"%+.1f".format(total)}R over $settled settled trade${if (settled == 1) "" else "s"}", fontWeight = FontWeight.Medium)
        }
        for (l in lines.take(6)) {
            Text("${l.name}: ${com.kashmoni.radar.core.alert.Scoreboard.short(l)}", fontSize = 12.sp)
        }
        Text("Each alert's own plan, taken or not — stop before target when a candle touches both, costs included.", fontSize = 11.sp, color = TextMid)
    }
}
