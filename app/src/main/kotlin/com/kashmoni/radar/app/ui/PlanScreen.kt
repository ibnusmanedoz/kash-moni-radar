package com.kashmoni.radar.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.MonoNumber
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.TradePlan

/**
 * The trade-plan calculator: entry, stop, target in R and position size from your risk %, so the
 * numbers are settled BEFORE you open MT5. Radar still never places an order — the last button
 * leaves a price-touch alert at the entry instead.
 */
@Composable
fun PlanScreen(onBack: () -> Unit, onSetAlert: (AlertRule) -> Unit, seed: PlanSeed? = null) {
    val st by Radar.settings.settings.collectAsState()

    var symbol by rememberSaveable { mutableStateOf(seed?.symbol ?: "BTCUSDT") }
    var tfMin by rememberSaveable { mutableIntStateOf(seed?.tfMin ?: 15) }
    var buy by rememberSaveable { mutableStateOf(seed?.buy ?: true) }
    var entry by rememberSaveable { mutableDoubleStateOf(seed?.entry ?: Double.NaN) }
    var stop by rememberSaveable { mutableDoubleStateOf(seed?.stop ?: Double.NaN) }
    var targetR by rememberSaveable { mutableDoubleStateOf(seed?.targetR ?: 2.0) }
    var chaseR by rememberSaveable { mutableDoubleStateOf(0.5) }

    // Bumped whenever a field is filled in for the user, so the text fields pick the value up.
    var fillRev by remember { mutableIntStateOf(0) }
    var series by remember { mutableStateOf<CandleSeries?>(null) }
    var atr by remember { mutableDoubleStateOf(Double.NaN) }
    var lastPrice by remember { mutableDoubleStateOf(Double.NaN) }
    // A seed that brings its own entry and stop (a fired alert's levels) must not be overwritten
    // by the auto-fill below, so mark this symbol/timeframe as already filled.
    var filledKey by remember {
        mutableStateOf(if (seed?.entry != null && seed.stop != null) "${seed.symbol}|${seed.tfMin}" else "")
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf(false) }

    LaunchedEffect(symbol, tfMin, reload) {
        val inst = Instruments.resolve(symbol)
        if (inst == null) {
            series = null
            error = "Unknown symbol — tap it and pick one from the list."
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            val s = Radar.market.candles(inst, tfMin, 250)
            series = s
            val a = Atr.compute(s.highs, s.lows, s.closes, Atr.DEFAULT_PERIOD).lastOrNull { it.isFinite() }
            atr = a ?: Double.NaN
            val px = s.last()?.close
            lastPrice = px ?: Double.NaN
            if (filledKey != "$symbol|$tfMin") {
                filledKey = "$symbol|$tfMin"
                entry = px ?: Double.NaN
                stop = if (px != null && a != null) TradePlan.swingStop(s, buy, a) ?: Double.NaN else Double.NaN
                fillRev++
            }
        } catch (e: Exception) {
            series = null
            error = e.message ?: e.javaClass.simpleName
        }
        loading = false
    }

    val inst = Instruments.resolve(symbol)
    val market = inst?.market
    val atrOrZero = if (atr.isFinite()) atr else 0.0
    val plan = if (market == null) {
        TradePlan.Plan(false, "Unknown symbol.")
    } else {
        TradePlan.compute(
            TradePlan.Input(
                symbol = symbol,
                market = market,
                buy = buy,
                entry = entry,
                stop = stop,
                targetR = targetR,
                balance = st.balance,
                riskPct = st.riskPct,
                signalPrice = if (lastPrice.isFinite()) lastPrice else null,
                chaseR = chaseR,
            ),
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            ScreenTitle("Trade plan", "Settled before you place it — Radar never trades")
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Reload prices") }
        }

        SectionCard(title = "Market") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { pick = true },
                ) {
                    Text(symbol, style = MonoNumber, fontWeight = FontWeight.SemiBold)
                    Text(
                        inst?.let { "${it.label} · ${it.market.label}" } ?: "unknown symbol",
                        fontSize = 12.sp,
                        color = TextMid,
                    )
                }
                if (loading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else if (lastPrice.isFinite()) {
                    Text(fmtPrice(lastPrice), style = MonoNumber)
                }
            }
            ChoiceChips(Timeframe.entries.toList(), Timeframe.of(tfMin), { it.label }) { tfMin = it.minutes }
            if (lastPrice.isFinite() || atr.isFinite()) {
                Hint(
                    "Last ${Timeframe.of(tfMin).label} close ${fmtPrice(lastPrice)} · ATR(14) " +
                        (if (atr.isFinite()) fmtPrice(atr) else "—"),
                )
            }
            error?.let { Text(it, color = DangerRed, fontSize = 13.sp) }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Direction", accent = if (buy) OkGreen else DangerRed) {
            ChoiceChips(listOf(true, false), buy, { if (it) "Buy / long" else "Sell / short" }) { v ->
                buy = v
                series?.let { s -> if (atr.isFinite()) { stop = TradePlan.swingStop(s, v, atr) ?: stop; fillRev++ } }
            }
            if (market?.shortAllowed == false) {
                Hint("Spot crypto can only be bought — use the .P perpetual to sell short.")
            }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Prices") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Entry", entry, { entry = it }, Modifier.weight(1f), key = "entry-$fillRev")
                NumberField("Stop loss", stop, { stop = it }, Modifier.weight(1f), key = "stop-$fillRev")
            }
            OutlinedButton(
                onClick = { if (lastPrice.isFinite()) { entry = lastPrice; fillRev++ } },
                enabled = lastPrice.isFinite(),
            ) { Text("Entry = price now") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { series?.let { s -> stop = TradePlan.swingStop(s, buy, atrOrZero) ?: stop; fillRev++ } },
                    enabled = series != null,
                    modifier = Modifier.weight(1f),
                ) { Text("Stop: 10-bar swing") }
                OutlinedButton(
                    onClick = { if (entry.isFinite()) { stop = TradePlan.atrStop(entry, atrOrZero, 1.5, buy); fillRev++ } },
                    enabled = entry.isFinite() && atr.isFinite(),
                    modifier = Modifier.weight(1f),
                ) { Text("Stop: 1.5×ATR") }
            }
            OutlinedButton(
                onClick = { if (entry.isFinite()) { stop = TradePlan.atrStop(entry, atrOrZero, 2.0, buy); fillRev++ } },
                enabled = entry.isFinite() && atr.isFinite(),
            ) { Text("Stop: 2×ATR") }
            Text("Target", fontSize = 12.sp, color = TextMid)
            ChoiceChips(listOf(1.0, 1.5, 2.0, 2.5, 3.0), targetR, { r -> if (r % 1.0 == 0.0) "${r.toInt()}R" else "$r R" }) { targetR = it }
            Text("Don't chase if price has run past the signal by", fontSize = 12.sp, color = TextMid)
            ChoiceChips(listOf(0.25, 0.5, 1.0), chaseR, { r -> "$r R" }) { chaseR = it }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "Money at risk") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    "Account balance",
                    st.balance,
                    { v -> Radar.settings.update { s -> s.copy(balance = v) } },
                    Modifier.weight(1f),
                )
                NumberField(
                    "Risk %",
                    st.riskPct,
                    { v -> Radar.settings.update { s -> s.copy(riskPct = v) } },
                    Modifier.weight(1f),
                )
            }
            Hint("Saved as your defaults — the live tester and every plan use the same two numbers.")
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "The plan", accent = if (plan.ok) OkGreen else DangerRed) {
            if (!plan.ok) {
                Text(plan.error ?: "Fill in the entry and the stop loss.", fontSize = 13.sp, color = DangerRed)
            } else {
                KV("Stop loss", fmtPrice(plan.stop))
                KV("Target", fmtPrice(plan.target))
                KV("Reward : risk", "1 : ${if (targetR % 1.0 == 0.0) targetR.toInt().toString() else targetR.toString()}")
                KV("Risk if stopped", "${fmtOrDash(plan.riskMoney, 2)} · ${fmtOrDash(st.riskPct, 2)}% of balance")
                KV("Position size", "${fmtOrDash(plan.units, 4)} ${plan.unitName}")
                plan.lots?.let { KV("Lots (MT5)", fmtOrDash(it, 2)) }
                KV("Notional", fmtOrDash(plan.notional, 2))
                if (plan.chasing) {
                    Text(
                        "Price has already run ${fmtOrDash(plan.movedR, 2)} R past the signal — this is a chase, wait for a pullback.",
                        fontSize = 12.sp,
                        color = WarnAmber,
                    )
                }
                plan.notes.forEach { Hint("• $it") }
            }
        }

        Spacer(Modifier.height(12.dp))

        Button(
            onClick = {
                onSetAlert(
                    newAlert(symbol, tfMin).copy(
                        name = "${if (buy) "Buy" else "Sell"} $symbol at ${Condition.fmt(entry)}",
                        conditions = listOf(Condition.PriceTouch(entry)),
                        direction = if (buy) AlertDirection.BUY else AlertDirection.SELL,
                    ),
                )
            },
            enabled = entry.isFinite() && entry > 0,
        ) { Text("Alert me at the entry") }
        Hint(
            "Leaves a \"price touches\" alert on ${Timeframe.of(tfMin).label} at " +
                (if (entry.isFinite()) Condition.fmt(entry) else "your entry") +
                " — you get the ring instead of watching the chart. Place the order yourself in MT5.",
        )
        Spacer(Modifier.height(28.dp))
    }

    if (pick) {
        SymbolPicker(symbol, { s -> symbol = s; pick = false }, { pick = false })
    }
}
