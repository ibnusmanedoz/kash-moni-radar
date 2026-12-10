package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import com.kashmoni.radar.core.alert.AlertDirection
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Points
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.plan.SettleReason
import kotlinx.coroutines.launch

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
fun JournalScreen(onPlan: (PlanSeed) -> Unit = {}) {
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
                    onPlan = {
                        val l = e.levels
                        onPlan(
                            PlanSeed(
                                symbol = e.symbol,
                                tfMin = e.timeframeMin,
                                buy = e.direction != com.kashmoni.radar.core.alert.AlertDirection.SELL,
                                entry = l?.entry,
                                stop = l?.stop,
                                targetR = l?.targetR,
                            ),
                        )
                    },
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
            onSave = { a ->
                Radar.log.journal(
                    e.id,
                    taken = a.taken,
                    outcomeR = a.r,
                    note = a.note,
                    entryPrice = a.entryPrice,
                    exitPrice = a.exitPrice,
                    settledHow = a.settledHow,
                )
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
private fun PendingCard(event: FireEvent, onTook: () -> Unit, onSkip: () -> Unit, onPlan: () -> Unit) {
    var chart by remember { mutableStateOf(false) }
    SectionCard(accent = WarnAmber) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${event.direction.prefix} ${event.symbol} ${Timeframe.of(event.timeframeMin).label}",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Text("📈", fontSize = 16.sp, modifier = Modifier.clickable { chart = true }.padding(end = 10.dp))
            Text(formatTime(event.firedAt), fontSize = 12.sp, color = TextMid)
        }
        if (chart) EventChart(event) { chart = false }
        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.levels?.let { l ->
            Text(
                Levels.planLine(l, Instruments.resolve(event.symbol)),
                fontSize = 12.sp,
                color = SignalTeal,
            )
        }
        event.grade?.let { g -> Text("Grade ${g.name}", fontSize = 12.sp, color = if (g == Grade.A) OkGreen else TextMid) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onTook) { Text("I took it") }
            TextButton(onClick = onSkip) { Text("Skipped it") }
            TextButton(onClick = onPlan) { Text("Plan it") }
        }
        if (event.taken == true) Hint("Taken — the result is still missing. Add it so the record is honest.")
    }
}

/** One fired alert, with whatever you have recorded about it so far. */
@Composable
private fun JournalCard(event: FireEvent, onAnswer: () -> Unit) {
    var chart by remember { mutableStateOf(false) }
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
            Text("📈", fontSize = 16.sp, modifier = Modifier.clickable { chart = true }.padding(end = 10.dp))
            Text(formatTime(event.firedAt), fontSize = 12.sp, color = TextMid)
        }
        if (chart) EventChart(event) { chart = false }
        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        val inst = Instruments.resolve(event.symbol)
        val l = event.levels
        if (l != null) {
            Levels.lines(l, inst).forEach { Text(it, fontSize = 11.sp, color = TextMid) }
            val fill = event.entryPrice
            if (fill != null) {
                Text(
                    "Your fill " + Points.price(inst, fill, l.entry) +
                        (Levels.slippageText(l.atYourFill(fill), inst)?.let { " · $it" } ?: ""),
                    fontSize = 11.sp,
                    color = SignalTeal,
                )
            }
        }
        val exit = event.exitPrice
        if (l != null && exit != null) {
            val how = when (event.settledHow) {
                "stop" -> "Stopped out"
                "target" -> "Target hit"
                "time" -> "Closed at the time-out"
                "typed" -> "Your exit"
                else -> "Exit"
            }
            val r = Journal.rFor(event.entryPrice ?: event.price, exit, l.stop)
            Text(
                "$how " + Points.price(inst, exit, event.price) +
                    (if (event.settledHow == null || event.settledHow == "typed") "" else " (from the candles)") +
                    (if (r != null) " · %+.2fR from your prices".format(r) else ""),
                fontSize = 11.sp,
                color = TextMid,
            )
        }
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

/** Everything the "I took it" dialog hands back. Only [taken] is required. */
private data class TookAnswer(
    val taken: Boolean,
    val r: Double?,
    val note: String,
    val entryPrice: Double? = null,
    val exitPrice: Double? = null,
    val settledHow: String? = null,
)

