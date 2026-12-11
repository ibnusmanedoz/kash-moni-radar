package com.kashmoni.radar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.Hairline
import com.kashmoni.radar.app.ui.theme.MonoNumber
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.Subtle
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.chart.LineStyle
import com.kashmoni.radar.core.chart.Plot
import com.kashmoni.radar.core.chart.PlotColour
import com.kashmoni.radar.core.chart.PlotLine
import com.kashmoni.radar.core.chart.PlotPane
import com.kashmoni.radar.core.chart.PlotShade
import com.kashmoni.radar.core.chart.Plots
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.LevelSet
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.strategy.Candidate
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Evidence
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * v2.3 — the Chart tab.
 *
 * One market, its candles, and every strategy the market can carry underneath. The bars come from
 * the Radar server when it answers (the same cached download the scanner and the server alerts use,
 * so the chart can never show a bar that disagrees with an alert), and straight from the exchange
 * when it doesn't.
 *
 * Strategy levels are ALWAYS computed on the strategy's OWN timeframe — a 4h Donchian setup drawn
 * while you look at 15m candles still uses 4h bars for its Donchian band. That is the whole point of
 * the tab: the chart is a view, not a second opinion.
 */
@Composable
fun ChartScreen(
    initialSymbol: String? = null,
    onSetAlert: (AlertRule) -> Unit,
    onPlan: (PlanSeed) -> Unit,
) {
    val app by Radar.settings.settings.collectAsState()
    val fires by Radar.log.events.collectAsState()
    val rules by Radar.alerts.rules.collectAsState()
    val scope = rememberCoroutineScope()

    var symbol by rememberSaveable { mutableStateOf(initialSymbol ?: app.watchlist.orEmpty().firstOrNull() ?: "BTCUSDT") }
    var tfMin by rememberSaveable { mutableIntStateOf(Timeframe.H4.minutes) }
    var visible by rememberSaveable { mutableIntStateOf(90) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    // v2.4 — which indicators are drawn. "auto" means: the defaults plus every indicator the selected
    // setup's conditions read, so picking a strategy on the matrix shows you what it is looking at.
    // Any other value is the user's own list, comma-joined, and it stays exactly that.
    var plotCsv by rememberSaveable { mutableStateOf(AUTO_PLOTS) }
    var pickingPlots by rememberSaveable { mutableStateOf(false) }
    var showJournal by rememberSaveable { mutableStateOf(true) }
    var showAlerts by rememberSaveable { mutableStateOf(true) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var selectedStrategy by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<AlertDraft?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var decide by remember { mutableStateOf<DecideState>(DecideState.Idle) }

    // Bars opened in this session, addressed by market+timeframe so switching market can never draw
    // the previous market's candles, and capped so a long wander keeps only what was opened lately.
    val cache = remember { BarCache() }
    val instrument = remember(symbol) { Instruments.resolve(symbol) }
    val series = instrument?.let { cache[it.symbol, tfMin] }
    val digits = instrument?.digits?.takeIf { it > 0 } ?: 2

    // ---- candles for the timeframe on screen ---------------------------------------------------
    LaunchedEffect(symbol, tfMin, reload) {
        loading = true
        error = null
        try {
            val ins = instrument ?: return@LaunchedEffect
            cache[ins.symbol, tfMin] = chartBars(ins, tfMin, 500)
            offset = 0
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            loading = false
        }
    }

    // ---- every strategy's verdict on this market -----------------------------------------------
    LaunchedEffect(symbol, reload) {
        decide = DecideState.Idle
        selectedStrategy = null
        decide = analyse(instrument ?: return@LaunchedEffect) { step -> decide = DecideState.Loading(step) }
    }

    val ranked = (decide as? DecideState.Done)?.ranked.orEmpty()
    val chosen: Candidate? = remember(ranked, selectedStrategy) {
        ranked.firstOrNull { it.strategy.id == selectedStrategy } ?: ranked.firstOrNull()
    }

    // The selected strategy's own bars — needed for its levels, which live on ITS timeframe.
    val strategyTf = chosen?.strategy?.entryTf?.first()?.minutes
    val strategyBars: ChartBars? = strategyTf?.let { tf -> instrument?.let { cache[it.symbol, tf] } }
    LaunchedEffect(strategyTf, symbol) {
        val tf = strategyTf ?: return@LaunchedEffect
        val ins = instrument ?: return@LaunchedEffect
        if (cache[ins.symbol, tf] == null) {
            try {
                cache[ins.symbol, tf] = chartBars(ins, tf, 400)
            } catch (_: Exception) { }
        }
    }

    val levelSet: LevelSet? = remember(strategyBars, chosen, instrument) {
        val c = chosen ?: return@remember null
        val bars = strategyBars?.series?.closedOnly() ?: return@remember null
        val s = c.strategy
        try {
            Levels.fromStrategy(s, buy = c.direction == com.kashmoni.radar.core.strategy.Direction.LONG, series = bars, market = instrument?.market ?: return@remember null)
        } catch (_: Exception) {
            null
        }
    }

    // Pending manual alert lines on this market (price conditions only — strategy alerts draw their
    // own levels further up, from the strategy, not from a stored number).
    val alertLines: List<Pair<Double, String>> = remember(rules, symbol) {
        rules.filter { it.enabled && it.symbol == symbol }
            .flatMap { r -> r.conditions.mapNotNull { c -> priceOf(c)?.let { it to r.name.ifBlank { "alert" } } } }
    }

    val events = remember(fires, symbol) { fires.filter { it.symbol == symbol } }

    // ---- which indicators are on the chart, and their numbers -------------------------------------
    // Auto = the defaults + whatever the selected setup's conditions read; otherwise the user's list.
    val explicitIds: Set<String>? = remember(plotCsv) {
        if (plotCsv == AUTO_PLOTS) null else plotCsv.split(',').filter { it.isNotBlank() }.toSet()
    }
    val activeIds: List<String> = remember(explicitIds, chosen, series) {
        explicitIds?.toList() ?: run {
            val ids = LinkedHashSet(Plots.defaultIds)
            chosen?.let { c ->
                val conds = when (c.direction) {
                    Direction.LONG -> c.strategy.long
                    Direction.SHORT -> c.strategy.short
                }
                ids.addAll(Plots.forConditions(conds))
            }
            ids.toList()
        }
    }
    val suggestedIds: Set<String> = remember(chosen) {
        chosen?.let { c ->
            val conds = when (c.direction) {
                Direction.LONG -> c.strategy.long
                Direction.SHORT -> c.strategy.short
            }
            Plots.forConditions(conds).toSet()
        }.orEmpty()
    }
    val plots: List<Plot> = remember(activeIds, series) {
        val s = series ?: return@remember emptyList()
        activeIds.mapNotNull { id -> runCatching { Plots.compute(id, s.series) }.getOrNull() }
    }
    fun setPlots(ids: Collection<String>) {
        plotCsv = if (ids.isEmpty()) "" else ids.joinToString(",")
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---------- header ----------
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(symbol, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(Timeframe.of(tfMin).label, fontSize = 12.sp, color = TextMid)
                    series?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(if (it.fromServer) "server" else "exchange", fontSize = 10.sp, color = TextMid)
                    }
                }
                series?.candles?.lastOrNull()?.let { last ->
                    val prev = series.candles.getOrNull(series.candles.size - 2)
                    val chg = if (prev != null && prev.close != 0.0) (last.close - prev.close) / prev.close * 100.0 else 0.0
                    Text(
                        "${px(last.close, digits)}   ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%",
                        fontSize = 13.sp,
                        color = if (chg >= 0) OkGreen else DangerRed,
                        style = MonoNumber,
                    )
                }
            }
            TextButton(onClick = { picking = !picking }) { Text(if (picking) "Close" else "Market") }
            TextButton(onClick = { reload++ }) { Text("Reload") }
        }

        if (picking) MarketPicker(symbol) { picked ->
            symbol = picked
            picking = false
            // No cache to clear: bars are addressed by market+timeframe, so the new market simply has
            // none yet and the other markets' bars stay ready if the user picks one of them again.
        }

        // ---------- timeframe + toggles ----------
        ChoiceChips(
            options = listOf(Timeframe.M15, Timeframe.H1, Timeframe.H4, Timeframe.D1),
            selected = Timeframe.of(tfMin),
            label = { it.label },
        ) { tf ->
            tfMin = tf.minutes
            selectedStrategy = null
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TogglePill(
                label = "Indicators · ${plots.size}${if (explicitIds == null) " auto" else ""}",
                on = true,
            ) { pickingPlots = true }
            TogglePill("Journal", showJournal) { showJournal = !showJournal }
            TogglePill("Alerts", showAlerts) { showAlerts = !showAlerts }
            // one pill per indicator that is on: tap it to take that indicator off the chart
            plots.forEach { p ->
                TogglePill(Plots.spec(p.id)?.label ?: p.label, true) {
                    setPlots(activeIds.filter { it != p.id })
                }
            }
        }

        if (pickingPlots) PlotPickerDialog(
            on = activeIds.toSet(),
            auto = explicitIds == null,
            suggested = suggestedIds,
            setupName = chosen?.strategy?.name,
            onAuto = { plotCsv = AUTO_PLOTS },
            onToggle = { id -> setPlots(if (id in activeIds) activeIds.filter { it != id } else activeIds + id) },
            onAll = { setPlots(Plots.catalogue.map { it.id }) },
            onDefaults = { setPlots(Plots.defaultIds) },
            onNone = { setPlots(emptyList()) },
            onDismiss = { pickingPlots = false },
        )

        // ---------- the chart ----------
        val s = series
        when {
            error != null -> SectionCard("Couldn't load candles", accent = DangerRed) {
                Text(error!!, fontSize = 13.sp)
                TextButton(onClick = { reload++ }) { Text("Try again") }
            }
            s == null || s.candles.isEmpty() -> Row(
                Modifier.fillMaxWidth().height(320.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading ${symbol} ${Timeframe.of(tfMin).label} candles…", fontSize = 13.sp)
            }
            else -> {
                val candles = s.candles
                PriceChart(
                    candles = candles,
                    plots = plots,
                    levels = levelSet,
                    digits = digits,
                    showJournal = showJournal,
                    showAlerts = showAlerts,
                    events = if (showJournal) events else emptyList(),
                    alertLines = if (showAlerts) alertLines else emptyList(),
                    visible = visible,
                    offset = offset,
                    onZoom = { visible = it; offset = offset.coerceAtMost(max(0, candles.size - it)) },
                    onPan = { offset = (offset + it).coerceIn(0, max(0, candles.size - visible)) },
                    onLongPress = { price -> draft = AlertDraft(price, levelSet) },
                )
                Text(
                    "Pinch to zoom · drag to pan · tap for the numbers · hold to set an alert at that price",
                    fontSize = 10.sp,
                    color = TextMid,
                )
            }
        }

        // ---------- why this setup ----------
        chosen?.let { c ->
            SectionCard(
                title = "${c.strategy.name} · ${c.direction.label.lowercase()} · ${c.strategy.entryTf.first().label}",
                accent = if (c.evidence == Evidence.VALIDATED) OkGreen else WarnAmber,
            ) {
                val why = c.whyNow.ifEmpty { c.whyNot }
                if (why.isEmpty()) {
                    Text("No live reading for this setup right now.", fontSize = 12.sp, color = TextMid)
                } else {
                    why.take(3).forEach { Text("· $it", fontSize = 12.sp, color = TextMid) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Evidence: ${c.evidence.label}", fontSize = 11.sp, color = TextMid)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onSetAlert(strategyAlertRule(symbol, c.strategy, c.direction))
                    }) { Text("Alert me on this setup") }
                }
                if (levelSet != null) {
                    Text(
                        "Entry ${px(levelSet.entry, digits)} · stop ${px(levelSet.stop, digits)} · " +
                            "target ${px(levelSet.target, digits)} (${"%.1f".format(levelSet.targetR)}R)",
                        fontSize = 11.sp,
                        color = TextMid,
                        style = MonoNumber,
                    )
                    TextButton(onClick = {
                        onPlan(
                            PlanSeed(
                                symbol = symbol,
                                tfMin = c.strategy.entryTf.first().minutes,
                                buy = c.direction == com.kashmoni.radar.core.strategy.Direction.LONG,
                                entry = levelSet.entry,
                                stop = levelSet.stop,
                                targetR = levelSet.targetR,
                            )
                        )
                    }) { Text("Size it in Plan") }
                }
            }
        }

        // ---------- the matrix ----------
        when (val d = decide) {
            is DecideState.Loading -> Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(d.step, fontSize = 12.sp, color = TextMid)
            }
            is DecideState.Failed -> SectionCard("Every strategy on $symbol", accent = WarnAmber) {
                Text(d.message, fontSize = 12.sp, color = TextMid)
            }
            is DecideState.Done -> {
                val rows = d.ranked
                SectionCard(title = "Every strategy on $symbol (${rows.size})") {
                    Text(
                        "Ranked on this market's own candles, costs included. Tap a row to draw its levels.",
                        fontSize = 11.sp,
                        color = TextMid,
                    )
                }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(rows, key = { it.strategy.id + it.direction.name }) { c ->
                        MatrixRow(
                            c = c,
                            selected = c.strategy.id == (chosen?.strategy?.id) && c.direction == chosen?.direction,
                            onClick = { selectedStrategy = c.strategy.id },
                        )
                    }
                }
            }
            DecideState.Idle -> Spacer(Modifier.height(8.dp))
        }
    }

    draft?.let { d ->
        AlertDraftDialog(
            draft = d,
            symbol = symbol,
            tfMin = tfMin,
            digits = digits,
            onDismiss = { draft = null },
            onAlert = { rule ->
                // Same path as everywhere else: the alert builder opens with the price already in it,
                // so you can add a condition or a grade before saving.
                draft = null
                onSetAlert(rule)
            },
            onPlan = { seed ->
                draft = null
                onPlan(seed)
            },
        )
    }
}

