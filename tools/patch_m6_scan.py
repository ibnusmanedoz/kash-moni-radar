"""S5 app patch: Scan screen scope (watchlist / session / manual list / class) + the user's cap."""
import sys
from patch import patch

P = "app/src/main/kotlin/com/kashmoni/radar/app/ui/ScanScreen.kt"

# ---------------------------------------------------------------- imports
patch(
    P,
    "import com.kashmoni.radar.core.market.MarketClass\n",
    "import com.kashmoni.radar.core.market.MarketClass\nimport com.kashmoni.radar.core.market.Session\n",
)
patch(
    P,
    "import androidx.compose.material3.Button\n",
    "import androidx.compose.material3.Button\nimport androidx.compose.material3.Checkbox\n",
)

# ---------------------------------------------------------------- scope kinds
patch(
    P,
    """/** What a sweep runs over — [market] = null means everything, capped by [ScanEngine.MARKET_CAP]. */
private enum class ScanScope(val label: String, val market: MarketClass?) {
    ALL("All markets", null),
    METALS("Metals", MarketClass.METALS),
    FOREX("Forex", MarketClass.FOREX),
    CRYPTO("Crypto spot", MarketClass.CRYPTO_SPOT),
    PERPS("Crypto perps", MarketClass.CRYPTO_FUT),
    SYNTH("Synthetics", MarketClass.SYNTHETICS),
}""",
    """/**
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
}""",
)

# ---------------------------------------------------------------- state
patch(
    P,
    """    var strategyId by rememberSaveable { mutableStateOf(scannable.firstOrNull()?.id ?: "") }
    var scope by rememberSaveable { mutableStateOf(ScanScope.METALS) }
    var bars by rememberSaveable { mutableIntStateOf(1000) }
    var state by remember { mutableStateOf<ScanState>(ScanState.Idle) }
    var picking by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf(false) }
    val job = rememberCoroutineScope()

    val strategy: StrategyDef? = Strategies.byId(strategyId)
    val markets = ScanEngine.scope(Instruments.all, scope.market)
    val running = state is ScanState.Running""",
    """    var strategyId by rememberSaveable { mutableStateOf(scannable.firstOrNull()?.id ?: "") }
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
            ScanKind.MY_ALERTS -> ScanEngine.watchlistScope(Instruments.all, followed, cap)
            ScanKind.SESSION -> ScanEngine.sessionScope(Instruments.all, session, cap)
            ScanKind.MANUAL -> ScanEngine.manualScope(Instruments.all, manual, cap)
            ScanKind.CLASS -> ScanEngine.scope(Instruments.all, scope.market, cap)
        }
    }
    val running = state is ScanState.Running""",
)

# ---------------------------------------------------------------- scope UI
patch(
    P,
    """            Text("Markets", fontSize = 12.sp, color = TextMid)
            ChoiceChips(ScanScope.entries, scope, { it.label }) { scope = it; state = ScanState.Idle }
            Hint(
                "${markets.size} market" + (if (markets.size == 1) "" else "s") + " · up to " + ScanEngine.MARKET_CAP +
                    " per sweep, one at a time. A cold sweep is a lot of requests — start with one class.",
            )""",
    """            Text("Which markets", fontSize = 12.sp, color = TextMid)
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
            )""",
)

# ---------------------------------------------------------------- run + cap
patch(
    P,
    "                enabled = strategy != null && !running,",
    "                enabled = strategy != null && !running && markets.isNotEmpty(),",
)
patch(
    P,
    """                                    Radar.scanner.scan(
                                        strategy = s,
                                        instruments = markets,
                                        bars = bars,""",
    """                                    Radar.scanner.scan(
                                        strategy = s,
                                        instruments = markets,
                                        bars = bars,
                                        cap = cap,""",
)

# ---------------------------------------------------------------- copy
patch(
    P,
    """            ScanState.Idle -> Hint(
                "Pick a strategy and a class, then run. You get one row per market: the trades it was tested on, \" +
                    \"the win rate, the average R per trade, the total, the profit factor and the worst drawdown — never a \" +
                    \"headline number without its sample size.",
            )""",
    """            ScanState.Idle -> Hint(
                "Pick a strategy and where to look, then run. You get one row per market: the trades it was tested on, " +
                    "the win rate, the average R per trade, the total, the profit factor and the worst drawdown — never a " +
                    "headline number without its sample size.",
            )""",
)

# ---------------------------------------------------------------- manual list dialog hook
patch(
    P,
    """    if (picking) {
        StrategyPicker(""",
    """    if (pickingList) {
        ManualListDialog(
            selected = manual,
            onSave = { picked -> Radar.settings.update { it.copy(scanManualSymbols = picked) } },
            onDismiss = { pickingList = false },
        )
    }

    if (picking) {
        StrategyPicker(""",
)

# ---------------------------------------------------------------- new composables
with open(P, encoding="utf-8") as fh:
    src = fh.read()
src = src.rstrip("\n") + "\n"
src += '''

/**
 * S5 — the manual sweep list. Kept in Settings, so it survives a restart and the next scan starts
 * where you left off. The list is a preference, not a hidden default: nothing here scans anything
 * you did not tick yourself.
 */
@Composable
private fun ManualListDialog(selected: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(selected.toSet()) }
    val grouped = remember { Instruments.all.groupBy { it.market } }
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
'''
with open(P, "w", encoding="utf-8") as fh:
    fh.write(src)
print("OK %s: appended ManualListDialog" % P)
print("scan patched")
