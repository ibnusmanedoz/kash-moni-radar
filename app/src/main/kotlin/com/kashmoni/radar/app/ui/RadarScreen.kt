package com.kashmoni.radar.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.market.Timeframe
import kotlinx.coroutines.delay

fun isBatteryExempt(context: Context): Boolean =
    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

@SuppressLint("BatteryLife")
fun askBatteryExemption(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(direct)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

/** Home tab: is monitoring on, is the phone set up so alerts can fire, what fired recently. */
@Composable
fun RadarScreen(onAskNotifications: () -> Unit, onOpenAlerts: () -> Unit, onNewAlert: () -> Unit) {
    val context = LocalContext.current
    val status by Radar.engine.status.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    val fires by Radar.log.events.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            refresh++
        }
    }
    val enabled = rules.count { it.enabled }
    // re-read permission / battery state every few seconds (the user may change them in Settings)
    val canNotify = remember(refresh) { Notifications.canNotify(context) }
    val batteryOk = remember(refresh) { isBatteryExempt(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard(title = "Monitoring", accent = if (status.running) OkGreen else RadarGold) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (status.running) "Radar is watching" else "Radar is off",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "$enabled of ${rules.size} alert${if (rules.size == 1) "" else "s"} switched on",
                        fontSize = 13.sp,
                        color = TextMid,
                    )
                }
                Switch(
                    checked = status.running,
                    enabled = enabled > 0 || status.running,
                    onCheckedChange = { on -> if (on) RadarService.start(context) else RadarService.stop(context) },
                )
            }
            if (status.lastCheckAt > 0) Hint("Last check ${formatClock(status.lastCheckAt)}")
            if (enabled == 0) {
                Hint("Create an alert and switch it on — monitoring starts automatically.")
                Button(onClick = onNewAlert) { Text("New alert") }
            }
            val err = status.lastError
            if (err != null && status.lastErrorAt >= status.lastCheckAt - 120) {
                Text("Feed problem: $err", fontSize = 12.sp, color = WarnAmber)
            }
        }

        if (!canNotify || !batteryOk) {
            SectionCard(title = "Make alerts reliable", accent = WarnAmber) {
                if (!canNotify) {
                    Text("Notifications are off — fired alerts can't reach you.", fontSize = 14.sp)
                    Button(onClick = onAskNotifications) { Text("Allow notifications") }
                }
                if (!batteryOk) {
                    Text(
                        "Battery optimisation can pause Radar when the screen is off. Allow it to run unrestricted.",
                        fontSize = 14.sp,
                    )
                    OutlinedButton(onClick = { askBatteryExemption(context) }) { Text("Allow background running") }
                }
                Hint(
                    "On Tecno, Infinix and itel phones also open Phone Master → App management → Auto-start " +
                        "and allow Kash Moni Radar, and lock the app in the recent-apps screen.",
                )
            }
        } else {
            SectionCard(title = "Setup", accent = OkGreen) {
                Text("Notifications on · background running allowed", fontSize = 14.sp, color = OkGreen)
            }
        }

        SectionCard(title = "Recently fired", accent = SignalTeal) {
            if (fires.isEmpty()) {
                Hint("Nothing yet. Fired alerts appear here and in the Journal tab.")
            } else {
                fires.take(5).forEach { f ->
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${f.symbol} ${Timeframe.of(f.timeframeMin).label}",
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(formatTime(f.firedAt), fontSize = 12.sp, color = TextMid)
                        }
                        Text("${f.alertName} @ ${Condition.fmt(f.price)}", fontSize = 13.sp)
                    }
                }
            }
            OutlinedButton(onClick = onOpenAlerts) { Text("Manage alerts") }
        }

        SectionCard(title = "How it works", accent = MaterialTheme.colorScheme.secondary) {
            Hint(
                "Alerts only — Radar never trades and never asks for keys. Prices come from public " +
                    "Binance (crypto) and Deriv (forex, gold, silver, synthetics) feeds. Indicators use MT5's " +
                    "formulas and defaults. \"On candle close\" alerts are checked a few seconds after each bar closes.",
            )
            if (status.running) Text("● live", color = OkGreen, fontSize = 12.sp) else Text("● paused", color = DangerRed, fontSize = 12.sp)
        }
    }
}