// =================================================================================================
// the matrix
// =================================================================================================

@Composable
private fun MatrixRow(c: Candidate, selected: Boolean, onClick: () -> Unit) {
    val (verdict, colour) = verdictOf(c)
    val cUp = OkGreen
    val cDn = DangerRed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Subtle else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.strategy.name, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.direction.label, fontSize = 11.sp, color = if (c.direction == com.kashmoni.radar.core.strategy.Direction.LONG) OkGreen else DangerRed)
                Spacer(Modifier.width(6.dp))
                Text(c.strategy.entryTf.first().label, fontSize = 10.sp, color = TextMid)
                Spacer(Modifier.width(6.dp))
                Text("score ${c.score}", fontSize = 10.sp, color = TextMid)
            }
        }
        c.backtest?.curve?.takeIf { it.size > 1 }?.let { curve ->
            val up = curve.last() >= 0.0
            Canvas(Modifier.width(56.dp).height(20.dp)) {
                val lo = curve.minOrNull() ?: 0.0
                val hi = curve.maxOrNull() ?: 1.0
                val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0
                val step = size.width / (curve.size - 1).coerceAtLeast(1)
                var prev = Offset(0f, ((hi - curve[0]) / span * size.height).toFloat())
                for (i in 1 until curve.size) {
                    val p = Offset(i * step, ((hi - curve[i]) / span * size.height).toFloat())
                    drawLine(if (up) cUp else cDn, prev, p, strokeWidth = 1.5f, cap = StrokeCap.Round)
                    prev = p
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        Pill(verdict, colour)
    }
}

@Composable
private fun verdictOf(c: Candidate): Pair<String, Color> = when {
    c.evidence != Evidence.VALIDATED -> c.evidence.label to when (c.evidence) {
        Evidence.NEGATIVE -> DangerRed
        Evidence.UNKNOWN -> TextMid
        else -> WarnAmber
    }
    c.backtest?.signalNow == true -> "fit now" to OkGreen
    else -> "validated" to SignalTeal
}

// =================================================================================================
// the candles
// =================================================================================================

private data class AlertDraft(val price: Double, val fromStrategy: LevelSet?)

/** v2.4 — the value [ChartScreen]'s indicator list holds when the chart follows the selected setup. */
private const val AUTO_PLOTS = "auto"


/**
 * The one price window every part of the pane shares: grid, candles, indicator lines, the strategy
 * levels, the crosshair and the long-press all read the same [low, high], so a finger can never
 * land on a price the candles are not showing.
 *
 * The window is built from the candles on screen (plus the visible EMA/Donchian edges), and a level
 * or alert line is only allowed to widen it when it sits close by — a stop 40% away would otherwise
 * squash the bars into a line. Lines further out still get their price printed in the side pane.
 */
private fun priceRange(
    candles: List<Candle>,
    start: Int,
    end: Int,
    overlays: List<Plot>,
    levels: LevelSet?,
    alertLines: List<Pair<Double, String>>,
): Pair<Double, Double> {
    var lo = Double.MAX_VALUE
    var hi = -Double.MAX_VALUE
    fun add(v: Double) {
        if (v.isFinite() && v > 0.0) {
            if (v < lo) lo = v
            if (v > hi) hi = v
        }
    }

    for (i in start until end) {
        val c = candles.getOrNull(i) ?: continue
        add(c.low)
        add(c.high)
        for (p in overlays) for (line in p.lines) add(line.values.getOrElse(i) { Double.NaN })
    }
    if (lo > hi) return 0.0 to 1.0

    // How far outside the bars a line may sit before it is dropped from the window.
    val slack = (hi - lo) * 0.45
    fun addNear(v: Double) {
        if (v.isFinite() && v > 0.0 && v >= lo - slack && v <= hi + slack) add(v)
    }
    levels?.let {
        addNear(it.stop)
        addNear(it.target)
        addNear(it.entry)
    }
    if (lo > hi) return 0.0 to 1.0
    if (alertLines.isNotEmpty()) alertLines.forEach { addNear(it.first) }
    if (lo > hi) return 0.0 to 1.0

    val pad = ((hi - lo) * 0.06).takeIf { it > 0.0 } ?: (hi * 0.001)
    return (lo - pad) to (hi + pad)
}

@Composable
private fun PriceChart(
    candles: List<Candle>,
    plots: List<Plot>,
    levels: LevelSet?,
    digits: Int,
    showJournal: Boolean,
    showAlerts: Boolean,
    events: List<FireEvent>,
    alertLines: List<Pair<Double, String>>,
    visible: Int,
    offset: Int,
    onZoom: (Int) -> Unit,
    onPan: (Int) -> Unit,
    onLongPress: (Double) -> Unit,
) {
    // Colours are @Composable properties, so they must be read here in the composable body —
    // the Canvas draw lambda and the gesture lambdas cannot call them.
    val cUp = OkGreen
    val cDn = DangerRed
    val cGold = RadarGold
    val cTeal = SignalTeal
    val cWarn = WarnAmber
    val cMid = TextMid
    val cSub = Subtle
    val cHair = Hairline
    // One colour per PlotColour slot, so an indicator keeps the same ink wherever it is drawn.
    val ink = listOf(cGold, cTeal, cWarn, cUp, cDn, Color(0xFF6FA8DC), cMid, Color(0xFFE6E6E6))
    val tm = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 9.sp, color = cMid)
    val levelStyle = TextStyle(fontSize = 8.sp, color = cMid.copy(alpha = 0.8f))
    var cross by remember { mutableStateOf<Int?>(null) }

    // v2.4 — the pane is drawn from the plot registry: price overlays on the candles, everything else
    // in its own band underneath, so ANY combination of indicators the conditions can read is drawable.
    val pricePlots = remember(plots) { plots.filter { it.pane == PlotPane.PRICE } }
    val lowerPlots = remember(plots) { plots.filter { it.pane != PlotPane.PRICE } }
    val panes = remember(lowerPlots) {
        buildList {
            for (p in listOf(PlotPane.VOLUME, PlotPane.ATR, PlotPane.OSC, PlotPane.MACD, PlotPane.TREND)) {
                if (lowerPlots.any { it.pane == p }) add(p)
            }
        }
    }

    val n = candles.size
    val shown = visible.coerceIn(10, max(10, n))
    val end = (n - offset).coerceIn(1, n)
    val start = (end - shown).coerceAtLeast(0)
    val window = end - start
    // One price window shared by the drawing and the gestures, so a long-press lands on the same
    // price the candles show under the finger.
    val range = remember(candles, start, end, pricePlots, levels, alertLines) {
        priceRange(candles, start, end, pricePlots, levels, alertLines)
    }
    // The one price window the whole pane shares (grid, lines, candles, crosshair, long-press).
    val lo = range.first
    val hi = range.second
    val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cSub)

            .pointerInput(listOf(start, end, shown, range)) {
                detectTapGestures(
                    onTap = { off ->
                        val chartW = size.width - 54.dp.toPx()
                        val barW = chartW / shown.toFloat()
                        cross = if (off.x in 0f..chartW && barW > 0f) {
                            (start + (off.x / barW).toInt()).coerceIn(start, (end - 1).coerceAtLeast(start))
                        } else null
                    },
                    onLongPress = { off ->
                        val chartW = size.width - 54.dp.toPx()
                        val priceH = paneSplit(size.height.toFloat(), panes.size, 8.dp.toPx(), 58.dp.toPx(), 26.dp.toPx()).first
                        if (off.x in 0f..chartW && off.y in 0f..priceH) {
                            val y = (off.y / priceH).coerceIn(0f, 1f)
                            onLongPress(hi - span * y)
                        }
                    },
                )
            }
            .pointerInput(listOf(start, end, shown)) {
                var acc = 0f
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) onZoom((shown / zoom).roundToInt())
                    acc += pan.x
                    val barPx = size.width / shown.toFloat()
                    if (barPx > 1f) {
                        val move = (acc / barPx).toInt()
                        if (move != 0) {
                            acc -= move * barPx
                            onPan(move)
                        }
                    }
                }
            },
    ) {
        val padRight = 54.dp.toPx()
        val gap = 8.dp.toPx()
        val split = paneSplit(size.height, panes.size, gap, 58.dp.toPx(), 26.dp.toPx())
        val priceH = split.first
        val paneH = split.second
        val chartW = size.width - padRight
        val shadeH = 3.dp.toPx()


        // Lambdas, not local functions: the draw scope is not a place Kotlin lets you declare
        // named functions in every compiler version, and these are two lines each.
        val yOf = { p: Double -> ((hi - p) / span * priceH).toFloat() }
        val xOf = { i: Int -> ((i - start) + 0.5f) * (chartW / window) }
        val paneTop = { k: Int -> priceH + gap + k * (paneH + gap) }

        // ---- grid + price labels ----
        for (g in 0..3) {
            val p = hi - span * (g / 3.0)
            val y = yOf(p)
            drawLine(cHair, Offset(0f, y), Offset(chartW, y), strokeWidth = 1f)
            drawText(
                textMeasurer = tm,
                text = px(p, digits),
                topLeft = Offset(chartW + 4.dp.toPx(), (y - 5.dp.toPx()).coerceAtLeast(0f)),
                style = labelStyle,
            )
        }

        // ---- one band per lower pane that is actually on: volume, then the oscillators ----
        panes.forEachIndexed { k, pid ->
            val top = paneTop(k)
            drawLine(cHair, Offset(0f, top - gap / 2), Offset(chartW, top - gap / 2), strokeWidth = 1f)

            if (pid == PlotPane.VOLUME) {
                var maxVol = 0.0
                for (i in start until end) maxVol = max(maxVol, candles[i].volume)
                if (maxVol > 0.0) {
                    val bw = (chartW / window) * 0.6f
                    for (i in start until end) {
                        val c = candles[i]
                        val h = (c.volume / maxVol * paneH).toFloat()
                        drawRect(
                            color = (if (c.isBullish) cUp else cDn).copy(alpha = 0.45f),
                            topLeft = Offset(xOf(i) - bw / 2, top + paneH - h),
                            size = Size(bw, h),
                        )
                    }
                }
            }

            val inPane = lowerPlots.filter { it.pane == pid }
            if (inPane.isEmpty()) return@forEachIndexed
            val (plo, phi) = paneRange(inPane, start, end, pid)
            val pspan = (phi - plo).takeIf { it > 0.0 } ?: 1.0
            val pyOf = { v: Double -> (top + paneH - (v - plo) / pspan * paneH).toFloat() }
            inPane.forEach { p -> drawPlotInBand(p, top, paneH, start, end, xOf, pyOf, ink, null, tm, levelStyle) }

            // the numbers, so "all indicators visible" also means readable
            var ly = top + 1.dp.toPx()
            inPane.forEach { p ->
                drawText(
                    textMeasurer = tm,
                    text = legendOf(p, end - 1, ::num2),
                    topLeft = Offset(2.dp.toPx(), ly),
                    style = TextStyle(fontSize = 8.sp, color = ink[inkSlot(p)]),
                )
                ly += 10.dp.toPx()
            }
        }

        // ---- overlay legend on the price pane (max six, bottom-left, above the shading) ----
        val legend = pricePlots.take(6)
        legend.forEachIndexed { k, p ->
            val y = (priceH - shadeH - (legend.size - k) * 11.dp.toPx()).coerceAtLeast(0f)
            drawText(
                textMeasurer = tm,
                text = legendOf(p, end - 1) { v -> px(v, digits) },
                topLeft = Offset(2.dp.toPx(), y),
                style = TextStyle(fontSize = 8.5.sp, color = ink[inkSlot(p)]),
            )
        }

        // ---- candles ----
        val bodyW = ((chartW / window) * 0.62f).coerceAtLeast(1f)
        for (i in start until end) {
            val c = candles[i]
            val x = xOf(i)
            val colour = if (c.isBullish) cUp else cDn
            drawLine(colour.copy(alpha = 0.8f), Offset(x, yOf(c.high)), Offset(x, yOf(c.low)), strokeWidth = 1f)
            val yo = yOf(c.open)
            val yc = yOf(c.close)
            val top = min(yo, yc)
            val h = max(1.5f, kotlin.math.abs(yc - yo))
            drawRect(colour, topLeft = Offset(x - bodyW / 2, top), size = Size(bodyW, h))
        }

        // ---- every price overlay that is switched on, straight from the plot registry ----
        pricePlots.forEach { p ->
            drawPlotInBand(p, 0f, priceH, start, end, xOf, yOf, ink, candles, tm, levelStyle)
        }

        // ---- strategy levels ----
        levels?.let { ls ->
            val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
            listOf(
                Triple(ls.entry, "entry", cGold),
                Triple(ls.stop, "stop", cDn),
                Triple(ls.target, "target", cUp),
            ).forEach { (price, name, colour) ->
                if (price <= lo || price >= hi) return@forEach
                val y = yOf(price)
                drawLine(colour, Offset(0f, y), Offset(chartW, y), strokeWidth = 1.3f, pathEffect = dash)
                drawText(
                    textMeasurer = tm,
                    text = "$name ${px(price, digits)}",
                    topLeft = Offset(2.dp.toPx(), (y + 2.dp.toPx()).coerceAtMost(priceH - 12.dp.toPx())),
                    style = TextStyle(fontSize = 9.sp, color = colour),
                )
            }
        }

        // ---- pending alert lines ----
        alertLines.forEach { (price, name) ->
            if (price <= lo || price >= hi) return@forEach
            val y = yOf(price)
            drawLine(cMid, Offset(0f, y), Offset(chartW, y), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)))
            drawText(
                textMeasurer = tm,
                text = name.take(22),
                topLeft = Offset(chartW - 90.dp.toPx(), (y - 10.dp.toPx()).coerceAtLeast(0f)),
                style = TextStyle(fontSize = 8.sp, color = cMid),
            )
        }

        // ---- journal arrows ----
        if (showJournal) {
            val byBar = events.groupBy { it.barTime }
            for (i in start until end) {
                val list = byBar[candles[i].timeSec].orEmpty()
                for (e in list) {
                    val buy = e.direction == AlertDirection.BUY
                    val colour = when {
                        e.taken == false -> cMid
                        (e.outcomeR ?: 0.0) > 0.0 -> cUp
                        (e.outcomeR ?: 0.0) < 0.0 -> cDn
                        else -> cGold
                    }
                    val y = yOf(if (buy) candles[i].low else candles[i].high)
                    val x = xOf(i)
                    val dy = if (buy) 8.dp.toPx() else -8.dp.toPx()
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(x, y + dy)
                        lineTo(x - 4.dp.toPx(), y + dy + (if (buy) 6.dp.toPx() else -6.dp.toPx()))
                        lineTo(x + 4.dp.toPx(), y + dy + (if (buy) 6.dp.toPx() else -6.dp.toPx()))
                        close()
                    }
                    drawPath(path, colour.copy(alpha = 0.85f))
                }
            }
        }

        // ---- crosshair ----
        val ci = cross?.coerceIn(start, end - 1)
        if (ci != null) {
            val x = xOf(ci)
            val c = candles[ci]
            drawLine(cMid.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            val prevClose = candles.getOrNull(ci - 1)?.close ?: c.open
            val chg = if (prevClose != 0.0) (c.close - prevClose) / prevClose * 100.0 else 0.0
            val lines = ArrayList<String>()
            lines.add("${formatClock(c.timeSec)}  O ${px(c.open, digits)}  H ${px(c.high, digits)}")
            lines.add("L ${px(c.low, digits)}  C ${px(c.close, digits)}  ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%")
            // every indicator on the chart reads out at this bar - price overlays first, then the panes
            for (p in pricePlots) {
                if (lines.size >= 9) break
                val line = p.lines.firstOrNull() ?: continue
                val v = line.values.getOrNull(ci)?.takeIf { Series.defined(it) } ?: continue
                lines.add("${p.label}  ${px(v, digits)}")
            }
            for (p in lowerPlots) {
                if (lines.size >= 13) break
                val line = p.lines.firstOrNull() ?: continue
                val v = line.values.getOrNull(ci)?.takeIf { Series.defined(it) } ?: continue
                lines.add("${p.label}  ${num2(v)}")
            }
            val boxH = (lines.size * 13 + 10).dp.toPx()
            drawRect(cSub.copy(alpha = 0.95f), topLeft = Offset(2.dp.toPx(), 2.dp.toPx()), size = Size(chartW * 0.98f, boxH))
            lines.forEachIndexed { i, t ->
                drawText(
                    textMeasurer = tm,
                    text = t,
                    topLeft = Offset(6.dp.toPx(), (6 + i * 13).dp.toPx()),
                    style = TextStyle(fontSize = 9.5.sp, color = if (i == 0) cMid else cMid),
                )
            }
        }
    }
}



