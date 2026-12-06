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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.data.feed.FeedCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}

/** True when the phone is set up so background alerts can actually reach the user. */
@Composable
fun rememberSetupOk(): Boolean {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            tick++
        }
    }
    return remember(tick) { Notifications.canNotify(context) && isBatteryExempt(context) }
}

/** Monitoring, phone setup, data-feed check and version — opened from the gear icon. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onAskNotifications: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by Radar.engine.status.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var checks by remember { mutableStateOf<List<FeedCheck>?>(null) }
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4_000)
            tick++
        }
    }
    val canNotify = remember(tick) { Notifications.canNotify(context) }
    val batteryOk = remember(tick) { isBatteryExempt(context) }
    val enabled = rules.count { it.enabled }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScreenTitle("Settings")

            SectionCard(title = "Monitoring", accent = if (status.running) OkGreen else TextMid) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (status.running) "Watching in the background" else "Off", fontWeight = FontWeight.Medium)
                        Text("$enabled alert${if (enabled == 1) "" else "s"} on · last check ${formatClock(status.lastCheckAt)}", fontSize = 12.sp, color = TextMid)
                    }
                    Switch(
                        checked = status.running,
                        enabled = enabled > 0 || status.running,
                        onCheckedChange = { on -> if (on) RadarService.start(context) else RadarService.stop(context) },
                    )
                }
                status.lastError?.let { Text("Last feed problem: $it", fontSize = 12.sp, color = WarnAmber) }
            }

            SectionCard(title = "Phone setup", accent = if (canNotify && batteryOk) OkGreen else WarnAmber) {
                SetupRow("Notifications", canNotify, "Allow") { onAskNotifications() }
                SetupRow("Run in background (no battery limits)", batteryOk, "Allow") { askBatteryExemption(context) }
                Hint(
                    "Tecno, Infinix and itel: also open Phone Master → App management → Auto-start, allow " +
                        "Kash Moni Radar, and lock it in the recent-apps screen.",
                )
            }

            SectionCard(title = "Data feeds") {
                Hint("Tests every price source from this phone. If a market shows no data, run this and see which source fails.")
                OutlinedButton(
                    onClick = {
                        checking = true
                        checks = null
                        scope.launch {
                            checks = try {
                                Radar.market.diagnose()
                            } catch (e: Exception) {
                                listOf(FeedCheck("Check", false, e.message ?: "failed"))
                            }
                            checking = false
                        }
                    },
                    enabled = !checking,
                ) { Text(if (checking) "Checking…" else "Check data feeds") }
                if (checking) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                checks?.forEach { c ->
                    Column(Modifier.padding(top = 4.dp)) {
                        Text((if (c.ok) "✓ " else "✗ ") + c.source, color = if (c.ok) OkGreen else DangerRed, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(c.detail, fontSize = 12.sp, color = TextMid)
                    }
                }
            }

            SectionCard(title = "About") {
                KV("Version", appVersion(context))
                Hint(
                    "Alerts only — Radar never trades and never asks for keys. Prices: Binance/Bybit (crypto), " +
                        "Deriv (forex, gold, silver, synthetics). Indicators use MT5's formulas and defaults. " +
                        "Theme follows your phone's light/dark setting.",
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SetupRow(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text((if (ok) "✓ " else "• ") + label, color = if (ok) OkGreen else androidx.compose.material3.MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), fontSize = 14.sp)
        if (!ok) Button(onClick = onClick) { Text(action) }
    }
}
