package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Evidence
import com.kashmoni.radar.core.strategy.Ranker
import com.kashmoni.radar.core.strategy.ScanEngine
import com.kashmoni.radar.core.strategy.ScanResult
import com.kashmoni.radar.core.strategy.ScanRow
import com.kashmoni.radar.core.strategy.Strategies
import com.kashmoni.radar.core.strategy.StrategyDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val step: String) : ScanState
    data class Done(val result: ScanResult) : ScanState
    data class Failed(val message: String) : ScanState
}

/**
 * S5 — how the sweep picks its markets. Four honest answers, because "everything" is not always the
 * useful one: the markets you follow, the markets open in a session, a list you keep yourself, or
 * one market class.
 */
private enum class ScanKind(val label: String) {
    MY_ALERTS("My alerts"),
    SESSION("By session"),
    MANUAL("Manual list"),
    CLASS("Market class"),
}

/** The market-class chips, shown only when [ScanKind.CLASS] is selected. [market] = null is all. */
private enum class ScanScope(val label: String, val market: MarketClass?) {
    ALL("All markets", null),
    METALS("Metals", MarketClass.METALS),
    FOREX("Forex", MarketClass.FOREX),
    CRYPTO("Crypto spot", MarketClass.CRYPTO_SPOT),
    PERPS("Crypto perps", MarketClass.CRYPTO_FUT),
    SYNTH("Synthetics", MarketClass.SYNTHETICS),
    INDICES("Indices", MarketClass.INDICES),
}

private val barChoices = listOf(500, 1000, 2000)

/**
 * SPEC §17.1 — the markets scanner: ONE strategy × many markets.
 *
 * The Decide screen answers "what should I take on THIS market?"; this answers "is this strategy
 * worth anything anywhere?". Because a sweep of many markets always produces a flattering winner,
 * the screen leads with what it tested and how many markets would look good by chance alone, sorts
 * undecided samples to the bottom, and never shows a headline number without its sample size.
 */