// =================================================================================================
// v2.4 — the plot registry, drawn
// =================================================================================================

/**
 * Splits the canvas: the candles keep the top, every indicator pane gets an equal band underneath
 * (never more than [maxPane] tall, never thinner than [minPane] so the band stays readable).
 */
private fun paneSplit(height: Float, paneCount: Int, gap: Float, maxPane: Float, minPane: Float): Pair<Float, Float> {
    if (paneCount <= 0) return height to 0f
    val count = paneCount
    val byFraction = (height * 0.55f - (count - 1) * gap) / count
    val paneH = min(byFraction, maxPane).coerceAtLeast(minPane)
    val lower = count * paneH + (count - 1) * gap
    val priceH = (height - lower).coerceAtLeast(60f)
    return priceH to paneH
}

/** The value window one lower pane has to show: every line and level in it, padded. */
private fun paneRange(plots: List<Plot>, start: Int, end: Int, pane: PlotPane): Pair<Double, Double> {
    var lo = Double.MAX_VALUE
    var hi = -Double.MAX_VALUE
    fun add(v: Double) {
        if (Series.defined(v)) {
            lo = min(lo, v)
            hi = max(hi, v)
        }
    }
    for (p in plots) {
        for (line in p.lines) for (i in start until end) add(line.values.getOrElse(i) { Double.NaN })
        p.levels.forEach { add(it) }
    }
    // Oscillators and ADX/DI live on a 0–100 scale and MACD around its zero line, so a quiet market
    // cannot stretch a flat line across the whole band.
    if (pane == PlotPane.OSC || pane == PlotPane.TREND) {
        add(0.0)
        add(100.0)
    }
    if (pane == PlotPane.MACD) add(0.0)
    if (lo > hi) return 0.0 to 1.0
    if (hi - lo < 1e-9) return (lo - 0.5) to (hi + 0.5)
    val pad = (hi - lo) * 0.10
    return (lo - pad) to (hi + pad)
}

