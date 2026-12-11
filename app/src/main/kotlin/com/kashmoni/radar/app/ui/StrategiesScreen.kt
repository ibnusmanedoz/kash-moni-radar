package com.kashmoni.radar.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.Hairline
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.WatchLevel
import com.kashmoni.radar.core.alert.Match
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Ranker
import com.kashmoni.radar.core.strategy.Strategies
import com.kashmoni.radar.core.strategy.StrategyDef
import com.kashmoni.radar.core.alert.EntryTrigger
import com.kashmoni.radar.core.alert.TrendMode
import com.kashmoni.radar.core.alert.TargetMode
import com.kashmoni.radar.core.market.Timeframe
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Strategies tab: the Trend + Zone + Entry family (with its options) and the trader's own two. */
@Composable
fun StrategiesScreen(onSetAlert: (AlertRule) -> Unit, onScan: (strategyId: String?) -> Unit = {}) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = openId?.let { Strategies.byId(it) }
    if (open != null) {
        BackHandler { openId = null }
        StrategyDetail(open, onBack = { openId = null }, onSetAlert = onSetAlert, onScan = { onScan(open.id) })
        return
    }

    val st by Radar.settings.settings.collectAsState()
    // keep the generated Trend + Zone + Entry strategies in step with the options right away
    val opts = Strategies.tzeOptionsOf(st.tzeTrendTfMin, st.tzeTfMin, st.tzeEntry, st.tzeTrend, st.tzeTarget)
    Strategies.tzeOptions = opts
    val list = remember(opts) { Strategies.active }

    // First visit: ask which timeframes this trader uses (1h trend / 15m entry pre-selected).
    if (!st.tzeAsked) {
        var t by remember { mutableStateOf(opts.trendTf) }
        var e by remember { mutableStateOf(opts.entryTf) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text("How do you trade?") },
            text = {
                Column {
                    Text("What timeframe do you read the trend on?", fontSize = 13.sp, color = TextMid)
                    ChoiceChips(Strategies.TREND_TFS, t, { it.label }) { v ->
                        t = v
                        val ok = Strategies.entryTfsFor(v)
                        if (e !in ok) e = ok.last()
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("What timeframe do you enter on?", fontSize = 13.sp, color = TextMid)
                    ChoiceChips(Strategies.entryTfsFor(t), e, { it.label }) { v -> e = v }
                    Spacer(Modifier.height(8.dp))
                    Hint("1h trend with 15m entries is the default. Scalpers can go as low as 5m trend with 1m entries. You can change this any time below.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Radar.settings.update { it.copy(tzeTrendTfMin = t.minutes, tzeTfMin = e.minutes, tzeAsked = true) }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { Radar.settings.update { it.copy(tzeAsked = true) } }) { Text("Use 1h / 15m") }
            },
        )
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            SectionCard(title = "Trend + Zone + Entry") {
                Hint("Every zone strategy below trades with the ${opts.trendTf.label} trend, waits for price to reach its zone on the ${opts.entryTf.label} chart, then enters on your trigger. Tight stop just beyond the entry candle.")
                Text("What timeframe do you read the trend on?", fontSize = 12.sp, color = TextMid)
                ChoiceChips(Strategies.TREND_TFS, opts.trendTf, { it.label }) { v ->
                    val ok = Strategies.entryTfsFor(v)
                    val e = if (opts.entryTf in ok) opts.entryTf else ok.last()
                    Radar.settings.update { it.copy(tzeTrendTfMin = v.minutes, tzeTfMin = e.minutes) }
                }
                Text("What timeframe do you enter on?", fontSize = 12.sp, color = TextMid)
                ChoiceChips(Strategies.entryTfsFor(opts.trendTf), opts.entryTf, { it.label }) { v -> Radar.settings.update { it.copy(tzeTfMin = v.minutes) } }
                if (opts.trendTf == Timeframe.H1 && opts.entryTf == Timeframe.M15) Hint("Default: 1h trend, 15m entry.")
                Text("Entry trigger", fontSize = 12.sp, color = TextMid)
                ChoiceChips(EntryTrigger.entries, st.tzeEntry, { if (it == EntryTrigger.CANDLE) "Candlestick" else "Stochastic 8,3,3" }) { v -> Radar.settings.update { it.copy(tzeEntry = v) } }
                Text("How the ${opts.trendTf.label} trend is read", fontSize = 12.sp, color = TextMid)
                ChoiceChips(TrendMode.entries, st.tzeTrend, { it.label }) { v -> Radar.settings.update { it.copy(tzeTrend = v) } }
                Hint(st.tzeTrend.blurb.replaceFirstChar { it.uppercase() } + ".")
                Text("Target", fontSize = 12.sp, color = TextMid)
                ChoiceChips(TargetMode.entries, st.tzeTarget, { it.label }) { v -> Radar.settings.update { it.copy(tzeTarget = v) } }
            }
            Spacer(Modifier.height(8.dp))
            Hint("Each strategy is a set of exact rules. Tap one for the long and short rules, where it works, exits, and a backtest on any symbol.")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onScan(null) }, modifier = Modifier.fillMaxWidth()) {
                Text("🔭 Scan my watchlist with a strategy")
            }
            Spacer(Modifier.height(8.dp))
        }
        items(list, key = { it.id }) { s ->
            Row(
                Modifier.fillMaxWidth().clickable { openId = s.id }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.name, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                        if (!s.available) {
                            Spacer(Modifier.size(8.dp))
                            Pill("soon", TextMid)
                        }
                    }
                    Text(s.summary, fontSize = 13.sp, color = TextMid, lineHeight = 18.sp)
                    Text(
                        "${s.entryTf.joinToString("/") { it.label }} entry · ${marketsLabel(s)}",
                        fontSize = 12.sp,
                        color = TextMid,
                    )
                }
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMid)
            }
            HorizontalDivider(color = Hairline)
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun marketsLabel(s: StrategyDef): String = when {
    s.symbols != null -> s.symbols!!.joinToString(", ")
    s.markets.size == MarketClass.entries.size -> "all markets"
    else -> s.markets.joinToString(", ") { it.label }
}