@Composable
fun ScanScreen(onBack: () -> Unit) {
    val scannable = remember { Strategies.all.filter { it.available } }
    var strategyId by rememberSaveable { mutableStateOf(scannable.firstOrNull()?.id ?: "") }
    var kind by rememberSaveable { mutableStateOf(ScanKind.MY_ALERTS) }
    var scope by rememberSaveable { mutableStateOf(ScanScope.METALS) }
    var session by rememberSaveable { mutableStateOf(Session.at(System.currentTimeMillis() / 1000)) }
    var bars by rememberSaveable { mutableIntStateOf(1000) }
    var state by remember { mutableStateOf<ScanState>(ScanState.Idle) }
    var picking by remember { mutableStateOf(false) }
    var pickingList by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf(false) }
    val job = rememberCoroutineScope()

    val settings by Radar.settings.settings.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    val nowSec = System.currentTimeMillis() / 1000

    val strategy: StrategyDef? = Strategies.byId(strategyId)
    // The watchlist is what the app already knows you follow: the markets with an enabled alert.
    val followed = remember(rules) { rules.filter { it.enabled }.map { it.symbol }.distinct() }
    val manual = settings.scanManualSymbols
    val cap = ScanEngine.cap(settings.marketCap)
    val markets = remember(kind, scope, session, followed, manual, cap) {
        when (kind) {
            ScanKind.MY_ALERTS -> ScanEngine.watchlistScope(Instruments.listed(), followed, cap)
            ScanKind.SESSION -> ScanEngine.sessionScope(Instruments.listed(), session, cap)
            ScanKind.MANUAL -> ScanEngine.manualScope(Instruments.listed(), manual, cap)
            ScanKind.CLASS -> ScanEngine.scope(Instruments.listed(), scope.market, cap)
        }
    }
    val running = state is ScanState.Running

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            ScreenTitle("Scan markets")
        }

        SectionCard(title = "What to scan", accent = RadarGold) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(strategy?.name ?: "Pick a strategy")
            }
            strategy?.let { s ->
                Hint(
                    s.summary + " Entries on " + s.entryTf.first().label + " only, with the exit this strategy is defined " +
                        "with: stop " + "%.1f".format(s.stopAtr) + "× ATR(14), target " + "%.1f".format(s.targetR) +
                        "R, time-out after " + s.maxBars + " bars.",
                )
            }
            Text("Which markets", fontSize = 12.sp, color = TextMid)
            ChoiceChips(ScanKind.entries, kind, { it.label }) { kind = it; state = ScanState.Idle }
            when (kind) {
                ScanKind.MY_ALERTS -> Hint(
                    if (followed.isEmpty()) {
                        "Nothing to scan yet: the watchlist is the markets your enabled alerts watch, so create an alert " +
                            "or choose another scope."
                    } else {
                        "Your enabled alerts watch: " + followed.take(12).joinToString(", ") +
                            (if (followed.size > 12) " …" else "") + "."
                    },
                )
                ScanKind.SESSION -> {
                    ChoiceChips(Session.entries, session, { it.label }) { session = it; state = ScanState.Idle }
                    Hint(
                        "Open right now: ${Session.at(nowSec).label}. Forex and metals only trade London and New York; " +
                            "crypto and synthetics run around the clock, so they are always in a session sweep. Tokyo hours " +
                            "are not offered because no strategy here is built for them.",
                    )
                }
                ScanKind.MANUAL -> {
                    OutlinedButton(onClick = { pickingList = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (manual.isEmpty()) "Pick markets"
                            else "Edit list (${manual.size} market" + (if (manual.size == 1) "" else "s") + ")",
                        )
                    }
                    Hint(
                        "Your own list, kept in Settings and reused next time. The sweep always runs in market order, " +
                            "whatever order you picked, so two runs compare fairly.",
                    )
                }
                ScanKind.CLASS -> {
                    ChoiceChips(ScanScope.entries, scope, { it.label }) { scope = it; state = ScanState.Idle }
                    Hint("One market class at a time.")
                }
            }
            Hint(
                "${markets.size} market" + (if (markets.size == 1) "" else "s") + " in this sweep · up to " + cap +
                    ", one at a time (change the cap in Settings › Scan). A cold sweep is a lot of requests.",
            )
            Text("History per market", fontSize = 12.sp, color = TextMid)
            ChoiceChips(barChoices, bars, { "$it bars" }) { bars = it; state = ScanState.Idle }
            Hint("Every market is tested on its own closed bars, with this market class's spread and fees taken off each trade.")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = strategy != null && !running && markets.isNotEmpty(),
                onClick = {
                    val s = strategy
                    if (s != null) {
                        stop = false
                        state = ScanState.Running("Starting…")
                        job.launch {
                            val res = try {
                                withContext(Dispatchers.IO) {
                                    Radar.scanner.scan(
                                        strategy = s,
                                        instruments = markets,
                                        bars = bars,
                                        cap = cap,
                                        progress = { state = ScanState.Running(it) },
                                        stopped = { stop },
                                    )
                                }
                            } catch (e: Exception) {
                                state = ScanState.Failed(e.message ?: e.javaClass.simpleName)
                                return@launch
                            }
                            state = ScanState.Done(res)
                        }
                    }
                },
            ) { Text(if (running) "Scanning…" else "Run the sweep") }
            if (running) {
                TextButton(onClick = { stop = true }) { Text("Stop") }
                CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp)
            }
        }

        when (val st = state) {
            ScanState.Idle -> Hint(
                "Pick a strategy and where to look, then run. You get one row per market: the trades it was tested on, " +
                    "the win rate, the average R per trade, the total, the profit factor and the worst drawdown — never a " +
                    "headline number without its sample size.",
            )
            is ScanState.Running -> SectionCard { Text(st.step, fontSize = 14.sp) }
            is ScanState.Failed -> SectionCard(title = "Scan failed", accent = WarnAmber) {
                Text(st.message, fontSize = 13.sp)
            }
            is ScanState.Done -> {
                val r = st.result
                ScanVerdict(r)
                if (r.skipped.isNotEmpty()) Hint("Left out: " + r.skipped.joinToString("; ") + ".")
                r.ranked.forEach { row -> ScanRowCard(r.strategy, row) }
                Hint(
                    "Fit is the same ranking the Decide screen uses, so a 'fits now' row is the setup that screen would " +
                        "offer on that market today; the evidence column is the backtest behind it. A scan cannot see the " +
                        "future: it says where this strategy has been measurably working, not where it will.",
                )
            }
        }
        Hint("Scans run on this phone against the same feeds the alerts use, and are not saved.")
    }

    if (pickingList) {
        ManualListDialog(
            selected = manual,
            onSave = { picked -> Radar.settings.update { it.copy(scanManualSymbols = picked) } },
            onDismiss = { pickingList = false },
        )
    }

    if (picking) {
        StrategyPicker(
            current = strategyId,
            onPick = { strategyId = it; picking = false; state = ScanState.Idle },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun ScanVerdict(r: ScanResult) {
    SectionCard(title = "Honest reading", accent = WarnAmber) {
        Text(r.verdict(), fontSize = 13.sp, lineHeight = 18.sp)
        if (r.tested > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ScanStat("Markets", "${r.tested}")
                ScanStat("Looks +", "${r.profitable}")
                ScanStat("Chance", if (r.tested % 2 == 0) "${r.tested / 2}" else "%.1f".format(r.luckExpected))
                ScanStat("Evidence", "${r.validated}")
                ScanStat("Fits now", "${r.fitNow}")
            }
        }
    }
}

@Composable
private fun ScanRowCard(strategy: StrategyDef, row: ScanRow) {
    val accent = when {
        row.fitsNow -> OkGreen
        row.evidence == Evidence.VALIDATED -> RadarGold
        else -> TextMid
    }
    SectionCard(accent = accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.symbol, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${row.label} · ${row.market.label} · entries on ${strategy.entryTf.first().label}",
                    fontSize = 11.sp,
                    color = TextMid,
                )
            }
            Text("${row.score}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(" fit", fontSize = 10.sp, color = TextMid)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (row.fitsNow) Pill("FITS NOW", OkGreen)
            Pill(row.direction.label.uppercase(), if (row.direction == Direction.LONG) OkGreen else WarnAmber)
            Pill(
                when (row.evidence) {
                    Evidence.VALIDATED -> "evidence: validated"
                    Evidence.THIN -> "evidence: thin"
                    Evidence.NEGATIVE -> "evidence: not positive"
                    Evidence.UNKNOWN -> "evidence: none"
                },
                if (row.evidence == Evidence.VALIDATED) OkGreen else WarnAmber,
            )
            if (row.signalOnLastBar) Pill("signal on last bar", RadarGold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ScanStat("Trades", "${row.trades}")
            ScanStat("Win %", if (row.trades > 0) "%.0f".format(row.winRate * 100) else "—")
            ScanStat("Exp R", if (row.trades > 0) "%+.2f".format(row.expectancyR) else "—")
            ScanStat("Total R", if (row.trades > 0) "%+.1f".format(row.totalR) else "—")
            ScanStat("PF", row.profitFactorText())
            ScanStat("Max DD", if (row.trades > 0) "%.1fR".format(row.maxDrawdownR) else "—")
        }
        if (row.trades < Ranker.MIN_TRADES) {
            Hint(
                "Only ${row.trades} trades in ${row.bars} bars — too few to mean anything (the bar is " +
                    "${Ranker.MIN_TRADES}), so it is listed last on purpose.",
            )
        }
        if (row.profitFactor == null && row.trades > 0) {
            Hint("PF —*: no losing trade in the sample, so the ratio is undefined, not enormous.")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            WatchButton(symbol = row.symbol, strategy = strategy, label = "Tell me when this fits")
            Hint("Says it once, when this strategy has enough evidence on ${row.symbol}.")
        }
    }
}