/** The colour an indicator keeps everywhere: its first line's [PlotColour] slot. */
private fun inkSlot(p: Plot): Int = p.lines.firstOrNull()?.colour ?: PlotColour.GOLD

/** The pane legend: label, latest value and the plot's plain-English note. */
private fun legendOf(p: Plot, at: Int, fmt: (Double) -> String): String {
    val v = p.lines.firstOrNull()?.values?.getOrNull(at)?.takeIf { Series.defined(it) }
    val head = if (v != null) "${p.label}  ${fmt(v)}" else p.label
    return if (p.note.isNullOrBlank()) head else "$head  ${p.note}"
}

/** A short number for oscillator panes (MACD/ATR values are not prices and don't want 5 decimals). */
private fun num2(v: Double): String = when {
    !v.isFinite() -> "—"
    kotlin.math.abs(v) >= 1000.0 -> "%,.0f".format(v)
    kotlin.math.abs(v) >= 10.0 -> "%.1f".format(v)
    else -> "%.2f".format(v)
}

/**
 * Draws one plot inside one band. [bars] is non-null only for price overlays: there a trigger mark
 * sits at the candle's low (bullish) or high (bearish) — where the condition actually fires — instead
 * of at a line value. Shading goes in a thin strip at the bottom of the band, levels as dashed
 * hairlines, and every plot keeps its own ink from [ink].
 */