private sealed interface BtState {
    data object Idle : BtState
    data object Running : BtState
    data class Done(val symbol: String, val results: List<Pair<Direction, Backtester.Result>>) : BtState
    data class Failed(val message: String) : BtState
}

private fun defaultSymbolFor(s: StrategyDef): String {
    s.symbols?.firstOrNull()?.let { return it }
    return when {
        MarketClass.METALS in s.markets -> "XAUUSD"
        MarketClass.FOREX in s.markets -> "EURUSD"
        MarketClass.CRYPTO_SPOT in s.markets -> "BTCUSDT"
        MarketClass.CRYPTO_FUT in s.markets -> "BTCUSDT.P"
        else -> "R_75"
    }
}

private fun alertFor(s: StrategyDef, d: Direction, symbol: String) = AlertRule(
    id = UUID.randomUUID().toString(),
    name = "${s.name} · ${d.label.lowercase()}",
    symbol = symbol,
    timeframeMin = s.entryTf.first().minutes,
    conditions = s.conditions(d),
    match = Match.ALL,
    trigger = Trigger.ON_CLOSE,
    cooldownMin = s.trendTf.minutes,
    direction = if (d == Direction.LONG) com.kashmoni.radar.core.alert.AlertDirection.BUY else com.kashmoni.radar.core.alert.AlertDirection.SELL,
    createdAt = System.currentTimeMillis() / 1000,
    strategyId = s.id,                            // M7: fires with this strategy's own levels
)

