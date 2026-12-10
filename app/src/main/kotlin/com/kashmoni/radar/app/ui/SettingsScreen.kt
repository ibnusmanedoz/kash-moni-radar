package com.kashmoni.radar.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.core.strategy.ScanEngine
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
fun SettingsScreen(onBack: () -> Unit, onAskNotifications: () -> Unit, onOpenTool: (RadarTool) -> Unit) {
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

            AlertSpeedCard()

            SectionCard(title = "Phone setup", accent = if (canNotify && batteryOk) OkGreen else WarnAmber) {
                SetupRow("Notifications", canNotify, "Allow") { onAskNotifications() }
                SetupRow("Run in background (no battery limits)", batteryOk, "Allow") { askBatteryExemption(context) }
                Hint(
                    "Tecno, Infinix and itel: also open Phone Master → App management → Auto-start, allow " +
                        "Kash Moni Radar, and lock it in the recent-apps screen.",
                )
            }

            AlarmSection()
            TelegramSection()
            MarketSection()

            // v1.13: Trade plan, News and Scan live where they're used (Markets, Decide, Journal,
            // Strategies, and the news strip). Only Backup stays here.
            SectionCard(title = "Backup") {
                ToolRow(
                    "Backup & restore",
                    "Move alerts and settings to a new phone, export the journal",
                ) { onOpenTool(RadarTool.BACKUP) }
            }

            ScanSection()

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
                    "Alerts only — Radar never trades and never asks for keys. Prices: Binance, Bybit and OKX (crypto), " +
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

@Composable
private fun AlarmSection() {
    val context = LocalContext.current
    val st by Radar.settings.settings.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4_000)
            tick++
        }
    }
    val fullScreenOk = remember(tick) { Notifications.canFullScreen(context) }
    SectionCard(title = "Alarms", accent = if (fullScreenOk) OkGreen else WarnAmber) {
        Hint("Alerts with “Ring like an alarm” on ring on the alarm volume, show full screen over the lock screen, and buzz two short for BUY, one long for SELL.")
        if (!fullScreenOk) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("• Full-screen alarms are blocked on this phone", fontSize = 14.sp, modifier = Modifier.weight(1f))
                Button(onClick = {
                    if (android.os.Build.VERSION.SDK_INT >= 34) {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")),
                            )
                        } catch (e: Exception) {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }
                    }
                }) { Text("Allow") }
            }
        }
        Text("Ring again if not stopped", fontSize = 12.sp, color = TextMid)
        ChoiceChips(listOf(0, 2, 5, 10), st.reRingMinutes, { if (it == 0) "Never" else "every $it min" }) { v ->
            Radar.settings.update { it.copy(reRingMinutes = v) }
        }
        Text("Each ring lasts", fontSize = 12.sp, color = TextMid)
        ChoiceChips(listOf(30, 60, 120), st.ringSeconds, { "$it s" }) { v ->
            Radar.settings.update { it.copy(ringSeconds = v) }
        }
        Text("Quiet hours (alarms become silent notifications)", fontSize = 12.sp, color = TextMid)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField("From hour (0–23)", st.quietFromHour, { v -> Radar.settings.update { it.copy(quietFromHour = v.coerceIn(0, 23)) } }, Modifier.weight(1f), min = 0)
            IntField("To hour (0–23)", st.quietToHour, { v -> Radar.settings.update { it.copy(quietToHour = v.coerceIn(0, 23)) } }, Modifier.weight(1f), min = 0)
        }
        Hint(if (st.quietFromHour == st.quietToHour) "Off (from = to)." else "Quiet from ${st.quietFromHour}:00 to ${st.quietToHour}:00.")
        OutlinedButton(onClick = {
            val rule = com.kashmoni.radar.core.alert.AlertRule(
                id = "test", name = "Test alarm", symbol = "XAUUSD", timeframeMin = 15, conditions = emptyList(),
                direction = com.kashmoni.radar.core.alert.AlertDirection.BUY,
            )
            val ev = com.kashmoni.radar.core.alert.FireEvent(
                id = "test-" + System.currentTimeMillis(), alertId = "test", alertName = "Test alarm", symbol = "XAUUSD",
                timeframeMin = 15, barTime = 0, firedAt = System.currentTimeMillis() / 1000, price = 0.0,
                details = listOf("This is what an alert looks and sounds like"),
                direction = com.kashmoni.radar.core.alert.AlertDirection.BUY,
            )
            Notifications.alertFired(context, rule, ev, alarm = true, ringSeconds = 10)
        }) { Text("Test alarm (10 s)") }
    }
}