private fun DrawScope.drawPlotInBand(
    plot: Plot,
    top: Float,
    band: Float,
    start: Int,
    end: Int,
    xOf: (Int) -> Float,
    yOf: (Double) -> Float,
    ink: List<Color>,
    bars: List<Candle>?,
    tm: TextMeasurer,
    levelStyle: TextStyle,
) {
    val alpha = if (bars == null) 0.95f else 0.85f

    // ---- shading (sessions, trend direction, squeeze, higher-timeframe bias) ----
    plot.shade?.let { shade ->
        val stripH = 3.dp.toPx()
        val bw = (xOf(2) - xOf(1)).coerceAtLeast(1f)
        for (i in start until end) {
            val colour = when (shade.getOrElse(i) { PlotShade.NONE }) {
                PlotShade.UP -> ink[PlotColour.GREEN]
                PlotShade.DOWN -> ink[PlotColour.RED]
                PlotShade.NEUTRAL -> ink[PlotColour.AMBER]
                else -> null
            } ?: continue
            drawRect(
                colour.copy(alpha = 0.55f),
                topLeft = Offset(xOf(i) - bw / 2, top + band - stripH),
                size = Size(bw, stripH),
            )
        }
    }

    // ---- the envelope first (Bollinger/Keltner fills), then the lines on top of it ----
    if (plot.band && plot.lines.size >= 2) {
        val a = plot.lines.first()
        val b = plot.lines.last()
        val path = Path()
        var any = false
        for (i in start until end) {
            val va = a.values.getOrElse(i) { Double.NaN }
            val vb = b.values.getOrElse(i) { Double.NaN }
            if (!Series.defined(va) || !Series.defined(vb)) continue
            val x = xOf(i)
            if (any) path.lineTo(x, yOf(va)) else path.moveTo(x, yOf(va))
            any = true
        }
        if (any) {
            for (i in end - 1 downTo start) {
                val vb = b.values.getOrElse(i) { Double.NaN }
                if (!Series.defined(vb)) continue
                path.lineTo(xOf(i), yOf(vb))
            }
            path.close()
            drawPath(path, ink[a.colour].copy(alpha = 0.10f))
        }
    }
    plot.lines.forEach { line -> drawSeries(line, xOf, yOf, start, end, ink[line.colour].copy(alpha = alpha)) }

    // ---- levels (RSI 30/70, a volatility ratio, ...) ----
    plot.levels.forEach { level ->
        val y = yOf(level)
        if (y.isFinite() && y >= top - band && y <= top + band * 2) {
            drawLine(
                ink[inkSlot(plot)].copy(alpha = 0.25f),
                Offset(0f, y),
                Offset(xOf(end - 1), y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)),
            )
            drawText(
                textMeasurer = tm,
                text = num2(level),
                topLeft = Offset(2.dp.toPx(), (y - 9.dp.toPx()).coerceAtLeast(top)),
                style = levelStyle,
            )
        }
    }

    // ---- the trigger marks: the bar the condition would have fired on ----
    val primary = plot.lines.firstOrNull()
    val dot = 2.dp.toPx()
    fun mark(arr: BooleanArray?, up: Boolean) {
        if (arr == null) return
        for (i in start until end) {
            if (!arr.getOrElse(i) { false }) continue
            val x = xOf(i)
            val y = if (bars != null) {
                val c = bars.getOrNull(i) ?: continue
                val offset = if (up) 8.dp.toPx() else -8.dp.toPx()
                (yOf(if (up) c.low else c.high) + offset).coerceIn(top, top + band)
            } else {
                val v = primary?.values?.getOrElse(i) { Double.NaN } ?: Double.NaN
                if (!Series.defined(v)) continue
                yOf(v)
            }
            drawCircle(ink[if (up) PlotColour.GREEN else PlotColour.RED].copy(alpha = 0.9f), dot, Offset(x, y))
        }
    }
    mark(plot.marks, true)
    mark(plot.marksDown, false)
}

