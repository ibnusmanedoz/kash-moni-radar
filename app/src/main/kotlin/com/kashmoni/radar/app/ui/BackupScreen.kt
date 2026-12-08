package com.kashmoni.radar.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Points
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.data.store.Backup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Move your alerts to a new phone (or keep a copy before a risky change): export alerts + settings
 * to a JSON file, restore that file later, and export the journal as CSV for a spreadsheet.
 */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val rules by Radar.alerts.rules.collectAsState()
    val st by Radar.settings.settings.collectAsState()
    val events by Radar.log.events.collectAsState()

    var message by remember { mutableStateOf<String?>(null) }
    var good by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Backup?>(null) }
    val stamp = remember { SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) }

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val text = Backup(
                createdAt = System.currentTimeMillis() / 1000,
                alerts = Radar.alerts.rules.value,
                settings = Radar.settings.value,
            ).toJson()
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                good = true
                message = "Saved. Keep that file off the phone — it is your restore point."
            } catch (e: Exception) {
                good = false
                message = "Couldn't write the file: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    val saveJournal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val rows = Radar.log.events.value
            val csv = buildString {
                // M7 adds the plan the alert carried and the fill/exit you recorded, so the sheet
                // can be checked against a broker statement instead of taken on trust.
                append(
                    "fired_at,bar_time,symbol,timeframe,alert,direction,grade,price,details,taken,outcome_r,note,result_at," +
                        "level_source,plan_entry,plan_stop,plan_target,risk_points,risk_pct,rr,stop_atr,target_r,atr,my_entry,my_exit,settled_how,slippage_r\n",
                )
                rows.forEach { e ->
                    append(
                        listOf(
                            quote(formatTime(e.firedAt)),
                            quote(formatTime(e.barTime)),
                            quote(e.symbol),
                            quote(Timeframe.of(e.timeframeMin).label),
                            quote(e.alertName),
                            quote(e.direction.name),
                            quote(e.grade?.name ?: ""),
                            e.price.toString(),
                            quote(e.details.joinToString("; ")),
                            // M6: what you did about the alert, and what the trade did, in R.
                            quote(when (e.taken) { null -> "unanswered"; true -> "taken"; false -> "skipped" }),
                            quote(e.outcomeR?.let { "%+.2f".format(it) } ?: ""),
                            quote(e.note),
                            quote(if (e.closedAt > 0) formatTime(e.closedAt) else ""),
                            quote(e.levels?.source?.name?.lowercase() ?: ""),
                            e.levels?.signalEntry?.toString() ?: "",
                            e.levels?.stop?.toString() ?: "",
                            e.levels?.target?.toString() ?: "",
                            e.levels?.let { "%.2f".format(Points.value(Instruments.resolve(e.symbol), it.risk, it.entry)) } ?: "",
                            e.levels?.let { "%.3f".format(it.riskPctOfPrice) } ?: "",
                            e.levels?.let { "%.2f".format(it.rr) } ?: "",
                            e.levels?.let { it.stopAtr.toString() } ?: "",
                            e.levels?.let { it.targetR.toString() } ?: "",
                            e.levels?.let { "%.5f".format(it.atr) } ?: "",
                            e.entryPrice?.toString() ?: "",
                            e.exitPrice?.toString() ?: "",
                            quote(e.settledHow ?: ""),
                            e.entryPrice?.let { f -> e.levels?.let { l -> "%.3f".format(l.atYourFill(f).slippageR) } } ?: "",
                        ).joinToString(","),
                    )
                    append('\n')
                }
            }
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                good = true
                message = "Exported ${rows.size} journal rows as CSV."
            } catch (e: Exception) {
                good = false
                message = "Couldn't write the file: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            message = null
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    ?: throw IllegalStateException("the file is empty")
                pending = Backup.fromJson(text)
            } catch (e: Exception) {
                good = false
                message = "That isn't a Radar backup: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            ScreenTitle("Backup & restore", "Alerts and settings, not the journal")
        }

        SectionCard(title = "What's on this phone") {
            KV("Alerts", "${rules.size} (${rules.count { it.enabled }} on)")
            KV("Journal", "${events.size} rows")
            KV("Telegram", if (st.telegramOn) "on" else "off")
            KV("Balance / risk", "${fmtOrDash(st.balance, 2)} · ${fmtOrDash(st.riskPct, 2)}%")
            KV("News pause window", "−${st.newsBeforeMin} min / +${st.newsAfterMin} min")
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Export") {
            Hint(
                "Alerts and settings only, so a fresh install is set up in one tap. Nothing leaves the " +
                    "phone by itself — you choose where the file goes.",
            )
            Button(onClick = { saveBackup.launch("kash-moni-radar-$stamp.json") }) { Text("Save backup file…") }
            Hint("The journal is history, not settings, so it travels on its own:")
            OutlinedButton(onClick = { saveJournal.launch("kash-moni-radar-journal-$stamp.csv") }) { Text("Export journal (CSV)…") }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Restore") {
            OutlinedButton(onClick = { openBackup.launch(arrayOf("*/*")) }) { Text("Choose a backup file…") }
            Hint(
                "Install the app on the new phone first, then restore here. Alerts with the same id are " +
                    "updated, the rest are kept, and your settings are replaced.",
            )
        }

        Spacer(Modifier.height(12.dp))

        message?.let { Text(it, fontSize = 13.sp, color = if (good) OkGreen else DangerRed) }
        Spacer(Modifier.height(28.dp))
    }

    pending?.let { b ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restore this backup?") },
            text = {
                Column {
                    Hint("Saved ${formatTime(b.createdAt)} · ${b.alerts.size} alerts (${b.alerts.count { it.enabled }} on).")
                    Hint("Your settings will be replaced. The journal stays as it is.")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        Radar.alerts.importAll(b.alerts)
                        Radar.settings.update { b.settings }
                        pending = null
                        good = true
                        message = "Restored ${b.alerts.size} alerts and your settings."
                    },
                ) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}

private fun quote(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""
