package com.kashmoni.radar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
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
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.LevelSet
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.strategy.Candidate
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
    var showEma by rememberSaveable { mutableStateOf(true) }
    var showDonch by rememberSaveable { mutableStateOf(true) }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TogglePill("EMA200", showEma) { showEma = !showEma }
            TogglePill("Donchian 55", showDonch) { showDonch = !showDonch }
            TogglePill("Journal", showJournal) { showJournal = !showJournal }
            TogglePill("Alerts", showAlerts) { showAlerts = !showAlerts }
        }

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
                val ema = remember(candles) { MovingAverage.ema(s.series.closes, 200) }
                val donch = remember(candles) { donchian(s.series, 55) }
                val atr = remember(candles) { Atr.compute(s.series.highs, s.series.lows, s.series.closes, 14) }
                PriceChart(
                    candles = candles,
                    ema = ema,
                    donchHi = donch.first,
                    donchLo = donch.second,
                    atr = atr,
                    levels = levelSet,
                    digits = digits,
                    showEma = showEma,
                    showDonch = showDonch,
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
    ema: DoubleArray,
    donchHi: DoubleArray,
    donchLo: DoubleArray,
    showEma: Boolean,
    showDonch: Boolean,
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
        if (showEma) add(ema.getOrElse(i) { Double.NaN })
        if (showDonch) {
            add(donchHi.getOrElse(i) { Double.NaN })
            add(donchLo.getOrElse(i) { Double.NaN })
        }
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
    ema: DoubleArray,
    donchHi: DoubleArray,
    donchLo: DoubleArray,
    atr: DoubleArray,
    levels: LevelSet?,
    digits: Int,
    showEma: Boolean,
    showDonch: Boolean,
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
    val tm = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 9.sp, color = cMid)
    var cross by remember { mutableStateOf<Int?>(null) }

    val n = candles.size
    val shown = visible.coerceIn(10, max(10, n))
    val end = (n - offset).coerceIn(1, n)
    val start = (end - shown).coerceAtLeast(0)
    val window = end - start
    // One price window shared by the drawing and the gestures, so a long-press lands on the same
    // price the candles show under the finger.
    val range = remember(candles, start, end, showEma, showDonch, levels, alertLines) {
        priceRange(candles, start, end, ema, donchHi, donchLo, showEma, showDonch, levels, alertLines)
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
                        val priceH = size.height * 0.70f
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
        val priceH = size.height * 0.70f
        val volTop = priceH + 6.dp.toPx()
        val volH = size.height * 0.13f
        val atrTop = volTop + volH + 8.dp.toPx()
        val atrH = (size.height - atrTop).coerceAtLeast(10f)
        val chartW = size.width - padRight


        // Lambdas, not local functions: the draw scope is not a place Kotlin lets you declare
        // named functions in every compiler version, and these are two lines each.
        val yOf = { p: Double -> ((hi - p) / span * priceH).toFloat() }
        val xOf = { i: Int -> ((i - start) + 0.5f) * (chartW / window) }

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

        // ---- volume ----
        var maxVol = 0.0
        for (i in start until end) maxVol = max(maxVol, candles[i].volume)
        if (maxVol > 0.0) {
            val bw = (chartW / window) * 0.6f
            for (i in start until end) {
                val c = candles[i]
                val h = (c.volume / maxVol * volH).toFloat()
                drawRect(
                    color = (if (c.isBullish) cUp else cDn).copy(alpha = 0.45f),
                    topLeft = Offset(xOf(i) - bw / 2, volTop + volH - h),
                    size = Size(bw, h),
                )
            }
        }

        // ---- ATR(14) ----
        var aLo = Double.MAX_VALUE
        var aHi = -Double.MAX_VALUE
        for (i in start until end) if (Series.defined(atr[i])) { aLo = min(aLo, atr[i]); aHi = max(aHi, atr[i]) }
        if (aHi > aLo) {
            var prev: Offset? = null
            for (i in start until end) {
                if (!Series.defined(atr[i])) { prev = null; continue }
                val p = Offset(xOf(i), (atrTop + atrH - (atr[i] - aLo) / (aHi - aLo) * atrH).toFloat())
                prev?.let { drawLine(cWarn.copy(alpha = 0.7f), it, p, strokeWidth = 1.4f) }
                prev = p
            }
            drawText(
                textMeasurer = tm,
                text = "ATR ${px(atr.getOrNull(end - 1)?.takeIf { Series.defined(it) } ?: aLo, digits)}",
                topLeft = Offset(2.dp.toPx(), atrTop + 1.dp.toPx()),
                style = labelStyle,
            )
        }

        // ---- Donchian 55 (a step line: the band only moves when a bar drops out of the window) ----
        if (showDonch) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            var prevHi: Offset? = null
            var prevLo: Offset? = null
            for (i in start until end) {
                if (!Series.defined(donchHi[i])) { prevHi = null; prevLo = null; continue }
                val ph = Offset(xOf(i), yOf(donchHi[i]))
                val pl = Offset(xOf(i), yOf(donchLo[i]))
                if (prevHi != null && prevLo != null) {
                    drawLine(cTeal.copy(alpha = 0.55f), prevHi, Offset(ph.x, prevHi.y), strokeWidth = 1.2f, pathEffect = dash)
                    drawLine(cTeal.copy(alpha = 0.55f), prevHi, ph, strokeWidth = 1.2f, pathEffect = dash)
                    drawLine(cTeal.copy(alpha = 0.55f), prevLo, Offset(pl.x, prevLo.y), strokeWidth = 1.2f, pathEffect = dash)
                    drawLine(cTeal.copy(alpha = 0.55f), prevLo, pl, strokeWidth = 1.2f, pathEffect = dash)
                }
                prevHi = ph
                prevLo = pl
            }
        }

        // ---- EMA200 ----
        if (showEma) {
            var prev: Offset? = null
            for (i in start until end) {
                if (!Series.defined(ema[i])) { prev = null; continue }
                val p = Offset(xOf(i), yOf(ema[i]))
                prev?.let { drawLine(cGold.copy(alpha = 0.9f), it, p, strokeWidth = 1.6f) }
                prev = p
            }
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
            val emaV = ema.getOrNull(ci)?.takeIf { Series.defined(it) }
            val atrV = atr.getOrNull(ci)?.takeIf { Series.defined(it) }
            val lines = buildList {
                add("${formatClock(c.timeSec)}  O ${px(c.open, digits)}  H ${px(c.high, digits)}")
                add("L ${px(c.low, digits)}  C ${px(c.close, digits)}  ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%")
                if (emaV != null) {
                    val d = if (atrV != null && atrV > 0) (c.close - emaV) / atrV else 0.0
                    add("EMA200 ${px(emaV, digits)}  (${"%+.2f".format(d)}×ATR)")
                }
                if (Series.defined(donchHi.getOrElse(ci) { Double.NaN })) {
                    val upD = donchHi[ci] - c.close
                    val loD = c.close - donchLo[ci]
                    val unit = atrV ?: 0.0
                    val unitTxt = if (unit > 0) "${"%+.2f".format(upD / unit)}×ATR below top, ${"%+.2f".format(loD / unit)}×ATR above bottom" else "—"
                    add("Donchian ${px(donchLo[ci], digits)}–${px(donchHi[ci], digits)}  $unitTxt")
                }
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
private fun donchian(s: CandleSeries, period: Int): Pair<DoubleArray, DoubleArray> {
    val hi = DoubleArray(s.size) { Double.NaN }
    val lo = DoubleArray(s.size) { Double.NaN }
    for (i in s.size - 1 downTo period) {
        var h = -Double.MAX_VALUE
        var l = Double.MAX_VALUE
        for (j in i - period until i) {
            if (s.highs[j] > h) h = s.highs[j]
            if (s.lows[j] < l) l = s.lows[j]
        }
        hi[i] = h
        lo[i] = l
    }
    return hi to lo
}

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