/** One polyline (or histogram/step line) of a plot, over the visible bars. */
private fun DrawScope.drawSeries(
    line: PlotLine,
    xOf: (Int) -> Float,
    yOf: (Double) -> Float,
    start: Int,
    end: Int,
    colour: Color,
) {
    val width = 1.5f
    when (line.style) {
        LineStyle.BARS -> {
            val y0 = yOf(0.0)
            val bw = ((xOf(2) - xOf(1)) * 0.55f).coerceAtLeast(1f)
            for (i in start until end) {
                val v = line.values.getOrElse(i) { Double.NaN }
                if (!Series.defined(v)) continue
                val y = yOf(v)
                drawRect(
                    colour.copy(alpha = 0.65f),
                    topLeft = Offset(xOf(i) - bw / 2, min(y, y0)),
                    size = Size(bw, max(1f, kotlin.math.abs(y - y0))),
                )
            }
        }
        LineStyle.STEP -> {
            var prev: Offset? = null
            for (i in start until end) {
                val v = line.values.getOrElse(i) { Double.NaN }
                if (!Series.defined(v)) {
                    prev = null
                    continue
                }
                val p = Offset(xOf(i), yOf(v))
                prev?.let { q ->
                    drawLine(colour.copy(alpha = 0.6f), q, Offset(p.x, q.y), strokeWidth = width)
                    drawLine(colour.copy(alpha = 0.6f), Offset(p.x, q.y), p, strokeWidth = width)
                }
                prev = p
            }
        }
        LineStyle.DASHED, LineStyle.SOLID -> {
            val effect = if (line.style == LineStyle.DASHED) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null
            var prev: Offset? = null
            for (i in start until end) {
                val v = line.values.getOrElse(i) { Double.NaN }
                if (!Series.defined(v)) {
                    prev = null
                    continue
                }
                val p = Offset(xOf(i), yOf(v))
                prev?.let { drawLine(colour, it, p, strokeWidth = width, pathEffect = effect) }
                prev = p
            }
        }
    }
}