private fun tagWords(tags: Set<String>): String = tags.joinToString(", ") { Ranker.pretty(it) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrategyDetail(s: StrategyDef, onBack: () -> Unit, onSetAlert: (AlertRule) -> Unit, onScan: () -> Unit) {
    val scope = rememberCoroutineScope()
    var symbol by rememberSaveable(s.id) { mutableStateOf(defaultSymbolFor(s)) }
    var picking by remember { mutableStateOf(false) }
    var bt by remember(s.id) { mutableStateOf<BtState>(BtState.Idle) }
    val inst = Instruments.resolve(symbol)
    val legalDirs = Direction.entries.filter { d -> inst != null && Ranker.isLegal(s, inst, d, null) }

    fun runBacktest() {
        val i = inst ?: return
        if (!Radar.useBacktest()) return
        bt = BtState.Running
        scope.launch {
            bt = try {
                val tf = s.entryTf.first()
                val now = System.currentTimeMillis() / 1000
                val series = AlertEvaluator.closedBars(Radar.market.candles(i, tf.minutes, limit = 1000, maxAgeSec = 60), now)
                val res = withContext(Dispatchers.Default) {
                    legalDirs.map { d ->
                        d to Backtester.run(
                            series, s.conditions(d), d, s.stopAtr, s.targetR, s.maxBars,
                            Backtester.costPct(i.market),
                        )
                    }
                }
                BtState.Done(i.symbol, res)
            } catch (e: Exception) {
                BtState.Failed(e.message ?: "Feed unreachable")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            Text("Strategies", color = TextMid, fontSize = 14.sp)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScreenTitle(s.name)
            Text(s.summary, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
            s.note?.let { Text(it, color = WarnAmber, fontSize = 13.sp) }
            if (s.available && inst != null) {
                WatchCard(
                    symbol = symbol,
                    strategy = s,
                    defaultLevel = WatchLevel.VALIDATED,
                    defaultCadence = s.entryTf.first().minutes,
                )
            }

            SectionCard(title = "At a glance") {
                KV("Markets", marketsLabel(s))
                KV("Entry timeframe", s.entryTf.joinToString(" / ") { it.label })
                KV("Trend timeframe", s.trendTf.label)
                KV("Directions", "Long" + if (s.markets.any { it.shortAllowed }) " · Short" else "")
                if (s.hiddenIn.isNotEmpty()) KV("Hidden during", s.hiddenIn.joinToString(", ") { it.label })
            }

            SectionCard(title = "Works best when") {
                Text(tagWords(s.likes).ifBlank { "—" }, fontSize = 14.sp)
                Text("Avoid when", fontSize = 12.sp, color = TextMid)
                Text(tagWords(s.avoids).ifBlank { "—" }, fontSize = 14.sp)
            }

            if (s.available) {
                SectionCard(title = "Long — all must be true", accent = OkGreen) {
                    s.long.forEach { Text("• ${it.describe()}", fontSize = 14.sp) }
                }
                SectionCard(title = "Short — all must be true", accent = DangerRed) {
                    s.short.forEach { Text("• ${it.describe()}", fontSize = 14.sp) }
                    Hint("Shorts are never offered on crypto spot (no borrowing).")
                }
                SectionCard(title = "Exits") {
                    if (s.exitText != null) {
                        KV("Exits", s.exitText!!)
                    } else {
                        KV("Stop", "${fmtOrDash(s.stopAtr, 1)} × ATR(14) from entry")
                        KV("Target", "${fmtOrDash(s.targetR, 1)} × risk (R)")
                    }
                    KV("Time-out", "${s.maxBars} bars on ${s.entryTf.first().label}")
                    KV("After an alert", "muted for one ${s.trendTf.label} candle")
                }

                SectionCard(title = "Backtest on a symbol") {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(symbol + (inst?.let { " · ${it.label}" } ?: " (unknown)"))
                    }
                    if (inst != null && legalDirs.isEmpty()) {
                        Text("This strategy doesn't apply to ${inst.symbol}.", color = WarnAmber, fontSize = 13.sp)
                    } else {
                        Button(onClick = { runBacktest() }, enabled = bt != BtState.Running && inst != null) {
                            Text("Run backtest (${s.entryTf.first().label}, up to 1000 bars)")
                        }
                    }
                    when (val b = bt) {
                        BtState.Idle -> {}
                        BtState.Running -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        is BtState.Failed -> Text(b.message, color = WarnAmber, fontSize = 13.sp)
                        is BtState.Done -> b.results.forEach { (d, r) ->
                            Text("${d.label} · ${b.symbol}", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                            if (r.trades == 0) {
                                Hint("No trades in ${r.bars} bars.")
                            } else {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    KVInline("Trades", "${r.trades}")
                                    KVInline("Win", "%.0f%%".format(r.winRate * 100))
                                    KVInline("PF", if (r.profitFactor >= 99) "∞" else "%.2f".format(r.profitFactor))
                                    KVInline("Avg", "%+.2fR".format(r.expectancyR))
                                    KVInline("Max DD", "%.1fR".format(r.maxDrawdownR))
                                }
                                EquityCurve(r.curve)
                            }
                            var showChart by remember(b.symbol, d) { mutableStateOf(false) }
                            TextButton(onClick = { showChart = true }) { Text("📈 See ${d.label.lowercase()} setups on the chart") }
                            if (showChart) ChartSheet(
                                title = "${s.name} · ${d.label}",
                                symbol = b.symbol,
                                tfMin = s.entryTf.first().minutes,
                                conditions = s.conditions(d),
                                buy = d == Direction.LONG,
                                onDismiss = { showChart = false },
                            )
                            if (r.signalNow) Pill("Signal on the last closed bar", OkGreen)
                        }
                    }
                }

                SectionCard(title = "Where does it work?") {
                    Hint("Run ${s.name} over every market on your watchlist and rank them by how it actually did there.")
                    OutlinedButton(onClick = onScan) { Text("🔭 Scan my watchlist") }
                }

                SectionCard(title = "Create an alert") {
                    Hint("Pre-fills the alert builder with these exact rules for $symbol — you can still edit them.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        legalDirs.forEach { d ->
                            Button(onClick = { onSetAlert(alertFor(s, d, inst!!.symbol)) }) { Text("${d.label} alert") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (picking) {
        SymbolPicker(current = symbol, onPick = { symbol = it; picking = false; bt = BtState.Idle }, onDismiss = { picking = false })
    }
}

@Composable
private fun KVInline(label: String, value: String) {
    Column {
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(label, fontSize = 11.sp, color = TextMid)
    }
}
