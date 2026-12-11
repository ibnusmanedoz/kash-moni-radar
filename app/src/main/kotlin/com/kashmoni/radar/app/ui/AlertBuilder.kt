package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Band
import com.kashmoni.radar.core.alert.Compare
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.TargetMode
import com.kashmoni.radar.core.alert.TrendMode
import com.kashmoni.radar.core.alert.EntryTrigger
import com.kashmoni.radar.core.alert.ZoneType
import com.kashmoni.radar.core.alert.TrendZoneEntry
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.Grade
import com.kashmoni.radar.core.alert.Grader
import com.kashmoni.radar.core.alert.MaKind
import com.kashmoni.radar.core.alert.Match
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.alert.Snapshot
import com.kashmoni.radar.core.alert.StochLine
import com.kashmoni.radar.core.alert.TfCondition
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.TrendTag
import com.kashmoni.radar.core.strategy.VolTag
import kotlinx.coroutines.launch
import java.util.UUID

fun newAlert(symbol: String = "BTCUSDT", timeframeMin: Int = 15): AlertRule = AlertRule(
    id = UUID.randomUUID().toString(),
    name = "",
    symbol = symbol,
    timeframeMin = timeframeMin,
    conditions = emptyList(),
    createdAt = System.currentTimeMillis() / 1000,
)

/** Result of "Test now". */
private sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Done(val fired: Boolean, val checks: List<Pair<String, Boolean>>, val snap: Snapshot?, val bar: Long, val grade: Grader.Result?) : TestState
    data class Failed(val message: String) : TestState
}

/** Which condition list a dialog is working on. [tfMin] is only used for a confirmation. */
private enum class Slot { STEP1, STEP2, CONFIRM }

/** Adding a condition to one of the rule's three lists. */
private data class AddTarget(val slot: Slot, val tfMin: Int = 0)

/** Editing the condition at [index] inside [slot]'s list. */
private data class EditTarget(val slot: Slot, val index: Int, val condition: Condition)