// =================================================================================================
// the alert dialog
// =================================================================================================

@Composable
private fun AlertDraftDialog(
    draft: AlertDraft,
    symbol: String,
    tfMin: Int,
    digits: Int,
    onDismiss: () -> Unit,
    onAlert: (AlertRule) -> Unit,
    onPlan: (PlanSeed) -> Unit,
) {
    var buy by remember(draft) { mutableStateOf(true) }
    val price = draft.price
    val ls = draft.fromStrategy
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alert at ${px(price, digits)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tell me when $symbol crosses this price on ${Timeframe.of(tfMin).label}.", fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TogglePill("Above", buy) { buy = true }
                    TogglePill("Below", !buy) { buy = false }
                }
                if (ls != null) {
                    val risk = kotlin.math.abs(ls.entry - ls.stop)
                    val r = if (risk > 0) kotlin.math.abs(price - ls.entry) / risk else 0.0
                    Text(
                        "From here the setup's stop is ${px(ls.stop, digits)} and its target " +
                            "${px(ls.target, digits)} — this price sits ${"%.2f".format(r)}R from the strategy's entry.",
                        fontSize = 12.sp,
                        color = TextMid,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val rule = newAlert(symbol, tfMin).copy(
                    name = "$symbol ${if (buy) "above" else "below"} ${px(price, digits)}",
                    conditions = listOf(Condition.PriceCross(price, if (buy) Cross.ABOVE else Cross.BELOW)),
                    direction = if (buy) AlertDirection.BUY else AlertDirection.SELL,
                    repeat = false,
                )
                onAlert(rule)
            }) { Text("Create alert") }
        },
        dismissButton = {
            Row {
                if (ls != null) {
                    TextButton(onClick = {
                        onPlan(
                            PlanSeed(
                                symbol = symbol,
                                tfMin = tfMin,
                                buy = price < ls.entry,
                                entry = price,
                                stop = ls.stop,
                                targetR = ls.targetR,
                            )
                        )
                    }) { Text("Plan") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

// =================================================================================================
// v2.4 — the indicator picker
// =================================================================================================

/**
 * Every indicator the app's conditions can read, in the groups the registry puts them in. "Auto"
 * follows the selected setup (defaults + the conditions it reads); ticking anything switches to a
 * hand-picked list, and the chart then draws exactly that — nothing more, nothing less.
 */
@Composable
private fun PlotPickerDialog(
    on: Set<String>,
    auto: Boolean,
    suggested: Set<String>,
    setupName: String?,
    onAuto: () -> Unit,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onDefaults: () -> Unit,
    onNone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = remember { Plots.catalogue.groupBy { it.group }.toList() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Indicators", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable { onAuto() }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = auto, onCheckedChange = { onAuto() })
                    Column(Modifier.weight(1f)) {
                        Text("Auto — follow the setup", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (setupName != null) "$setupName: its conditions plus the defaults"
                            else "the defaults, plus the conditions of whatever you select",
                            style = MaterialTheme.typography.labelSmall,
                            color = Subtle,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDefaults) { Text("Defaults") }
                    TextButton(onClick = onAll) { Text("Everything") }
                    TextButton(onClick = { onNone() }) { Text("None") }
                }
                groups.forEach { (group, specs) ->
                    Text(
                        group.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarGold,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                    specs.forEach { spec ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggle(spec.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = spec.id in on, onCheckedChange = { onToggle(spec.id) })
                            Column(Modifier.weight(1f)) {
                                Text(spec.label, style = MaterialTheme.typography.bodySmall)
                            }
                            if (spec.id in suggested) Text(
                                "in this setup",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalTeal,
                            )
                        }
                    }
                }
                // whatever the selected setup reads that is not one of the listed presets (an RSI 21,
                // a Donchian 34 …) — those are exactly the ones "show me what this setup looks at" wants
                val catalogueIds = remember(groups) { groups.flatMap { it.second }.map { it.id }.toSet() }
                val extras = (suggested - catalogueIds).sorted()
                if (extras.isNotEmpty()) {
                    Text(
                        "FROM THIS SETUP",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarGold,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                    extras.forEach { id ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggle(id) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = id in on, onCheckedChange = { onToggle(id) })
                            Text(Plots.spec(id)?.label ?: id, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

// =================================================================================================
// helpers
// =================================================================================================

@Composable
private fun TogglePill(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) RadarGold.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 11.sp, color = if (on) RadarGold else TextMid)
    }
}

@Composable
private fun MarketPicker(current: String, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val hits = remember(q) {
        if (q.isBlank()) emptyList()
        else Instruments.listed()
            .filter { it.symbol.contains(q, true) || it.label.contains(q, true) }
            .take(8)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            label = { Text("Search a market (now: $current)") },
            modifier = Modifier.fillMaxWidth(),
        )
        hits.forEach { ins ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPick(ins.symbol) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(ins.symbol, fontSize = 13.sp)
                Spacer(Modifier.width(8.dp))
                Text(ins.label, fontSize = 11.sp, color = TextMid)
            }
        }
    }
}

private fun px(v: Double, digits: Int): String =
    if (v.isNaN() || v.isInfinite()) "—" else String.format("%,.${digits.coerceIn(0, 8)}f", v)

/** Rolling Donchian band over [period] bars, using only bars that had already closed. */
/**
 * The bars this session has already paid for, addressed by market + timeframe (v2.3.1: the market
 * used to be missing from the key, so after switching symbol the chart drew the previous market's
 * candles and the levels of a strategy could be measured on them). At most [max] entries are kept —
 * the ones opened most recently — so wandering through markets can't grow forever.
 */
private class BarCache(private val max: Int = 8) {
    private val map = mutableStateMapOf<String, ChartBars>()
    private val order = ArrayDeque<String>()

    operator fun get(symbol: String, tfMin: Int): ChartBars? = map["$symbol|$tfMin"]

    operator fun set(symbol: String, tfMin: Int, bars: ChartBars) {
        val key = "$symbol|$tfMin"
        map[key] = bars
        order.remove(key)
        order.addLast(key)
        while (order.size > max) map.remove(order.removeFirst())
    }
}

/** The price a stored condition pins down, so a pending alert can be drawn as a line. */
private fun priceOf(c: Condition): Double? = when (c) {
    is Condition.PriceCross -> c.level
    is Condition.PriceCompare -> c.level
    is Condition.PriceTouch -> c.level
    else -> null
}