@Composable
private fun MarketSection() {
    val st by Radar.settings.settings.collectAsState()
    SectionCard(title = "Market", accent = if (st.btcFlipAlert) OkGreen else Color.Unspecified) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Notify when Bitcoin's 4h trend flips")
                Text(
                    "EMA20 crossing EMA50 on the closed 4h bar: up = the BTC-down guard switched off, down = spot longs are risky.",
                    fontSize = 12.sp,
                    color = TextMid,
                )
            }
            Switch(checked = st.btcFlipAlert, onCheckedChange = { on -> Radar.settings.update { s -> s.copy(btcFlipAlert = on) } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Getting-ready notices")
                Text(
                    "A silent notification when an alert is one step from firing (e.g. trend and zone done, waiting for the entry).",
                    fontSize = 12.sp,
                    color = TextMid,
                )
            }
            Switch(checked = st.readyNotices, onCheckedChange = { on -> Radar.settings.update { s -> s.copy(readyNotices = on) } })
        }
        Text("News pause window (used by alerts that ask for it)", fontSize = 12.sp, color = TextMid)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntField("Minutes before", st.newsBeforeMin, { v -> Radar.settings.update { s -> s.copy(newsBeforeMin = v.coerceIn(0, 240)) } }, Modifier.weight(1f), min = 0)
            IntField("Minutes after", st.newsAfterMin, { v -> Radar.settings.update { s -> s.copy(newsAfterMin = v.coerceIn(0, 240)) } }, Modifier.weight(1f), min = 0)
        }
        Hint("The calendar holds this week's high-impact forex, gold and silver events, so crypto pairs have no events to pause for.")
    }
}

@Composable
private fun TelegramSection() {
    val scope = rememberCoroutineScope()
    val st by Radar.settings.settings.collectAsState()
    var token by remember { mutableStateOf(st.telegramToken) }
    var chat by remember { mutableStateOf(st.telegramChatId) }
    var result by remember { mutableStateOf<String?>(null) }
    SectionCard(title = "Telegram copy", accent = if (st.telegramOn) OkGreen else Color.Unspecified) {
        Hint(
            "Optional: get every alert on Telegram too. 1) In Telegram, message @BotFather → /newbot and copy the token. " +
                "2) Send any message to your new bot. 3) Open api.telegram.org/bot<token>/getUpdates in a browser and copy the chat \"id\".",
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it.trim(); Radar.settings.update { s -> s.copy(telegramToken = token) } },
            label = { Text("Bot token") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = chat,
            onValueChange = { chat = it.trim(); Radar.settings.update { s -> s.copy(telegramChatId = chat) } },
            label = { Text("Chat id") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = {
                result = "Sending…"
                scope.launch {
                    val ok = Radar.sendTelegram("✅ Kash Moni Radar is connected. Alerts will be copied here.")
                    result = if (ok) "Sent — check Telegram." else "Failed: ${Radar.lastTelegramError}"
                }
            },
            enabled = st.telegramOn,
        ) { Text("Send a test message") }
        result?.let { Text(it, fontSize = 12.sp, color = if (it.startsWith("Failed")) WarnAmber else TextMid) }
    }
}

/** One tappable line in the Tools section. */
@Composable
private fun ToolRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, fontSize = 12.sp, color = TextMid)
    }
}

/**
 * S5 — the two Scan inputs that belong in Settings rather than on the screen: how many markets one
 * sweep may run over, and the manual list itself. The cap is a real trade-off, not a hidden default
 * — a cold sweep is one request per market, so the app says so instead of deciding for you.
 */
@Composable
private fun ScanSection() {
    val st by Radar.settings.settings.collectAsState()
    SectionCard(title = "Scan") {
        IntField(
            label = "Most markets in one sweep",
            value = st.marketCap,
            onValue = { v -> Radar.settings.update { it.copy(marketCap = ScanEngine.cap(v)) } },
            min = ScanEngine.MARKET_CAP_MIN,
        )
        Hint(
            "Allowed range ${ScanEngine.MARKET_CAP_MIN}\u2013${ScanEngine.MARKET_CAP_MAX}; ${ScanEngine.MARKET_CAP} is the default. " +
                "Every market is one request, one after another, so a sweep of 60 takes roughly half as long again as 40.",
        )
        Text(
            "Watchlist: " + if (st.watchlist.isNullOrEmpty()) "empty" else st.watchlist!!.joinToString(", "),
            fontSize = 12.sp,
            color = TextMid,
        )
        Hint("Markets shows only your watchlist, and Scan sweeps only it. Star markets in Markets to change it.")
        Text("Backtest history", fontSize = 12.sp, color = TextMid)
        ChoiceChips(listOf(1000, 2000, 3000, 5000), st.backtestBars, { "$it bars" }) { v ->
            Radar.settings.update { it.copy(backtestBars = v) }
        }
        Hint(
            "How many candles Decide tests each strategy on (Scan starts here too). 5000 bars of 15m is about 7 weeks; of 4h about 2 years. " +
                "More history = fewer \"thin\" verdicts and a more honest answer, but each check takes longer and uses more data.",
        )
    }
}
