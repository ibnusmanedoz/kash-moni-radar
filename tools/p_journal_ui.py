"""M7 app side: the journal asks for your real fill, redraws the levels from it, and can settle
the trade from the candles instead of asking you to type a result."""
import sys
sys.path.insert(0, "tools")
from patch import patch

P = "app/src/main/kotlin/com/kashmoni/radar/app/ui/JournalScreen.kt"

# ---------- imports ----------
patch(P, """import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue""",
"""import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue""")

patch(P, """import com.kashmoni.radar.core.alert.JournalStats
import com.kashmoni.radar.core.market.Timeframe""",
"""import com.kashmoni.radar.core.alert.JournalStats
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Points
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.plan.SettleReason
import kotlinx.coroutines.launch""")

# ---------- screen: the dialog now saves a whole answer ----------
patch(P, """    answering?.let { e ->
        TookDialog(
            event = e,
            onDismiss = { answering = null },
            onSave = { taken, r, note ->
                Radar.log.journal(e.id, taken = taken, outcomeR = r, note = note)
                answering = null
            },
        )
    }""",
"""    answering?.let { e ->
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
    }""")

# ---------- the pending card shows the plan, because that is when it matters ----------
patch(P, """        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.grade?.let { g -> Text("Grade ${g.name}", fontSize = 12.sp, color = if (g == Grade.A) OkGreen else TextMid) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onTook) { Text("I took it") }""",
"""        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.levels?.let { l ->
            Text(
                Levels.planLine(l, Instruments.resolve(event.symbol)),
                fontSize = 12.sp,
                color = SignalTeal,
            )
        }
        event.grade?.let { g -> Text("Grade ${g.name}", fontSize = 12.sp, color = if (g == Grade.A) OkGreen else TextMid) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onTook) { Text("I took it") }""")

# ---------- the journal card: the plan, your fill, and how it ended ----------
patch(P, """        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        event.details.forEach { Text("✓ $it", fontSize = 12.sp, color = SignalTeal) }""",
"""        Text("${event.alertName} @ ${Condition.fmt(event.price)}", fontSize = 14.sp)
        val inst = Instruments.resolve(event.symbol)
        event.levels?.let { l ->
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
        if (exit != null) {
            val how = when (event.settledHow) {
                "stop" -> "Stopped out"
                "target" -> "Target hit"
                "time" -> "Closed at the time-out"
                "typed" -> "Your exit"
                else -> "Exit"
            }
            Text(
                "$how " + Points.price(inst, exit, event.price) +
                    " (from the candles)" +
                    (Journal.rFor(event.entryPrice ?: event.price, exit, event.levels?.stop ?: exit)?.let {
                        " · %+.2fR from your prices".format(it)
                    } ?: ""),
                fontSize = 11.sp,
                color = TextMid,
            )
        }
        event.details.forEach { Text("✓ $it", fontSize = 12.sp, color = SignalTeal) }""")

# ---------- the dialog itself ----------
old_dialog_start = """/**\n * The \"I took it\" dialog: what the trade did, in R. Quick buttons for the usual outcomes, a field\n * for anything else, and a \"still open\" choice that keeps the trade counted but unjudged.\n */\n@Composable\nprivate fun TookDialog(event: FireEvent, onDismiss: () -> Unit, onSave: (Boolean?, Double?, String) -> Unit) {"""
assert old_dialog_start in open(P, encoding="utf-8").read(), "dialog header not found"

patch(P, old_dialog_start,
"""/** Everything the \"I took it\" dialog hands back. Only [taken] is required. */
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
 * The \"I took it\" dialog (M7).
 *
 * The one number that cannot be guessed is the price you actually filled at — between the alert and
 * your tap the market moves, and a plan measured from the wrong entry is a plan measured wrong. So
 * the dialog asks for it first, shows the levels redrawn from it (risk, R:R, and how much worse than
 * the signal bar your fill was), and then lets you close the trade either by typing where you got
 * out or by letting the candles after the alert settle it. Quick R buttons stay for the trades you
 * did not follow the plan on.
 */
@Composable
private fun TookDialog(event: FireEvent, onDismiss: () -> Unit, onSave: (TookAnswer) -> Unit) {""")

patch(P, """    var picked by remember { mutableStateOf(event.outcomeR) }
    var open by remember { mutableStateOf(event.taken == true && event.outcomeR == null) }
    var note by remember { mutableStateOf(event.note) }
    var text by remember { mutableStateOf(event.outcomeR?.let { "%+.2f".format(it) } ?: "") }

    val choices: List<Double?> = listOf(-1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 3.0)""",
"""    val inst = remember(event.id) { Instruments.resolve(event.symbol) }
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
    val mine = if (levels != null && fill != null) Levels.atYourFill(levels, fill, liveAtr, reanchor) else levels
    val fromPrices = if (mine != null && exit != null) Journal.rFor(mine.entry, exit, mine.stop) else null
    val result = if (fromPrices != null) fromPrices else if (open) null else picked

    fun load(settle: Boolean) {
        val instrument = inst ?: return
        scope.launch {
            loading = true
            problem = null
            try {
                val s = Radar.market.candles(instrument, event.timeframeMin, limit = 300)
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

    val choices: List<Double?> = listOf(-1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 3.0)""")

# dialog body: levels block + fill field, before the R chips
patch(P, """                Text(
                    "${event.alertName} fired ${formatTime(event.firedAt)} at ${Condition.fmt(event.price)}",
                    fontSize = 12.sp,
                    color = TextMid,
                )
                Text("Result in R — 1R is what you risked on the trade", fontSize = 12.sp, color = TextMid)""",
"""                Text(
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
                    val shown = mine
                    if (shown != null && fill != null) {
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
                                "Re-anchoring needs the candles (tap \\"Load the candles\\" below).",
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
                        OutlinedButton(onClick = { load(true) }, enabled = !loading) {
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
                Text("Result in R — 1R is what you risked on the trade", fontSize = 12.sp, color = TextMid)""")

# after the R chips: the exit-price field
patch(P, """                OutlinedTextField(
                    value = text,
                    onValueChange = { t ->
                        text = t
                        t.replace(',', '.').toDoubleOrNull()?.let { picked = it; open = false }
                    },
                    label = { Text("Or type it (e.g. +2.35)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )""",
"""                OutlinedTextField(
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
                }""")

# confirm button: save the whole answer
patch(P, """        confirmButton = {
            TextButton(onClick = { onSave(true, if (open) null else picked, note) }) { Text("Save as taken") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSave(false, null, note) }) { Text("Skipped it") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },""",
"""        confirmButton = {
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
            ) { Text("Save as taken") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSave(TookAnswer(taken = false, r = null, note = note)) }) { Text("Skipped it") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },""")
print("journal patched")
