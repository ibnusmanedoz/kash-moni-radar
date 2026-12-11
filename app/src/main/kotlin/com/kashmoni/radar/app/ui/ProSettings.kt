package com.kashmoni.radar.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.kashmoni.radar.app.billing.Billing
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import kotlinx.coroutines.launch

/** v2.0 — Pro status in Settings. */
@Composable
fun ProCard() {
    val pro by Radar.isPro.collectAsState()
    val price by Billing.price.collectAsState()
    val server by Radar.server.collectAsState()
    SectionCard(title = if (pro) "Radar Pro ✓" else "Radar Pro", accent = if (pro) OkGreen else WarnAmber) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (pro) {
                Text(if (server?.beta == true) "Beta access — thank you for testing." else "Active through Google Play. Manage or cancel in Play → Subscriptions.", fontSize = 13.sp)
            } else {
                Text("Free: ${Radar.FREE_ALERTS} alerts at a time, scans, ${Radar.FREE_BACKTESTS} backtests a day.", fontSize = 13.sp)
                for (f in PRO_FEATURES) Text("✓ $f", fontSize = 12.sp, color = TextMid)
                Button(onClick = { Radar.askPro("") }, modifier = Modifier.fillMaxWidth()) {
                    Text(price?.let { "Get Pro · $it a month" } ?: "Get Pro")
                }
            }
            val scope = rememberCoroutineScope()
            TextButton(onClick = {
                Billing.refresh()
                scope.launch { Radar.ensureRegistered(); Radar.refreshServer() }
            }) { Text("Restore purchase / check again") }
        }
    }
}

/** v2.0 — server alerts (Pro): connect Telegram, on/off, test. */
@Composable
fun ServerAlertsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by Radar.settings.settings.collectAsState()
    val me by Radar.server.collectAsState()
    val pro by Radar.isPro.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var showAddress by remember { mutableStateOf(false) }
    var address by remember(st.serverUrl) { mutableStateOf(st.serverUrl) }
    LaunchedEffect(Unit) { Radar.refreshServer() }

    val linked = me?.linked == true
    val running = st.serverOn && linked && pro
    SectionCard(title = "Server alerts (Pro)", accent = if (running) OkGreen else TextMid) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Your alerts run on the Kash Moni server and arrive in Telegram: on time even when your phone is off, " +
                    "and no battery used. Getting ready notices arrive there too, silently.",
                fontSize = 12.sp,
                color = TextMid,
            )
            Text(
                when {
                    !pro -> "Part of Radar Pro."
                    Radar.serverBase().isBlank() -> "The server address isn't set yet."
                    !linked -> "Step 1: connect Telegram."
                    !st.serverOn -> "Connected to Telegram. Switch on to run your alerts on the server."
                    else -> "▶ Running · ${me?.alerts ?: 0} alert(s) · last check ${formatClock(me?.lastCheckAt ?: 0)}"
                },
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            )
            if (!linked) {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            note = try {
                                val url = Radar.connectServer()
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                "Tap Start in Telegram, then come back here."
                            } catch (e: Exception) {
                                "Couldn't reach the server: ${e.message}"
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Connect Telegram") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Run my alerts on the server", Modifier.weight(1f))
                    Switch(checked = st.serverOn, onCheckedChange = { on ->
                        if (on && !Radar.requirePro("Server alerts")) return@Switch
                        scope.launch {
                            Radar.setServerOn(on)
                            RadarService.start(context)   // the phone rests (or resumes) accordingly
                        }
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Also check on this phone")
                        Text("Phone alarms as well as Telegram (uses battery).", fontSize = 12.sp, color = TextMid)
                    }
                    Switch(checked = st.phoneAlsoOn, onCheckedChange = { on ->
                        Radar.settings.update { it.copy(phoneAlsoOn = on) }
                        RadarService.start(context)
                    })
                }
                OutlinedButton(onClick = { scope.launch { note = Radar.testServer() } }) { Text("Send a test to Telegram") }
            }
            note?.let { Text(it, fontSize = 12.sp, color = WarnAmber) }
            if (st.serverUserId.isNotBlank()) {
                // the id the server owner lists in RADAR_PRO_USERS to give this install Pro for good
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text("Your ID: ${st.serverUserId}", fontSize = 12.sp, color = TextMid)
                }
            }
            Radar.serverError?.let { if (st.serverToken.isNotBlank()) Text("Last error: $it", fontSize = 11.sp, color = TextMid) }
            TextButton(onClick = { showAddress = !showAddress }) { Text(if (showAddress) "Hide server address" else "Server address") }
            if (showAddress) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("https://… (empty = default)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    Radar.settings.update { it.copy(serverUrl = address.trim(), serverToken = "", serverUserId = "") }
                    note = "Saved. Connect Telegram again for the new address."
                }) { Text("Save address") }
            }
        }
    }
}

/** v2.0 — notice and privacy. */
@Composable
fun AboutCard() {
    val context = LocalContext.current
    SectionCard(title = "About") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Kash Moni Radar ${appVersion(context)} · Kash Moni Tech Hub Ltd", fontSize = 13.sp)
            Text(
                "Radar's alerts, strategies and backtests are tools for your own analysis — not financial advice. " +
                    "Past results don't guarantee future ones, and trading carries real risk of loss.",
                fontSize = 12.sp,
                color = TextMid,
            )
            val base = Radar.serverBase()
            if (base.isNotBlank()) {
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(base.trimEnd('/') + "/privacy")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Privacy policy") }
            }
        }
    }
}
