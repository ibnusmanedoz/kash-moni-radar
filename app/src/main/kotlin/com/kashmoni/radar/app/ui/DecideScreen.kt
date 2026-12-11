package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Match
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.BiasTag
import com.kashmoni.radar.core.strategy.Candidate
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Evidence
import com.kashmoni.radar.core.strategy.MarketReader
import com.kashmoni.radar.core.strategy.MarketState
import com.kashmoni.radar.core.strategy.Ranker
import com.kashmoni.radar.core.strategy.ScanEngine
import com.kashmoni.radar.core.strategy.Strategies
import com.kashmoni.radar.core.strategy.StrategyDef
import com.kashmoni.radar.core.strategy.TrendTag
import com.kashmoni.radar.core.strategy.TrendStrength
import com.kashmoni.radar.core.strategy.VolTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

private sealed interface DecideState {
    data object Idle : DecideState
    data class Loading(val step: String) : DecideState
    data class Done(
        val instrument: Instrument,
        val header: MarketState?,
        val headerTf: Timeframe,
        val ranked: List<Candidate>,
        val problems: List<String>,
        val at: Long,
    ) : DecideState
    data class Failed(val message: String) : DecideState
}

/**
 * One market, every legal strategy. The candles come from the shared
 * [com.kashmoni.radar.data.engine.MarketScanner] and the reading from
 * [ScanEngine] — the same code the markets scanner and the strategy watches use, so all three
 * charge the same trading costs and can never disagree about what "has evidence" means.
 */
private suspend fun analyse(instrument: Instrument, progress: (String) -> Unit): DecideState {
    val legal = ScanEngine.legalFor(instrument)
    if (legal.isEmpty()) return DecideState.Failed("No strategy applies to ${instrument.symbol}.")

    val problems = ArrayList<String>()
    val bars = Radar.settings.value.backtestBars.coerceIn(500, 5000)
    val loaded = try {
        progress("Loading ${instrument.symbol} candles ($bars per timeframe)…")
        Radar.scanner.load(instrument, legal, bars, problems, progress)
    } catch (e: Exception) {
        return DecideState.Failed(e.message ?: e.javaClass.simpleName)
    }

    progress("Backtesting ${legal.size} strategies on ${instrument.symbol}…")
    val candidates = withContext(Dispatchers.Default) {
        ScanEngine.evaluate(instrument, loaded, legal, bars)
    }

    // Header: the market at 15m if we have it, otherwise the shortest entry timeframe we loaded.
    val headerTf = if (loaded[Timeframe.M15.minutes] != null) Timeframe.M15
    else Timeframe.of(loaded.byTf.keys.minOrNull() ?: Timeframe.M15.minutes)
    val header = loaded[headerTf.minutes]?.let { e ->
        MarketReader.read(e, loaded[Timeframe.H1.minutes] ?: loaded[Timeframe.H4.minutes], loaded.btc4h)
    }
    if (candidates.isEmpty() && problems.isNotEmpty()) return DecideState.Failed(problems.joinToString("\n"))
    return DecideState.Done(instrument, header, headerTf, candidates, problems, loaded.at)
}

/**
 * v2.2 — the alert a strategy makes, built without a live candidate so a bulk action can create it
 * for a whole watchlist. Same shape as the scanner's one-tap alert: recurring, on the strategy's own
 * timeframe, muted for one trend candle after a fire, and wired to the strategy's own levels.
 * [id] is stable so tapping a bulk action twice replaces its rules instead of piling up duplicates.
 */
fun strategyAlertRule(
    symbol: String,
    strategy: StrategyDef,
    direction: Direction,
    id: String = UUID.randomUUID().toString(),
): AlertRule = AlertRule(
    id = id,
    name = "${strategy.name} · ${direction.label.lowercase()} · $symbol",
    symbol = symbol,
    timeframeMin = strategy.entryTf.first().minutes,
    conditions = strategy.conditions(direction),
    match = Match.ALL,
    trigger = Trigger.ON_CLOSE,
    repeat = true,
    cooldownMin = strategy.trendTf.minutes,       // SPEC: mute for one trend-timeframe candle after a fire
    direction = if (direction == Direction.LONG) com.kashmoni.radar.core.alert.AlertDirection.BUY else com.kashmoni.radar.core.alert.AlertDirection.SELL,
    createdAt = System.currentTimeMillis() / 1000,
    strategyId = strategy.id,                     // M7: fires with this strategy's own levels
)

fun alertFromStrategy(c: Candidate, symbol: String): AlertRule =
    strategyAlertRule(symbol = symbol, strategy = c.strategy, direction = c.direction)

