package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Grade
import com.kashmoni.radar.core.market.Timeframe

/** Every alert that fired, newest first, with the conditions that were true at that moment. */
@Composable
fun JournalScreen() {
    val events by Radar.log.events.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    if (events.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Journal is empty", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Hint("Every fired alert is logged here with the price and the conditions that were true.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${events.size} fired alert${if (events.size == 1) "" else "s"}", color = TextMid, modifier = Modifier.weight(1f))
                TextButton(onClick = { confirmClear = true }) { Text("Clear") }
            }
        }
        items(events, key = { it.id }) { e ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${e.direction.prefix} ${e.symbol} ${Timeframe.of(e.timeframeMin).label}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatTime(e.firedAt), fontSize = 12.sp, color = TextMid)
                }
                Text("${e.alertName} @ ${Condition.fmt(e.price)}", fontSize = 14.sp)
                e.details.forEach { Text("✓ $it", fontSize = 12.sp, color = SignalTeal) }
                e.grade?.let { g ->
                    Text(
                        "Grade ${g.name}" + if (e.gradeNotes.isEmpty()) "" else " · " + e.gradeNotes.joinToString(" · "),
                        fontSize = 12.sp,
                        color = if (g == Grade.A) OkGreen else TextMid,
                    )
                }
                Hint("Bar opened ${formatTime(e.barTime)}")
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear the journal?") },
            text = { Text("All fired-alert history is deleted. Your alerts stay.") },
            confirmButton = {
                TextButton(onClick = { Radar.log.clear(); confirmClear = false }) { Text("Clear", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}