@Composable
private fun ScanStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 10.sp, color = TextMid)
    }
}

/** One of the 14 strategies (only the ones that are actually available). */
@Composable
private fun StrategyPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Strategy") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Strategies.all.filter { it.available }.forEach { s ->
                    val symbols = s.symbols?.joinToString(" ") ?: "takes any market in scope"
                    val markets = if (s.markets.size == MarketClass.entries.size) "all markets"
                    else s.markets.joinToString(", ") { it.label }
                    Column(Modifier.fillMaxWidth().clickable { onPick(s.id) }.padding(vertical = 10.dp)) {
                        Text(
                            s.name,
                            fontWeight = if (s.id == current) FontWeight.Bold else FontWeight.Medium,
                            color = if (s.id == current) RadarGold else MaterialTheme.colorScheme.onSurface,
                        )
                        Text("${s.entryTf.first().label} entries · $markets · $symbols", fontSize = 11.sp, color = TextMid)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}


/**
 * S5 — the manual sweep list. Kept in Settings, so it survives a restart and the next scan starts
 * where you left off. The list is a preference, not a hidden default: nothing here scans anything
 * you did not tick yourself.
 */
@Composable
private fun ManualListDialog(selected: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(selected.toSet()) }
    val grouped = remember { Instruments.listed().groupBy { it.market } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Markets to scan (${picked.size})") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                MarketClass.entries.forEach { cls ->
                    val list = grouped[cls].orEmpty()
                    if (list.isEmpty()) return@forEach
                    Text(
                        cls.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMid,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                    list.forEach { inst ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                picked = if (inst.symbol in picked) picked - inst.symbol else picked + inst.symbol
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = inst.symbol in picked, onCheckedChange = null)
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Text(inst.symbol, fontSize = 14.sp)
                                Text(inst.label, fontSize = 11.sp, color = TextMid)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(picked.toList()); onDismiss() }) { Text("Save") } },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { picked = emptySet() }) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