@Composable
fun DecideScreen(onSetAlert: (AlertRule) -> Unit, onPlan: (PlanSeed) -> Unit = {}) {
    var symbol by rememberSaveable { mutableStateOf("XAUUSD") }
    var picking by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<DecideState>(DecideState.Idle) }
    var showAll by remember { mutableStateOf(false) }

    LaunchedEffect(symbol, reload) {
        val inst = Instruments.resolve(symbol)
        state = if (inst == null) DecideState.Failed("Unknown symbol $symbol") else {
            state = DecideState.Loading("Starting…")
            analyse(inst) { state = DecideState.Loading(it) }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                val inst = Instruments.resolve(symbol)
                Text("Decide for: $symbol" + (inst?.let { " · ${it.label}" } ?: ""))
            }
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
        }

        when (val st = state) {
            DecideState.Idle -> {}
            is DecideState.Loading -> SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text(st.step, fontSize = 14.sp)
                }
            }
            is DecideState.Failed -> SectionCard(title = "Couldn't analyse", accent = WarnAmber) {
                Text(st.message, fontSize = 13.sp)
                TextButton(onClick = { reload++ }) { Text("Try again") }
            }
            is DecideState.Done -> {
                st.header?.let { ConditionHeader(it, st.headerTf) }
                // Only setups that fit AND have evidence behind them are offered as recommendations (SPEC §8).
                val recommendations = st.ranked.filter { it.recommended && it.score >= Ranker.NO_EDGE_BELOW }
                val heldBack = st.ranked.filterNot { it in recommendations }
                if (recommendations.isEmpty()) {
                    SectionCard(title = "Nothing to recommend now", accent = WarnAmber) {
                        Text(
                            "No setup on ${st.instrument.symbol} clears both the fit bar and the evidence bar right now — waiting is a position.",
                            fontSize = 14.sp,
                        )
                        st.ranked.firstOrNull()?.let { top ->
                            Hint("Best fit was ${top.strategy.name} (${top.score}) but it was held back: ${top.evidence.label}.")
                        }
                        Hint("Rather than checking back here, set a watch below — Radar will tell you the moment something appears.")
                    }
                }

                recommendations.take(3).forEachIndexed { i, c ->
                    StrategyCard(
                        rank = i + 1,
                        c = c,
                        onSetAlert = { onSetAlert(alertFromStrategy(c, st.instrument.symbol)) },
                        onPlan = {
                            onPlan(
                                PlanSeed(
                                    symbol = st.instrument.symbol,
                                    tfMin = c.strategy.entryTf.first().minutes,
                                    buy = c.direction == Direction.LONG,
                                    targetR = c.strategy.targetR.takeIf { it > 0.0 && c.strategy.exitText == null },
                                ),
                            )
                        },
                    )
                }
                // SPEC §17.2. The card sits under the picks on purpose: when set-ups are already on offer it
                // must ask about the NEXT one, never read as "nothing here" — that contradicted the list above.
                WatchCard(
                    symbol = st.instrument.symbol,
                    defaultCadence = st.headerTf.minutes,
                    picksNow = recommendations.size,
                )
                BasketAlertCard()
                if (heldBack.isNotEmpty()) {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "Hide the ${heldBack.size} setups not recommended" else "Show ${heldBack.size} more setups (not recommended)")
                    }
                    if (showAll) {
                        SectionCard(title = "Ranked but not recommended", accent = TextMid) {
                            Hint("These match the conditions but don't have the evidence behind them — ranking alone isn't advice.")
                            heldBack.forEachIndexed { i, c ->
                                RankRow(i + recommendations.size + 1, c) { onSetAlert(alertFromStrategy(c, st.instrument.symbol)) }
                                WatchButton(
                                    symbol = st.instrument.symbol,
                                    strategy = c.strategy,
                                    label = "Tell me when this becomes available",
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
                val unavailable = Strategies.active.filter { !it.available }
                unavailable.forEach { Hint("${it.name}: ${it.note}") }
                if (st.problems.isNotEmpty()) Hint("Data issues: " + st.problems.joinToString("; "))
                Hint(
                    "Backtest: up to 1000 closed bars on each strategy's entry timeframe, entry at the signal close, " +
                        "stop = ATR multiple, target in R, stop assumed first if both are hit in one bar, and this " +
                        "market class's spread and fees taken off every trade. A setup is only offered when it has " +
                        "at least ${Ranker.MIN_TRADES} trades AND a positive expectancy here — past results still " +
                        "don't guarantee future ones. Analysed ${formatClock(st.at)}.",
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (picking) {
        SymbolPicker(current = symbol, onPick = { symbol = it; picking = false }, onDismiss = { picking = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionHeader(m: MarketState, tf: Timeframe) {
    SectionCard(title = "Market now · ${tf.label}", accent = RadarGold) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(m.trend.label, when (m.trend) {
                TrendTag.UP -> OkGreen
                TrendTag.DOWN -> DangerRed
                TrendTag.RANGE -> WarnAmber
                TrendTag.UNKNOWN -> TextMid
            })
            if (m.strength != TrendStrength.NONE) {
                Pill("${m.strength.label} · ${m.age.label.lowercase()} · ${m.ageBars} bars", if (m.strength == TrendStrength.STRONG) OkGreen else WarnAmber)
            }
            if (m.compression) Pill("Squeeze — breakout watch", RadarGold)
            if (m.erratic) Pill("Erratic — extra care", DangerRed)
            Pill(m.volatility.label, when (m.volatility) { VolTag.WILD -> DangerRed; VolTag.QUIET -> TextMid; VolTag.NORMAL -> SignalTeal })
            Pill("${m.session.label} session", SignalTeal)
            m.htf?.let { Pill("Higher TF ${it.label}", biasColor(it)) }
            m.btc?.let { Pill("BTC 4h ${it.label}", biasColor(it)) }
        }
        Hint(
            "ADX ${fmtOrDash(m.adx, 1)} · volatility ${fmtOrDash(m.atrRatio, 2)}× normal. " +
                (if (m.reliable) "" else "Missing: ${m.missing.joinToString(", ")} — read this state with care. ") +
                "Each strategy is judged on its own entry timeframe.",
        )
    }
}

@Composable
private fun biasColor(b: BiasTag): Color = when (b) {
    BiasTag.UP -> OkGreen
    BiasTag.DOWN -> DangerRed
    BiasTag.NEUTRAL -> WarnAmber
}

@Composable
private fun scoreColor(score: Int): Color = when {
    score >= 70 -> OkGreen
    score >= Ranker.NO_EDGE_BELOW -> RadarGold
    else -> TextMid
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrategyCard(rank: Int, c: Candidate, onSetAlert: () -> Unit, onPlan: () -> Unit) {
    val s: StrategyDef = c.strategy
    SectionCard(title = "#$rank", accent = scoreColor(c.score)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${c.direction.label} · entry ${s.entryTf.first().label} · trend ${s.trendTf.label}",
                    fontSize = 12.sp,
                    color = TextMid,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${c.score}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = scoreColor(c.score))
                Text("fit", fontSize = 10.sp, color = TextMid)
            }
        }
        Pill(c.direction.label.uppercase(), if (c.direction == Direction.LONG) OkGreen else DangerRed)
        val trades = c.backtest?.trades ?: 0
        Pill(
            when (c.evidence) {
                Evidence.VALIDATED -> "Evidence: validated · $trades trades"
                Evidence.THIN -> "Evidence: thin · $trades trades (needs ${Ranker.MIN_TRADES})"
                Evidence.NEGATIVE -> "Evidence: not positive after costs"
                Evidence.UNKNOWN -> "Evidence: none — no backtest"
            },
            if (c.evidence == Evidence.VALIDATED) OkGreen else WarnAmber,
        )
        Text(s.summary, fontSize = 13.sp, lineHeight = 18.sp)
        if (c.whyNow.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.whyNow.forEach { Pill(it, if (it.startsWith("SIGNAL")) RadarGold else OkGreen) }
            }
        }
        if (c.whyNot.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.whyNot.forEach { Pill(it, WarnAmber) }
            }
        }
        c.backtest?.let { BacktestTable(it, s) }
        Text("Entry rules", fontSize = 12.sp, color = TextMid)
        s.conditions(c.direction).forEach { Text("• ${it.describe()}", fontSize = 13.sp) }
        Hint("Exit: ${s.exitSummary}.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSetAlert) { Text("Set alert with this") }
            OutlinedButton(onClick = onPlan) { Text("Plan it") }
        }
    }
}

@Composable
private fun BacktestTable(b: Backtester.Result, s: StrategyDef) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Backtest on this symbol · ${b.bars} bars of ${s.entryTf.first().label}", fontSize = 12.sp, color = TextMid)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Trades", "${b.trades}")
            Stat("Win %", if (b.trades > 0) "%.0f".format(b.winRate * 100) else "—")
            Stat("PF", if (b.trades > 0) (if (b.profitFactor >= 99) "∞" else "%.2f".format(b.profitFactor)) else "—")
            Stat("Exp R", if (b.trades > 0) "%+.2f".format(b.expectancyR) else "—")
            Stat("Max DD", if (b.trades > 0) "%.1fR".format(b.maxDrawdownR) else "—")
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 10.sp, color = TextMid)
    }
}

@Composable
private fun RankRow(rank: Int, c: Candidate, onSetAlert: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", color = TextMid, modifier = Modifier.padding(end = 10.dp))
        Column(Modifier.weight(1f)) {
            Text("${c.strategy.name} · ${c.direction.label}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            val bt = c.backtest
            Text(
                if (bt != null && bt.trades > 0) "${bt.trades} trades · %+.2fR".format(bt.expectancyR) else "no test trades",
                fontSize = 11.sp,
                color = TextMid,
            )
        }
        Text("${c.score}", fontWeight = FontWeight.Bold, color = scoreColor(c.score))
        TextButton(onClick = onSetAlert) { Text("Alert") }
    }
}
