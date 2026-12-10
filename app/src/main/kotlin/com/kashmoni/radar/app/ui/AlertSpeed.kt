package com.kashmoni.radar.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.service.Waker
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.WakePlan
import com.kashmoni.radar.core.market.Timeframe

/**
 * v1.21 — "Which timeframes do you set alerts on?" Radar wakes only for those candle closes, so a
 * 1h trader's phone sleeps almost all the time and a 1m scalper pays for speed with battery.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedPicker(selected: List<Int>, rules: List<AlertRule>, onChange: (List<Int>) -> Unit) {
    val context = LocalContext.current
    Text("Which timeframes do you set alerts on?", fontSize = 13.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (m in WakePlan.CHOICES) {
            val on = m in selected
            FilterChip(
                selected = on,
                onClick = { onChange(if (on) selected - m else (selected + m).sorted()) },
                label = { Text(Timeframe.of(m).label) },
            )
        }
    }
    val chosen = selected.ifEmpty { null }
    val enabled = rules.filter { it.enabled }
    val wph = if (enabled.isNotEmpty()) WakePlan.wakesPerHour(enabled, chosen) else WakePlan.wakesPerHourFor(selected)
    val word = WakePlan.batteryWord(wph)
    Text(
        "Radar wakes about $wph× an hour · battery use: $word",
        fontSize = 13.sp,
        color = if (word == "high") WarnAmber else OkGreen,
    )
    Text("Before v1.21 it kept the phone awake and checked 240× an hour.", fontSize = 11.sp, color = TextMid)
    if (WakePlan.fast(chosen)) {
        Text(
            "1m / 5m alerts cost more battery: Radar wakes every minute (or five) and uses an alarm-clock alarm " +
                "that Android never postpones, so you'll see a ⏰ icon in the status bar. Only pick them if you trade them.",
            fontSize = 12.sp,
            color = WarnAmber,
        )
    } else {
        Text("Price-level (intra-candle) alerts are checked every 5 minutes at this setting.", fontSize = 12.sp, color = TextMid)
    }
    if (chosen != null) {
        val floor = WakePlan.floorMin(chosen)
        val slow = enabled.filter { it.timeframeMin < floor }
        if (slow.isNotEmpty()) {
            Text(
                "${slow.size} alert${if (slow.size == 1) "" else "s"} on smaller charts (" +
                    slow.map { Timeframe.of(it.timeframeMin).label }.distinct().joinToString(", ") +
                    ") will only be checked every ${Timeframe.of(floor).label}, so they can be late or miss a quick setup.",
                fontSize = 12.sp,
                color = WarnAmber,
            )
        }
    }
    if (!Waker.canExact(context)) {
        Text("Exact alarms are off, so Android may wake Radar a few minutes late while the phone sleeps.", fontSize = 12.sp, color = WarnAmber)
        OutlinedButton(onClick = { askExactAlarms(context) }) { Text("Allow on-time alarms") }
    }
}

fun askExactAlarms(context: Context) {
    if (Build.VERSION.SDK_INT < 31) return
    val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(i) }
}

private fun guess(rules: List<AlertRule>): List<Int> {
    val tfs = rules.map { it.timeframeMin }.filter { it in WakePlan.CHOICES }.distinct().sorted()
    return tfs.ifEmpty { listOf(15, 60) }
}

/** Settings card. */
@Composable
fun AlertSpeedCard() {
    val st by Radar.settings.settings.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    val next by Waker.nextAt.collectAsState()
    SectionCard(title = "Battery & alert speed", accent = if (WakePlan.fast(st.alertTfs)) WarnAmber else OkGreen) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedPicker(st.alertTfs ?: guess(rules), rules) { v -> Radar.settings.update { it.copy(alertTfs = v) } }
            if (next > 0) Text("Next check ${formatClock(next)}", fontSize = 12.sp, color = TextMid)
        }
    }
}

/** Asked once, the first time there are alerts and no answer yet. */
@Composable
fun AlertSpeedQuestion() {
    val st by Radar.settings.settings.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    if (st.alertTfs != null || rules.isEmpty()) return
    var sel by remember { mutableStateOf(guess(rules)) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Save battery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Radar now sleeps between candle closes and only wakes for the timeframes you trade.", fontSize = 13.sp, color = TextMid)
                SpeedPicker(sel, rules) { sel = it }
                Text("You can change this any time in Settings → Battery & alert speed.", fontSize = 11.sp, color = TextMid)
            }
        },
        confirmButton = {
            TextButton(enabled = sel.isNotEmpty(), onClick = { Radar.settings.update { it.copy(alertTfs = sel) } }) { Text("Save") }
        },
    )
}
