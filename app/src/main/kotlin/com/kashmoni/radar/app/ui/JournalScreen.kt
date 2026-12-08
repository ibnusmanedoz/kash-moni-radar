package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Grade
import com.kashmoni.radar.core.alert.Journal
import com.kashmoni.radar.core.alert.JournalStats
import com.kashmoni.radar.core.market.Timeframe

/**
 * SPEC §18 — the journal, which since M6 is a record of what YOU did, not just what the app saw.
 *
 * Every fired alert asks one question: did you take it? Answering is optional and reversible, and
 * an unanswered alert stays visible in "Needs an answer" instead of quietly disappearing. The
 * header shows the numbers a track record is actually made of (closed trades, win rate, R per
 * trade) and says "too few trades" while the sample is thin — the same honesty rule the strategy
 * ranker uses before it recommends anything.
 */
@Composable
fun JournalScreen() {
    val events by Radar.log.events.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var answering by remember { mutableStateOf<FireEvent?>(null) }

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

    val stats = Journal.stats(events)
    val pending = Journal.pending(events)
    val byGrade = Journal.byGrade(events)
    val bySymbol = Journal.bySymbol(events)
    val streak = Journal.streak(events)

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

        item { JournalHeader(stats, streak) }

        if (pending.isNotEmpty()) {
            item {
                Text("Needs an answer (${pending.size})", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            item {
                Hint(
                    "Oldest first. An alert you never answer is not a skipped trade — it is a blank, and blanks are what " +
                        "make a record look better than it is.",
                )
            }
            items(pending, key = { "p" + it.id }) { e ->
                PendingCard(
                    event = e,
                    onTook = { answering = e },
                    onSkip = { Radar.log.journal(e.id, taken = false) },
                )
            }
        }

        item {
            Text("What your answers say", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        item { BreakdownCard(byGrade = byGrade, bySymbol = bySymbol) }

        item {
            Text("All alerts, newest first", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        items(events, key = { it.id }) { e ->
            JournalCard(event = e, onAnswer = { answering = e })
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    answering?.let { e ->
        TookDialog(
            event = e,
            onDismiss = { answering = null },
            onSave = { taken, r, note ->
                Radar.log.journal(e.id, taken = taken, outcomeR = r, note = note)
                answering = null
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear the journal?") },
            text = { Text("All fired-alert history — including what you recorded about each trade — is deleted. Your alerts stay.") },
            confirmButton = {
                TextButton(onClick = { Radar.log.clear(); confirmClear = false }) { Text("Clear", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/** The numbers a track record is made of, with the sample size attached to every one of them. */
@Composable
private fun JournalHeader(stats: JournalStats, streak: Int) {
    SectionCard(title = "Your record", accent = if (stats.thin) WarnAmber else RadarGold) {
        Text(stats.summary(), fontSize = 13.sp, lineHeight = 18.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            JStat("Taken", "${stats.taken}", OkGreen)
            JStat("Skipped", "${stats.skipped}", TextMid)
            JStat("Unanswered", "${stats.undecided}", if (stats.undecided > 0) WarnAmber else TextMid)
            JStat("Closed", "${stats.closed}", TextMid)
            JStat("Win %", stats.winRate?.let { "%.0f".format(it * 100) } ?: "—", TextMid)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            JStat("R per trade", stats.expectancyR?.let { "%+.2f".format(it) } ?: "—", if ((stats.expectancyR ?: 0.0) >= 0) OkGreen else WarnAmber)
            JStat("Total R", if (stats.closed > 0) "%+.1f".format(stats.totalR) else "—", if (stats.totalR >= 0) OkGreen else WarnAmber)
            JStat("Best", if (stats.closed > 0) "%+.1fR".format(stats.bestR) else "—", TextMid)
            JStat("Worst", if (stats.closed > 0) "%+.1fR".format(stats.worstR) else "—", TextMid)
            JStat("Streak", when {
                streak > 0 -> "+$streak"
                streak < 0 -> "$streak"
                else -> "—"
            }, if (streak > 0) OkGreen else if (streak < 0) WarnAmber else TextMid)
        }
        if (stats.open > 0) Hint("${stats.open} trade${if (stats.open == 1) "" else "s"} you took still have no result recorded — add one when they close.")
        if (stats.thin && stats.closed > 0) {
            Hint(
                "Fewer than ${JournalStats.MIN_CLOSED} closed trades. These numbers are real but they are not evidence yet — " +
                    "the same bar the app applies before it calls a strategy validated.",
            )
        }
    }
}

/** Grade and symbol breakdown: which alerts deserve your attention, and which market they suit. */
@Composable
private fun BreakdownCard(byGrade: List<com.kashmoni.radar.core.alert.GradeStats>, bySymbol: List<com.kashmoni.radar.core.alert.SymbolStats>) {
    SectionCard(title = "By grade and market") {
        byGrade.forEach { g ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Grade ${g.label}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (g.grade == Grade.A) OkGreen else TextMid,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "fired ${g.stats.fired} · taken ${g.stats.taken} · " +
                        (g.stats.winRate?.let { "%.0f%% win".format(it * 100) } ?: "no results") + " · " +
                        (g.stats.expectancyR?.let { "%+.2fR".format(it) } ?: "—"),
                    fontSize = 11.sp,
                    color = TextMid,
                )
            }
        }
        if (byGrade.isEmpty()) Hint("Nothing fired yet.")
        Hint("Grade is what the app thought of the setup at the moment it fired — the column on the right is what happened when you took it.")
        bySymbol.take(6).forEach { s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(s.symbol, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    "fired ${s.stats.fired} · taken ${s.stats.taken} · " +
                        (s.stats.totalR.let { if (s.stats.closed > 0) "%+.1fR total".format(it) else "—" }),
                    fontSize = 11.sp,
                    color = TextMid,
                )
            }
        }
    }
}

/** An alert waiting for an answer: one tap either way, and the trade result if you took it. */
@Composable
private fun PendingCard(event: FireEvent, onTook: () -> Unit, onSkip: () -> Unit) {
    SectionCard(accent = WarnAmber) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${event.direction.prefix} ${event.symbol} ${Timeframe.of(event.timeframeMin).label}",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Text(formatTime(event.firedAt), fontSize = 12.sp, color = TextMid)
        }
        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.grade?.let { g -> Text("Grade ${g.name}", fontSize = 12.sp, color = if (g == Grade.A) OkGreen else TextMid) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onTook) { Text("I took it") }
            TextButton(onClick = onSkip) { Text("Skipped it") }
        }
        if (event.taken == true) Hint("Taken — the result is still missing. Add it so the record is honest.")
    }
}

/** One fired alert, with whatever you have recorded about it so far. */
@Composable
private fun JournalCard(event: FireEvent, onAnswer: () -> Unit) {
    val accent = when (event.taken) {
        true -> if ((event.outcomeR ?: 0.0) >= 0) OkGreen else WarnAmber
        false -> TextMid
        null -> WarnAmber
    }
    SectionCard(accent = accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${event.direction.prefix} ${event.symbol} ${Timeframe.of(event.timeframeMin).label}",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Text(formatTime(event.firedAt), fontSize = 12.sp, color = TextMid)
        }
        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.details.forEach { Text("✓ $it", fontSize = 12.sp, color = SignalTeal) }
        event.grade?.let { g ->
            Text(
                "Grade ${g.name}" + if (event.gradeNotes.isEmpty()) "" else " · " + event.gradeNotes.joinToString(" · "),
                fontSize = 12.sp,
                color = if (g == Grade.A) OkGreen else TextMid,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (event.taken) {
                true -> {
                    Pill("TOOK IT", OkGreen)
                    Pill(
                        event.outcomeR?.let { "%+.2fR".format(it) } ?: "result missing",
                        if ((event.outcomeR ?: 0.0) >= 0) OkGreen else WarnAmber,
                    )
                    TextButton(onClick = onAnswer) { Text("Change result") }
                }
                false -> {
                    Pill("SKIPPED", TextMid)
                    TextButton(onClick = onAnswer) { Text("Change") }
                }
                null -> {
                    OutlinedButton(onClick = onAnswer) { Text("I took it") }
                    TextButton(onClick = { Radar.log.journal(event.id, taken = false) }) { Text("Skipped it") }
                }
            }
        }
        if (event.note.isNotBlank()) Text("Note: ${event.note}", fontSize = 12.sp, color = TextMid)
        Hint("Bar opened ${formatTime(event.barTime)}" + if (event.closedAt > 0) " · result recorded ${formatTime(event.closedAt)}" else "")
    }
}

/**
 * The "I took it" dialog: what the trade did, in R. Quick buttons for the usual outcomes, a field
 * for anything else, and a "still open" choice that keeps the trade counted but unjudged.
 */
@Composable
private fun TookDialog(event: FireEvent, onDismiss: () -> Unit, onSave: (Boolean?, Double?, String) -> Unit) {
    var picked by remember { mutableStateOf(event.outcomeR) }
    var open by remember { mutableStateOf(event.taken == true && event.outcomeR == null) }
    var note by remember { mutableStateOf(event.note) }
    var text by remember { mutableStateOf(event.outcomeR?.let { "%+.2f".format(it) } ?: "") }

    val choices: List<Double?> = listOf(-1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 3.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${event.direction.prefix} ${event.symbol} — what did you do?") },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${event.alertName} fired ${formatTime(event.firedAt)} at ${Condition.fmt(event.price)}",
                    fontSize = 12.sp,
                    color = TextMid,
                )
                Text("Result in R — 1R is what you risked on the trade", fontSize = 12.sp, color = TextMid)
                ChoiceChips(
                    options = choices,
                    selected = if (open) null else picked,
                    label = { r ->
                        val v: Double? = r
                        if (v == null) "still open"
                        else if (v == -1.0) "−1R (stopped)"
                        else if (v == 0.0) "BE"
                        else (if (v > 0) "+" else "") + "%.1f".format(v).removeSuffix(".0") + "R"
                    },
                ) { r ->
                    open = r == null
                    picked = r
                    text = r?.let { "%+.2f".format(it) } ?: ""
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { t ->
                        text = t
                        t.replace(',', '.').toDoubleOrNull()?.let { picked = it; open = false }
                    },
                    label = { Text("Or type it (e.g. +2.35)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (why you took it, what you saw)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Hint("R is the honest unit here: it compares a gold trade and a crypto trade without pretending the account size matters.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(true, if (open) null else picked, note) }) { Text("Save as taken") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSave(false, null, note) }) { Text("Skipped it") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun JStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
        Text(label, fontSize = 10.sp, color = TextMid)
    }
}