private fun settleWord(reason: SettleReason): String = when (reason) {
    SettleReason.STOP -> "stop"
    SettleReason.TARGET -> "target"
    SettleReason.TIMEOUT -> "time"
    SettleReason.OPEN -> "open"
}

/**
 * The "I took it" dialog (M7).
 *
 * The one number that cannot be guessed is the price you actually filled at — between the alert and
 * your tap the market moves, and a plan measured from the wrong entry is a plan measured wrong. So
 * the dialog asks for it first, shows the levels redrawn from it (risk, R:R, and how much worse than
 * the signal bar your fill was), and then lets you close the trade either by typing where you got
 * out or by letting the candles after the alert settle it. Quick R buttons stay for the trades you
 * did not follow the plan on.
 */
@Composable
private fun TookDialog(event: FireEvent, onDismiss: () -> Unit, onSave: (TookAnswer) -> Unit) {
    val inst = remember(event.id) { Instruments.resolve(event.symbol) }
    val levels = event.levels
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(event.outcomeR) }
    var open by remember { mutableStateOf(event.taken == true && event.outcomeR == null) }
    var note by remember { mutableStateOf(event.note) }
    var text by remember { mutableStateOf(event.outcomeR?.let { "%+.2f".format(it) } ?: "") }
    var fillText by remember {
        mutableStateOf(Points.price(inst, event.entryPrice ?: levels?.signalEntry ?: event.price, event.price))
    }
    var exitText by remember { mutableStateOf(event.exitPrice?.let { Points.price(inst, it, event.price) } ?: "") }
    var reanchor by remember { mutableStateOf(event.levels?.source == com.kashmoni.radar.core.plan.LevelSource.REANCHORED) }
    var candles by remember { mutableStateOf<CandleSeries?>(null) }
    var loading by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var settledText by remember { mutableStateOf<String?>(null) }
    var settledHow by remember { mutableStateOf(event.settledHow) }

    val fill = fillText.replace(',', '.').toDoubleOrNull()
    val exit = exitText.replace(',', '.').toDoubleOrNull()
    val liveAtr = candles?.let { s -> Levels.atrAt(s, s.size - 1) }
    val fillIssue = if (levels != null && fill != null) Levels.fillProblem(levels, fill, reanchor) else null
    val mine = if (levels != null && fill != null && fillIssue == null) Levels.atYourFill(levels, fill, liveAtr, reanchor) else levels
    val fromPrices = if (mine != null && exit != null) Journal.rFor(mine.entry, exit, mine.stop) else null
    val result = if (fromPrices != null) fromPrices else if (open) null else picked

    fun load(settle: Boolean) {
        val instrument = inst ?: return
        scope.launch {
            loading = true
            problem = null
            try {
                // Closed bars only: the feed also delivers the forming bar, and settling on a bar
                // that has not finished yet would let a wick decide a trade the backtester would
                // still be in. Same rule the backtest and the scan now rules run under.
                val s = Radar.market.candles(instrument, event.timeframeMin, limit = 300).closedOnly()
                candles = s
                val plan = mine
                if (settle && plan != null) {
                    val res = Levels.settleAt(plan, s, event.barTime)
                    settledText = Levels.settleText(res, plan, inst)
                    settledHow = settleWord(res.reason)
                    if (res.reason != SettleReason.OPEN) {
                        exitText = Points.price(inst, res.exitPrice, plan.entry)
                        picked = res.r
                        open = false
                    }
                }
            } catch (e: Exception) {
                problem = e.message ?: e.javaClass.simpleName
            }
            loading = false
        }
    }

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
                if (levels != null) {
                    Text("The plan this alert carried", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(Levels.planLine(levels, inst), fontSize = 12.sp, color = SignalTeal)
                    Text(
                        "stop = ${"%.1f".format(levels.stopAtr)}×ATR(14) · target = ${"%.1f".format(levels.targetR)}R · " +
                            "time-out after ${levels.maxBars} bars" +
                            (if (levels.costPct > 0.0) " · includes ${"%.2f".format(levels.costPct)}% costs" else ""),
                        fontSize = 11.sp,
                        color = TextMid,
                    )
                    OutlinedTextField(
                        value = fillText,
                        onValueChange = { fillText = it },
                        label = { Text("Your fill price") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    fillIssue?.let { Text(it, fontSize = 12.sp, color = DangerRed) }
                    val shown = mine
                    if (shown != null && fill != null && fillIssue == null) {
                        Text(
                            "From your fill: risk ${Points.distance(inst, shown.risk, shown.entry)} " +
                                "(${"%.2f".format(shown.riskPctOfPrice)}% of price) · R:R ${"%.2f".format(shown.rr)}" +
                                (if (liveAtr != null) " · ATR(14) now ${Points.distance(inst, liveAtr, shown.entry)}" else ""),
                            fontSize = 12.sp,
                            color = SignalTeal,
                        )
                        Levels.slippageText(shown, inst)?.let { Text(it, fontSize = 11.sp, color = WarnAmber) }
                        if (liveAtr == null) {
                            Text(
                                "Re-anchoring needs the candles (tap \"Load the candles\" below).",
                                fontSize = 11.sp,
                                color = TextMid,
                            )
                        }
                        TextButton(onClick = { reanchor = !reanchor }) {
                            Text(
                                if (reanchor) "☑ Stop and target re-anchored to my fill (same risk distance)"
                                else "☐ Re-anchor stop and target to my fill",
                            )
                        }
                    }
                } else {
                    Text(
                        "This alert has no strategy behind it, so it carries no stop and target of its own.",
                        fontSize = 11.sp,
                        color = TextMid,
                    )
                }
                if (levels != null) {
                    Text("Close it from the candles", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Replays the bars after the alert bar through the same rules the backtest uses — " +
                            "stop before target, time-out after ${levels.maxBars} bars, costs taken off.",
                        fontSize = 11.sp,
                        color = TextMid,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { load(true) }, enabled = !loading && fillIssue == null) {
                            Text(if (loading) "Loading…" else "Settle it from the candles")
                        }
                        if (candles == null) {
                            TextButton(onClick = { load(false) }, enabled = !loading) { Text("Just load them") }
                        }
                    }
                    problem?.let { Text("Couldn't load candles: $it", fontSize = 11.sp, color = DangerRed) }
                    candles?.let { s ->
                        Text(
                            "Loaded ${s.size} bars" +
                                (Levels.atrAt(s, s.size - 1)?.let { " · ATR(14) now ${Points.distance(inst, it, event.price)}" } ?: ""),
                            fontSize = 11.sp,
                            color = TextMid,
                        )
                        Text(
                            "Settled from the alert bar on. If you entered later than that, type your own exit instead.",
                            fontSize = 11.sp,
                            color = TextMid,
                        )
                    }
                    settledText?.let { Text(it, fontSize = 12.sp, color = SignalTeal) }
                }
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
                if (levels != null) {
                    OutlinedTextField(
                        value = exitText,
                        onValueChange = { exitText = it; settledText = null },
                        label = { Text("Or type your exit price") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (fromPrices != null) {
                        Text(
                            "Your prices: ${Points.price(inst, fill ?: levels.entry, levels.entry)} → " +
                                "${Points.price(inst, exit!!, levels.entry)} = ${"%+.2fR".format(fromPrices)} " +
                                "on a ${Points.distance(inst, mine?.risk ?: levels.risk, levels.entry)} stop" +
                                (if (settledHow == "typed") "" else " (this is what gets saved)"),
                            fontSize = 11.sp,
                            color = SignalTeal,
                        )
                    }
                }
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
            TextButton(
                onClick = {
                    onSave(
                        TookAnswer(
                            taken = true,
                            r = result,
                            note = note,
                            entryPrice = fill,
                            exitPrice = exit,
                            settledHow = if (exit == null) null else (settledHow ?: "typed"),
                        ),
                    )
                },
                enabled = fillIssue == null,
            ) { Text("Save as taken") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSave(TookAnswer(taken = false, r = null, note = note)) }) { Text("Skipped it") }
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

/** v1.20 — the alert's chart around the candle it fired on, with the plan it carried. */
@Composable
private fun EventChart(event: FireEvent, onDismiss: () -> Unit) {
    val rule = Radar.alerts.rules.value.firstOrNull { it.id == event.alertId }
    ChartSheet(
        title = "${event.direction.prefix} ${event.symbol} · ${event.alertName}",
        symbol = event.symbol,
        tfMin = event.timeframeMin,
        conditions = rule?.conditions.orEmpty(),
        buy = event.levels?.buy ?: (event.direction != AlertDirection.SELL),
        levels = event.levels,
        markTime = event.barTime,
        onDismiss = onDismiss,
    )
}