@Composable
fun AlertBuilderScreen(initial: AlertRule, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rule by remember { mutableStateOf(initial) }
    var pickSymbol by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<AddTarget?>(null) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var newConfirmTf by remember { mutableStateOf<Int?>(null) }
    var test by remember { mutableStateOf<TestState>(TestState.Idle) }
    var lastPrice by remember { mutableStateOf<Double?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val isNew = Radar.alerts.get(initial.id) == null
    var priceError by remember { mutableStateOf<String?>(null) }

    // Load the live price whenever the symbol or timeframe changes; price conditions start from it.
    LaunchedEffect(rule.symbol, rule.timeframeMin) {
        val inst = Instruments.resolve(rule.symbol)
        lastPrice = null
        priceError = null
        if (inst != null) {
            try {
                lastPrice = Radar.market.candles(inst, rule.timeframeMin, limit = 60, maxAgeSec = 30).last()?.close
            } catch (e: Exception) {
                priceError = e.message ?: "price unavailable"
            }
        }
    }

    fun runTest() {
        val inst = Instruments.resolve(rule.symbol)
        if (inst == null) { test = TestState.Failed("Unknown symbol ${rule.symbol}"); return }
        test = TestState.Running
        scope.launch {
            test = try {
                val series = Radar.market.candles(inst, rule.timeframeMin, limit = 300)
                val now = System.currentTimeMillis() / 1000
                lastPrice = series.last()?.close
                // Confirmations — and the grade's higher timeframe — need those candles too, exactly like the engine.
                val others = HashMap<Int, CandleSeries>()
                for (tf2 in rule.confirm.map { it.timeframeMin }.distinct()) {
                    val extra = runCatching { Radar.market.candles(inst, tf2, limit = 120, maxAgeSec = 120) }.getOrNull() ?: continue
                    others[tf2] = extra
                }
                val out = AlertEvaluator.check(rule, series, now, others)
                val closed = if (rule.trigger == Trigger.ON_CLOSE) AlertEvaluator.closedBars(series, now) else series
                if (out == null) TestState.Failed("Add at least one condition.")
                else {
                    val judged = out.series ?: closed
                    val buy = when (rule.direction) {
                        AlertDirection.BUY -> true
                        AlertDirection.SELL -> false
                        AlertDirection.NONE -> judged.last()?.isBullish ?: true
                    }
                    val htf = Grader.higherTf(rule.timeframeMin)
                        ?.let { tf2 -> runCatching { Radar.market.candles(inst, tf2, limit = 300, maxAgeSec = 300) }.getOrNull() }
                        ?.let { AlertEvaluator.closedBars(it, now) }
                    val isCrypto = inst.market == MarketClass.CRYPTO_SPOT || inst.market == MarketClass.CRYPTO_FUT
                    val btc = if (isCrypto && inst.feedSymbol != "BTCUSDT") {
                        Instruments.resolve("BTCUSDT")
                            ?.let { b -> runCatching { Radar.market.candles(b, rule.timeframeMin, limit = 120, maxAgeSec = 120) }.getOrNull() }
                    } else null
                    TestState.Done(out.fired, out.checks, Snapshot.of(closed), out.barTime, Grader.grade(judged, buy, htf, btc))
                }
            } catch (e: Exception) {
                TestState.Failed(e.message ?: "Feed unreachable")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            Text(if (isNew) "New alert" else "Edit alert", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                val inst = Instruments.resolve(rule.symbol)
                error = when {
                    inst == null -> "Pick a valid symbol."
                    rule.conditions.isEmpty() -> "Add at least one condition."
                    else -> null
                }
                if (error == null) {
                    val name = rule.name.ifBlank { "${rule.symbol} ${Timeframe.of(rule.timeframeMin).label}" }
                    // Editing what an alert watches re-arms it, so a changed alert can fire on the current bar.
                    val changed = !isNew && (rule.symbol != initial.symbol || rule.timeframeMin != initial.timeframeMin ||
                        rule.conditions != initial.conditions || rule.trigger != initial.trigger ||
                        rule.confirm != initial.confirm || rule.step2 != initial.step2)
                    val wanted = rule.copy(
                        name = name,
                        symbol = inst!!.symbol,
                        lastFiredBar = if (changed) 0 else rule.lastFiredBar,
                        fireCount = if (changed && !rule.repeat) 0 else rule.fireCount,
                    )
                    // v2.0 free plan: saved, but switched off when the free alert slots are full
                    val toSave = if (wanted.enabled && !Radar.canEnableAnother(wanted.id)) wanted.copy(enabled = false) else wanted
                    Radar.alerts.upsert(toSave)
                    Radar.addToWatchlist(toSave.symbol)
                    Radar.engine.reset()
                    if (toSave.enabled) RadarService.start(context)
                    onClose()
                }
            }) { Text("Save", color = RadarGold, fontWeight = FontWeight.SemiBold) }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            error?.let { Text(it, color = DangerRed, fontSize = 13.sp) }

            SectionCard(title = "What to watch", accent = RadarGold) {
                OutlinedTextField(
                    value = rule.name,
                    onValueChange = { rule = rule.copy(name = it) },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { pickSymbol = true }, modifier = Modifier.fillMaxWidth()) {
                    val inst = Instruments.resolve(rule.symbol)
                    Text("Symbol: ${rule.symbol}" + (inst?.let { " · ${it.label}" } ?: " (unknown)"))
                }
                when {
                    lastPrice != null -> Text("Last price ${fmtPrice(lastPrice)}", fontSize = 13.sp, color = TextMid)
                    priceError != null -> Text("Price unavailable: $priceError", fontSize = 12.sp, color = WarnAmber)
                    else -> Text("Loading price…", fontSize = 12.sp, color = TextMid)
                }
                Text("Timeframe", fontSize = 12.sp, color = TextMid)
                ChoiceChips(Timeframe.entries, Timeframe.of(rule.timeframeMin), { it.label }) {
                    rule = rule.copy(timeframeMin = it.minutes)
                }
            }

            SectionCard(title = "Conditions", accent = SignalTeal) {
                if (rule.conditions.isEmpty()) Hint("No conditions yet. Add a price level, an indicator, or both.")
                rule.conditions.forEachIndexed { index, c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (index > 0) (if (rule.match == Match.ALL) "AND  " else "OR  ") else "") + c.describe(),
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { editing = EditTarget(Slot.STEP1, index, c) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                        IconButton(onClick = { rule = rule.copy(conditions = rule.conditions.filterIndexed { i, _ -> i != index }) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = TextMid)
                        }
                    }
                }
                Button(onClick = { addTarget = AddTarget(Slot.STEP1) }) { Text("Add condition") }
                if (rule.conditions.size > 1) {
                    Text("Fire when", fontSize = 12.sp, color = TextMid)
                    ChoiceChips(Match.entries, rule.match, { it.label }) { rule = rule.copy(match = it) }
                }
            }

            SectionCard(
                title = "Two-step alert",
                accent = if (rule.step2.isEmpty()) Color.Unspecified else SignalTeal,
            ) {
                Hint(
                    "Optional. Step 1 alone never rings: the alert fires only when step 2 happens within the next few " +
                        "bars. Use it for a breakout that must be confirmed, or a level plus a candle pattern.",
                )
                if (rule.step2.isEmpty()) {
                    OutlinedButton(onClick = { addTarget = AddTarget(Slot.STEP2) }) { Text("Add step 2") }
                } else {
                    Hint("Step 1 (rings nothing on its own): " + rule.step1Summary())
                    Text("Step 2 — needs all of these", fontSize = 12.sp, color = TextMid)
                    rule.step2.forEachIndexed { index, c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.describe(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { editing = EditTarget(Slot.STEP2, index, c) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                            IconButton(onClick = { rule = rule.copy(step2 = rule.step2.filterIndexed { i, _ -> i != index }) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = TextMid)
                            }
                        }
                    }
                    OutlinedButton(onClick = { addTarget = AddTarget(Slot.STEP2) }) { Text("Add another step-2 condition") }
                    IntField(
                        "Bars allowed after step 1 (12 bars of 5m = 1 h)",
                        rule.step2WithinBars,
                        { rule = rule.copy(step2WithinBars = it) },
                        Modifier.fillMaxWidth(),
                        min = 1,
                    )
                    TextButton(onClick = { rule = rule.copy(step2 = emptyList(), step2WithinBars = 12) }) { Text("Remove step 2") }
                }
            }

            SectionCard(
                title = "Confirm on other timeframes",
                accent = if (rule.confirm.isEmpty()) Color.Unspecified else SignalTeal,
            ) {
                Hint(
                    "Optional. Each confirmation must also be true on its own timeframe's last closed bar before the " +
                        "alert rings — e.g. a 5m entry confirmed by the 1h trend. A confirmation never fires by itself.",
                )
                rule.confirm.forEachIndexed { index, tc ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tc.describe(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { editing = EditTarget(Slot.CONFIRM, index, tc.condition) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                        IconButton(onClick = { rule = rule.copy(confirm = rule.confirm.filterIndexed { i, _ -> i != index }) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = TextMid)
                        }
                    }
                }
                OutlinedButton(onClick = { newConfirmTf = rule.timeframeMin }) { Text("Add confirmation") }
                if (rule.confirm.isNotEmpty()) {
                    Hint("Not every feed carries every timeframe. The test below shows a confirmation it can't load as missing.")
                }
            }

            SectionCard(
                title = "Signal quality & news",
                accent = if (rule.minGrade == null && !rule.newsPause) Color.Unspecified else RadarGold,
            ) {
                Hint(
                    "Radar grades every signal A / B / C by how many independent things agree with it: the " +
                        "higher-timeframe trend, a candle pattern, a strong ADX, a volume spike and strength against BTC.",
                )
                Text("Only ring from this grade up", fontSize = 12.sp, color = TextMid)
                ChoiceChips(
                    listOf<Grade?>(null, Grade.B, Grade.A),
                    rule.minGrade,
                    { g -> when (g) { null -> "Any grade"; Grade.A -> "A only"; else -> "B or better" } },
                ) { rule = rule.copy(minGrade = it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Stay silent around high-impact news")
                        Hint("Held back while a high-impact event for this symbol's currencies is inside the window set in Settings › Market.")
                    }
                    Switch(checked = rule.newsPause, onCheckedChange = { rule = rule.copy(newsPause = it) })
                }
            }

            SectionCard(title = "When to fire", accent = MaterialTheme.colorScheme.secondary) {
                Text("Direction", fontSize = 12.sp, color = TextMid)
                ChoiceChips(AlertDirection.entries, rule.direction, { it.label }) { rule = rule.copy(direction = it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ring like an alarm")
                        Hint(if (rule.ring) "Full screen, alarm sound until you press STOP." else "A normal notification.")
                    }
                    Switch(checked = rule.ring, onCheckedChange = { rule = rule.copy(ring = it) })
                }
                Text("Check", fontSize = 12.sp, color = TextMid)
                ChoiceChips(Trigger.entries, rule.trigger, { it.label }) { rule = rule.copy(trigger = it) }
                Hint(
                    if (rule.trigger == Trigger.ON_CLOSE) "Checked on the bar that just closed — like MT5's “new bar”. No repaint."
                    else "Checked every ~30 s on the forming bar. Fires sooner, at most once per bar, may repaint.",
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep alerting (repeat)", modifier = Modifier.weight(1f))
                    Switch(checked = rule.repeat, onCheckedChange = { rule = rule.copy(repeat = it) })
                }
                if (!rule.repeat) Hint("Fires once, then switches itself off. Switch it on again to re-arm.")
                IntField("Cooldown after firing (minutes, 0 = none)", rule.cooldownMin, { rule = rule.copy(cooldownMin = it) }, Modifier.fillMaxWidth(), min = 0)
            }

            SectionCard(title = "Test now", accent = OkGreen) {
                Hint("Runs this alert on live candles right now, exactly as the background engine will.")
                OutlinedButton(onClick = { runTest() }, enabled = test != TestState.Running) { Text("Test on live data") }
                when (val t = test) {
                    TestState.Idle -> {}
                    TestState.Running -> CircularProgressIndicator(Modifier.width(28.dp).height(28.dp))
                    is TestState.Failed -> Text(t.message, color = WarnAmber, fontSize = 13.sp)
                    is TestState.Done -> {
                        Text(
                            if (t.fired) "Would fire now" else "Would not fire now",
                            color = if (t.fired) OkGreen else TextMid,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Hint("Bar ${formatTime(t.bar)}")
                        t.grade?.let { g ->
                            Text(g.line(), color = if (g.grade == Grade.A) OkGreen else TextMid, fontSize = 13.sp)
                            val min = rule.minGrade
                            if (min != null && !g.grade.atLeast(min)) {
                                Text("Held back: your minimum grade is ${min.name}.", color = WarnAmber, fontSize = 12.sp)
                            }
                        }
                        t.checks.forEach { (text, ok) ->
                            Text((if (ok) "✓ " else "✗ ") + text, color = if (ok) OkGreen else TextMid, fontSize = 13.sp)
                        }
                        val inst = Instruments.resolve(rule.symbol)
                        if (t.snap != null && inst != null) {
                            HorizontalDivider()
                            SnapshotTable(inst, t.snap)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickSymbol) {
        SymbolPicker(
            current = rule.symbol,
            onPick = { rule = rule.copy(symbol = it); pickSymbol = false; test = TestState.Idle },
            onDismiss = { pickSymbol = false },
        )
    }
    addTarget?.let { target ->
        ConditionTypePicker(
            onPick = { c ->
                val draft = withPrice(c, lastPrice)
                rule = when (target.slot) {
                    Slot.STEP1 -> rule.copy(conditions = rule.conditions + draft)
                    Slot.STEP2 -> rule.copy(step2 = rule.step2 + draft)
                    Slot.CONFIRM -> rule.copy(confirm = (rule.confirm + TfCondition(target.tfMin, draft)).sortedBy { it.timeframeMin })
                }
                addTarget = null
                test = TestState.Idle
            },
            onDismiss = { addTarget = null },
        )
    }
    newConfirmTf?.let { tf ->
        ConfirmTimeframeDialog(
            current = tf,
            onPick = { picked -> newConfirmTf = null; addTarget = AddTarget(Slot.CONFIRM, picked) },
            onDismiss = { newConfirmTf = null },
        )
    }
    editing?.let { target ->
        ConditionDialog(
            initial = target.condition,
            onSave = { c ->
                rule = when (target.slot) {
                    Slot.STEP1 -> rule.copy(conditions = rule.conditions.mapIndexed { i, old -> if (i == target.index) c else old })
                    Slot.STEP2 -> rule.copy(step2 = rule.step2.mapIndexed { i, old -> if (i == target.index) c else old })
                    Slot.CONFIRM -> rule.copy(confirm = rule.confirm.mapIndexed { i, old -> if (i == target.index) old.copy(condition = c) else old })
                }
                editing = null
                test = TestState.Idle
            },
            onDismiss = { editing = null },
        )
    }
}

/** Pre-fill price conditions with the last known price so the user only nudges it. */
private fun withPrice(c: Condition, price: Double?): Condition {
    val p = price ?: return c
    return when (c) {
        is Condition.PriceCross -> c.copy(level = p)
        is Condition.PriceCompare -> c.copy(level = p)
        is Condition.PriceTouch -> c.copy(level = p)
        else -> c
    }
}

/** Grouped templates for "Add condition" (header rows have a null condition). */
private val conditionTemplates: List<Pair<String, Condition?>> = listOf(
    "PRICE" to null,
    "Price crosses a level" to Condition.PriceCross(0.0, Cross.ABOVE),
    "Price is above / below a level" to Condition.PriceCompare(0.0, Compare.GREATER),
    "Price touches a level" to Condition.PriceTouch(0.0),
    "Breakout of the last N bars' high / low" to Condition.RangeBreak(20, Cross.ABOVE),
    "EMA / SMA" to null,
    "EMA fast crosses EMA slow (e.g. 20 / 50)" to Condition.MaCross(20, 50, Cross.ABOVE, MaKind.EMA),
    "EMA fast is above / below EMA slow" to Condition.MaCompare(20, 50, Compare.GREATER, MaKind.EMA),
    "Price crosses an EMA" to Condition.PriceMaCross(20, Cross.ABOVE, MaKind.EMA),
    "Price is above / below an EMA" to Condition.PriceMaCompare(200, Compare.GREATER, MaKind.EMA),
    "Price crosses the session VWAP" to Condition.VwapCross(Cross.ABOVE),
    "MACD" to null,
    "MACD line crosses signal" to Condition.MacdSignalCross(Cross.ABOVE),
    "MACD line crosses zero" to Condition.MacdZeroCross(Cross.ABOVE),
    "MACD histogram crosses zero" to Condition.MacdHistCross(Cross.ABOVE),
    "MACD histogram is above / below" to Condition.MacdHistCompare(0.0, Compare.GREATER),
    "MACD histogram turns up / down" to Condition.MacdHistTurn(Side.BULLISH),
    "OSCILLATORS" to null,
    "RSI crosses a level" to Condition.RsiCross(30.0, Cross.ABOVE),
    "RSI is above / below" to Condition.RsiCompare(30.0, Compare.LESS),
    "Stochastic %K crosses %D" to Condition.StochCross(Cross.ABOVE, zone = 20.0),
    "Stochastic is above / below" to Condition.StochCompare(20.0, Compare.LESS),
    "TREND / VOLATILITY" to null,
    "ADX is above / below" to Condition.AdxCompare(25.0, Compare.GREATER),
    "+DI crosses −DI" to Condition.DiCross(Cross.ABOVE),
    "Price crosses a Bollinger band" to Condition.BollingerCross(Band.LOWER, Cross.BELOW),
    "Volatility (ATR vs its average)" to Condition.AtrRatioCompare(1.5, Compare.GREATER),
    "SESSION / STRUCTURE" to null,
    "Only during a session (London, NY…)" to Condition.SessionIs(),
    "Retrace into a fair-value gap (ICT)" to Condition.FvgRetrace(Side.BULLISH),
    "Impulse leg + Fib pullback (0.5-0.786) + reversal candle" to Condition.FibPullback(Side.BULLISH),
    "Higher-timeframe trend (e.g. 1h EMA20 vs EMA50)" to Condition.HtfTrend(up = true),
    "Stochastic cross in the oversold / overbought zone" to Condition.StochZoneTrade(Side.BULLISH, k = 8, d = 3, slowing = 3),
    "Trend + Zone + Entry (1h trend, a zone, a trigger)" to TrendZoneEntry(Side.BULLISH),
    "PATTERNS, TREND & NEWS" to null,
    "Candle pattern (engulfing, pin bar, star…)" to Condition.CandlePattern(Side.BULLISH, Patterns.Kind.ANY),
    "Supertrend flips up / down" to Condition.SupertrendFlip(Side.BULLISH),
    "Supertrend is up / down (trend filter)" to Condition.SupertrendDir(Side.BULLISH),
    "Trend is up / down / ranging (app's trend read)" to Condition.TrendIs(TrendTag.UP, 20.0),
    "Trend shift (new high/low + Supertrend flip + ADX)" to Condition.TrendShift(Side.BULLISH),
    "Volatility is quiet / normal / wild" to Condition.VolatilityIs(VolTag.WILD),
    "Squeeze: tight range before a breakout" to Condition.CompressionIs(),
    "Volume spike (N× its average)" to Condition.VolumeSpike(),
    "Around high-impact news" to Condition.NewsNear(),
)

@Composable
private fun ConditionTypePicker(onPick: (Condition) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add condition") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                conditionTemplates.forEach { (label, c) ->
                    if (c == null) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = RadarGold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    } else {
                        Text(
                            label,
                            fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 11.dp),
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmTimeframeDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var tf by remember { mutableStateOf(Timeframe.of(current)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm on which timeframe?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChips(Timeframe.entries, tf, { it.label }) { tf = it }
                Hint(
                    "Pick the timeframe that should agree with this alert — usually the trend timeframe above " +
                        "the one you're watching. The next step is choosing the condition on it.",
                )
            }
        },
        confirmButton = { Button(onClick = { onPick(tf.minutes) }) { Text("Choose condition") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SymbolPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val query = q.trim()
    val matches = Instruments.listed().filter {
        query.isEmpty() || it.symbol.contains(query, true) || it.label.contains(query, true)
    }
    val custom = Instruments.resolve(query)?.takeIf { c -> matches.none { it.symbol == c.symbol } }
    val list = listOfNotNull(custom) + matches
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Symbol") },
        text = {
            Column {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    label = { Text("Search, or type any Binance pair") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Hint("Add .P for futures, e.g. PEPEUSDT.P")
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { inst ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(inst.symbol) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    inst.symbol,
                                    fontWeight = if (inst.symbol == current) FontWeight.Bold else FontWeight.Medium,
                                    color = if (inst.symbol == current) RadarGold else MaterialTheme.colorScheme.onSurface,
                                )
                                Text("${inst.label} · ${inst.market.label}", fontSize = 11.sp, color = TextMid)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Edits one condition's parameters. MT5 defaults are pre-filled; "MT5 defaults" resets the periods. */
@Composable
private fun ConditionDialog(initial: Condition, onSave: (Condition) -> Unit, onDismiss: () -> Unit) {
    var c by remember { mutableStateOf(initial) }
    var version by remember { mutableStateOf(0) }   // bumps to reset the text fields after "MT5 defaults"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Condition") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(c.describe(), fontWeight = FontWeight.SemiBold, color = SignalTeal)
                androidx.compose.runtime.key(version) {
                    ConditionFields(c) { c = it }
                }
                if (hasPeriods(c)) {
                    TextButton(onClick = { c = mt5Defaults(c); version++ }) { Text("Reset periods to MT5 defaults") }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(c) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun hasPeriods(c: Condition) = c !is Condition.PriceCross && c !is Condition.PriceCompare &&
    c !is Condition.PriceTouch && c !is Condition.SessionIs && c !is Condition.VwapCross && c !is Condition.CandlePattern &&
    c !is Condition.TrendIs && c !is Condition.VolatilityIs && c !is Condition.CompressionIs && c !is Condition.TrendShift

private fun mt5Defaults(c: Condition): Condition = when (c) {
    is Condition.RsiCross -> c.copy(period = 14)
    is Condition.RsiCompare -> c.copy(period = 14)
    is Condition.StochCross -> c.copy(k = 14, d = 3, slowing = 3)
    is Condition.StochCompare -> c.copy(k = 14, d = 3, slowing = 3)
    is Condition.MacdSignalCross -> c.copy(fast = 12, slow = 26, signal = 9)
    is Condition.MacdZeroCross -> c.copy(fast = 12, slow = 26, signal = 9)
    is Condition.BollingerCross -> c.copy(period = 20, deviation = 2.0)
    is Condition.AdxCompare -> c.copy(period = 14)
    is Condition.DiCross -> c.copy(period = 14)
    is Condition.MacdHistCross -> c.copy(fast = 12, slow = 26, signal = 9)
    is Condition.MacdHistCompare -> c.copy(fast = 12, slow = 26, signal = 9)
    is Condition.MacdHistTurn -> c.copy(fast = 12, slow = 26, signal = 9)
    is Condition.AtrRatioCompare -> c.copy(period = 14, base = 50)
    is Condition.RangeBreak -> c.copy(period = 20)
    is Condition.TrendIs -> c.copy(minAdx = 20.0)
    is Condition.TrendShift -> c.copy(lookback = 20, flipWithin = 5, minAdx = 20.0, stPeriod = 10, stFactor = 3.0)
    is Condition.CompressionIs -> c.copy(period = 20, maxAtrRatio = 0.7, spanAtrMult = 3.0)
    is Condition.FvgRetrace -> c.copy(lookback = 20, minAtr = 0.25)
    is Condition.SupertrendFlip -> c.copy(period = 10, factor = 3.0)
    is Condition.SupertrendDir -> c.copy(period = 10, factor = 3.0)
    is Condition.VolumeSpike -> c.copy(mult = 2.0, period = 20)
    is Condition.NewsNear -> c.copy(beforeMin = 0, afterMin = 30)
    else -> c
}

@Composable
private fun CrossChips(value: Cross, onChange: (Cross) -> Unit) =
    ChoiceChips(Cross.entries, value, { it.label }, onChange)

@Composable
private fun CompareChips(value: Compare, onChange: (Compare) -> Unit) =
    ChoiceChips(Compare.entries, value, { it.label }, onChange)

@Composable
private fun ConditionFields(c: Condition, onChange: (Condition) -> Unit) {
    val wide = Modifier.fillMaxWidth()
    when (c) {
        is Condition.PriceCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            NumberField("Price level", c.level, { onChange(c.copy(level = it)) }, wide)
        }
        is Condition.PriceCompare -> {
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("Price level", c.level, { onChange(c.copy(level = it)) }, wide)
        }
        is Condition.PriceTouch -> {
            NumberField("Price level", c.level, { onChange(c.copy(level = it)) }, wide)
            Hint("Fires when the bar's high–low range reaches the level. Best with “intra-candle”.")
        }
        is Condition.RsiCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            NumberField("RSI level", c.level, { onChange(c.copy(level = it)) }, wide)
            IntField("RSI period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.RsiCompare -> {
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("RSI level", c.level, { onChange(c.copy(level = it)) }, wide)
            IntField("RSI period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.StochCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Only from the extreme zone", modifier = Modifier.weight(1f))
                Switch(checked = c.zone != null, onCheckedChange = { onChange(c.copy(zone = if (it) 20.0 else null)) })
            }
            c.zone?.let { z ->
                NumberField("Zone (20 = below 20 / above 80)", z, { onChange(c.copy(zone = it)) }, wide)
            }
            StochPeriods(c.k, c.d, c.slowing) { k, d, s -> onChange(c.copy(k = k, d = d, slowing = s)) }
        }
        is Condition.StochCompare -> {
            ChoiceChips(StochLine.entries, c.line, { it.label }) { onChange(c.copy(line = it)) }
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("Level", c.level, { onChange(c.copy(level = it)) }, wide)
            StochPeriods(c.k, c.d, c.slowing) { k, d, s -> onChange(c.copy(k = k, d = d, slowing = s)) }
        }
        is Condition.MacdSignalCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            MacdPeriods(c.fast, c.slow, c.signal) { f, s, g -> onChange(c.copy(fast = f, slow = s, signal = g)) }
        }
        is Condition.MacdZeroCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            MacdPeriods(c.fast, c.slow, c.signal) { f, s, g -> onChange(c.copy(fast = f, slow = s, signal = g)) }
        }
        is Condition.MaCross -> {
            ChoiceChips(MaKind.entries, c.kind, { it.name }) { onChange(c.copy(kind = it)) }
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Fast", c.fast, { onChange(c.copy(fast = it)) }, Modifier.weight(1f))
                IntField("Slow", c.slow, { onChange(c.copy(slow = it)) }, Modifier.weight(1f))
            }
        }
        is Condition.PriceMaCross -> {
            ChoiceChips(MaKind.entries, c.kind, { it.name }) { onChange(c.copy(kind = it)) }
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            IntField("Period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.BollingerCross -> {
            ChoiceChips(Band.entries, c.band, { it.label }) { onChange(c.copy(band = it)) }
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Period", c.period, { onChange(c.copy(period = it)) }, Modifier.weight(1f))
                NumberField("Deviation", c.deviation, { onChange(c.copy(deviation = it)) }, Modifier.weight(1f))
            }
        }
        is Condition.AdxCompare -> {
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("ADX level", c.level, { onChange(c.copy(level = it)) }, wide)
            IntField("ADX period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.DiCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Hint("“crosses above” = +DI crosses above −DI (bullish).")
            IntField("ADX period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.MaCompare -> {
            ChoiceChips(MaKind.entries, c.kind, { it.name }) { onChange(c.copy(kind = it)) }
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Fast", c.fast, { onChange(c.copy(fast = it)) }, Modifier.weight(1f))
                IntField("Slow", c.slow, { onChange(c.copy(slow = it)) }, Modifier.weight(1f))
            }
            Hint("e.g. EMA 20 is above EMA 50 = uptrend filter.")
        }
        is Condition.PriceMaCompare -> {
            ChoiceChips(MaKind.entries, c.kind, { it.name }) { onChange(c.copy(kind = it)) }
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            IntField("Period", c.period, { onChange(c.copy(period = it)) }, wide)
        }
        is Condition.MacdHistCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Hint("“crosses above” = histogram flips from negative to positive.")
            MacdPeriods(c.fast, c.slow, c.signal) { f, s, g -> onChange(c.copy(fast = f, slow = s, signal = g)) }
        }
        is Condition.MacdHistCompare -> {
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("Histogram level", c.level, { onChange(c.copy(level = it)) }, wide)
            MacdPeriods(c.fast, c.slow, c.signal) { f, s, g -> onChange(c.copy(fast = f, slow = s, signal = g)) }
        }
        is Condition.MacdHistTurn -> {
            ChoiceChips(Side.entries, c.side, { if (it == Side.BULLISH) "turns up" else "turns down" }) { onChange(c.copy(side = it)) }
            Hint("Turns up = the histogram was falling and the latest bar is higher (momentum shifting).")
            MacdPeriods(c.fast, c.slow, c.signal) { f, s, g -> onChange(c.copy(fast = f, slow = s, signal = g)) }
        }
        is Condition.VwapCross -> {
            CrossChips(c.cross) { onChange(c.copy(cross = it)) }
            Hint("VWAP resets at 00:00 UTC. Deriv symbols have no volume, so it's time-weighted there.")
        }
        is Condition.RangeBreak -> {
            ChoiceChips(Cross.entries, c.cross, { if (it == Cross.ABOVE) "breaks the high" else "breaks the low" }) { onChange(c.copy(cross = it)) }
            IntField("Bars (range length)", c.period, { onChange(c.copy(period = it)) }, wide, min = 2)
        }
        is Condition.AtrRatioCompare -> {
            CompareChips(c.compare) { onChange(c.copy(compare = it)) }
            NumberField("Ratio (1.5 = wild, 0.7 = quiet)", c.level, { onChange(c.copy(level = it)) }, wide)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("ATR period", c.period, { onChange(c.copy(period = it)) }, Modifier.weight(1f))
                IntField("Average of", c.base, { onChange(c.copy(base = it)) }, Modifier.weight(1f))
            }
        }
        is Condition.TrendIs -> {
            ChoiceChips(TrendTag.entries, c.trend, { it.label }) { onChange(c.copy(trend = it)) }
            NumberField("Minimum ADX (20 = trend, 25 = strong)", c.minAdx, { onChange(c.copy(minAdx = it)) }, wide)
            Hint("Exactly what the app shows on Markets/Decide. \"Trend unknown\" fires when there isn't enough data to read the trend — useful as a data-health check.")
        }
        is Condition.TrendShift -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Structure bars", c.lookback, { onChange(c.copy(lookback = it)) }, Modifier.weight(1f), min = 5)
                IntField("Flip within", c.flipWithin, { onChange(c.copy(flipWithin = it)) }, Modifier.weight(1f), min = 1)
            }
            NumberField("Minimum ADX", c.minAdx, { onChange(c.copy(minAdx = it)) }, wide)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Supertrend period", c.stPeriod, { onChange(c.copy(stPeriod = it)) }, Modifier.weight(1f), min = 2)
                NumberField("Supertrend factor", c.stFactor, { onChange(c.copy(stFactor = it)) }, Modifier.weight(1f))
            }
            Hint("Fires once per shift: price closes beyond the previous N-bar high/low, a Supertrend flip happened in the last few bars, and ADX is above the minimum. Set the alert on your entry timeframe (15m or 1h) and let the confirmation timeframe be higher.")
        }
        is Condition.VolatilityIs -> {
            ChoiceChips(VolTag.entries, c.tag, { it.label }) { onChange(c.copy(tag = it)) }
            Hint("ATR(14) against its 50-bar average: quiet below 0.7×, wild above 1.5×.")
        }
        is Condition.CompressionIs -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Range bars", c.period, { onChange(c.copy(period = it)) }, Modifier.weight(1f), min = 5)
                NumberField("Max ATR ratio", c.maxAtrRatio, { onChange(c.copy(maxAtrRatio = it)) }, Modifier.weight(1f))
            }
            NumberField("Span within N × ATR", c.spanAtrMult, { onChange(c.copy(spanAtrMult = it)) }, wide)
            Hint("A squeeze: volatility is quiet and the recent range is tight — the state that precedes a breakout.")
        }
        is Condition.SessionIs -> {
            Hint("Fires only while one of the ticked sessions is open. The clock follows the exchanges, so it moves with daylight saving: London opens 08:00 London time and New York runs 08:00–17:00 New York time (winter ≈ London 08–13 UTC / NY 13–22 UTC, summer ≈ London 07–12 UTC / NY 12–21 UTC). Tokyo has no DST: Asian = 00:00–07:00 UTC.")
            Session.entries.forEach { sess ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sess.label, modifier = Modifier.weight(1f))
                    Switch(
                        checked = sess in c.sessions,
                        onCheckedChange = { on ->
                            val next = if (on) (c.sessions + sess).distinct() else c.sessions - sess
                            if (next.isNotEmpty()) onChange(c.copy(sessions = Session.entries.filter { it in next }))
                        },
                    )
                }
            }
        }
        is Condition.FvgRetrace -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Look back (bars)", c.lookback, { onChange(c.copy(lookback = it)) }, Modifier.weight(1f), min = 3)
                NumberField("Min gap × ATR", c.minAtr, { onChange(c.copy(minAtr = it)) }, Modifier.weight(1f))
            }
        }
        is Condition.HtfTrend -> {
            ChoiceChips(listOf(true, false), c.up, { if (it) "Uptrend" else "Downtrend" }) { onChange(c.copy(up = it)) }
            ChoiceChips(listOf(60, 240, 1440), c.htfMinutes, { if (it >= 1440) "Daily" else "${it / 60}h" }) { onChange(c.copy(htfMinutes = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Fast MA", c.fast, { onChange(c.copy(fast = it)) }, Modifier.weight(1f), min = 2)
                IntField("Slow MA", c.slow, { onChange(c.copy(slow = it)) }, Modifier.weight(1f), min = 3)
            }
            Hint("Read on closed higher-timeframe candles built from this chart, so it never uses an unfinished hour.")
        }
        is TrendZoneEntry -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Text("Zone", fontSize = 12.sp, color = TextMid)
            ChoiceChips(ZoneType.entries, c.zone, { it.label }) { onChange(c.copy(zone = it)) }
            Text("Entry trigger", fontSize = 12.sp, color = TextMid)
            ChoiceChips(EntryTrigger.entries, c.entry, { if (it == EntryTrigger.CANDLE) "Candlestick" else "Stochastic" }) { onChange(c.copy(entry = it)) }
            Text("1h trend", fontSize = 12.sp, color = TextMid)
            ChoiceChips(TrendMode.entries, c.trend, { it.label }) { onChange(c.copy(trend = it)) }
            Text("Target", fontSize = 12.sp, color = TextMid)
            ChoiceChips(TargetMode.entries, c.target, { it.label }) { onChange(c.copy(target = it)) }
            Hint("${c.zone.blurb.replaceFirstChar { it.uppercase() }}. Use it on a 15m or 5m alert. Stop just beyond the entry candle.")
        }
        is Condition.StochZoneTrade -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Oversold", c.oversold, { onChange(c.copy(oversold = it)) }, Modifier.weight(1f))
                NumberField("Overbought", c.overbought, { onChange(c.copy(overbought = it)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("%K", c.k, { onChange(c.copy(k = it)) }, Modifier.weight(1f), min = 1)
                IntField("%D", c.d, { onChange(c.copy(d = it)) }, Modifier.weight(1f), min = 1)
                IntField("Slowing", c.slowing, { onChange(c.copy(slowing = it)) }, Modifier.weight(1f), min = 1)
            }
            Hint("%K crosses %D inside the zone. In a strategy alert: stop beyond that candle, take profit when %K reaches the opposite zone.")
        }
        is Condition.FibPullback -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Swing size (bars)", c.pivot, { onChange(c.copy(pivot = it)) }, Modifier.weight(1f), min = 2)
                NumberField("Min leg × ATR", c.minLegAtr, { onChange(c.copy(minLegAtr = it)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("From fib", c.shallow, { onChange(c.copy(shallow = it)) }, Modifier.weight(1f))
                NumberField("To fib", c.deep, { onChange(c.copy(deep = it)) }, Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tight stop under the entry candle", fontSize = 13.sp, modifier = Modifier.weight(1f))
                Switch(checked = c.stopAtCandle, onCheckedChange = { onChange(c.copy(stopAtCandle = it)) })
            }
            Hint("Fires on an engulfing, pin bar or star in the pullback zone of a leg that broke structure. Off = stop beyond the leg's start. Target is the leg's end.")
        }
        is Condition.CandlePattern -> {
            ChoiceChips(Side.entries, c.side, { it.label }) { onChange(c.copy(side = it)) }
            Text("Pattern", fontSize = 12.sp, color = TextMid)
            ChoiceChips(Patterns.Kind.entries, c.pattern, { it.label }) { onChange(c.copy(pattern = it)) }
            Hint(
                "Judged on the closed bar, the same rules as the old Trader app: body/wick proportions for the " +
                    "pin bar, a body that swallows the previous bar for the engulfing, three-bar star, and a strong close.",
            )
        }
        is Condition.SupertrendFlip -> {
            ChoiceChips(Side.entries, c.side, { if (it == Side.BULLISH) "flips up" else "flips down" }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("ATR period", c.period, { onChange(c.copy(period = it)) }, Modifier.weight(1f))
                NumberField("Factor", c.factor, { onChange(c.copy(factor = it)) }, Modifier.weight(1f))
            }
            Hint("Default Supertrend(10, 3): fires on the bar the line jumps below the price (up) or above it (down).")
        }
        is Condition.SupertrendDir -> {
            ChoiceChips(Side.entries, c.side, { if (it == Side.BULLISH) "is up" else "is down" }) { onChange(c.copy(side = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("ATR period", c.period, { onChange(c.copy(period = it)) }, Modifier.weight(1f))
                NumberField("Factor", c.factor, { onChange(c.copy(factor = it)) }, Modifier.weight(1f))
            }
            Hint("A trend filter rather than a trigger: combine it with an entry, e.g. “Supertrend is up AND RSI crosses 50 up”.")
        }
        is Condition.VolumeSpike -> {
            NumberField("× the average (2 = double)", c.mult, { onChange(c.copy(mult = it)) }, wide)
            IntField("Average of how many bars", c.period, { onChange(c.copy(period = it)) }, wide, min = 2)
            Hint("Crypto and the metals feed carry volume; Deriv synthetics and Deriv forex don't, so there it can never be true.")
        }
        is Condition.NewsNear -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField("Minutes before", c.beforeMin, { onChange(c.copy(beforeMin = it)) }, Modifier.weight(1f), min = 0)
                IntField("Minutes after", c.afterMin, { onChange(c.copy(afterMin = it)) }, Modifier.weight(1f), min = 0)
            }
            Hint(
                "High-impact events for this symbol's currencies, from the calendar the app has loaded (this week). " +
                    "Use it as the first step of a news straddle — forex, gold and silver only.",
            )
        }
    }
}

@Composable
private fun StochPeriods(k: Int, d: Int, s: Int, onChange: (Int, Int, Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IntField("%K", k, { onChange(it, d, s) }, Modifier.weight(1f))
        IntField("%D", d, { onChange(k, it, s) }, Modifier.weight(1f))
        IntField("Slowing", s, { onChange(k, d, it) }, Modifier.weight(1f))
    }
}

@Composable
private fun MacdPeriods(f: Int, s: Int, g: Int, onChange: (Int, Int, Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IntField("Fast", f, { onChange(it, s, g) }, Modifier.weight(1f))
        IntField("Slow", s, { onChange(f, it, g) }, Modifier.weight(1f))
        IntField("Signal", g, { onChange(f, s, it) }, Modifier.weight(1f))
    }
}
