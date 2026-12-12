package com.kashmoni.radar.app.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.strategy.Strategies

/** The markets a new trader can start from, with a few popular symbols each. */
private enum class StarterMarket(val label: String, val symbols: List<String>) {
    CRYPTO("Crypto", listOf("BTCUSDT", "ETHUSDT", "SOLUSDT", "BNBUSDT")),
    FOREX("Forex", listOf("EURUSD", "GBPUSD", "USDJPY")),
    GOLD("Gold & silver", listOf("XAUUSD", "XAGUSD")),
    INDICES("Indices", listOf("US100", "US500", "US30")),
    SYNTHETICS("Deriv synthetics", listOf("R_75", "R_100", "BOOM1000", "CRASH1000")),
}

/**
 * v2.0 — first run: a short notice, then three questions (markets, how you trade, which
 * timeframes). It fills the watchlist, the Trend + Zone + Entry timeframes and the battery setting,
 * so a new trader lands on a ready app instead of an empty one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Onboarding(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var markets by rememberSaveable { mutableStateOf(setOf(StarterMarket.CRYPTO.name)) }
    var trend by rememberSaveable { mutableStateOf(Timeframe.H1.name) }
    var entry by rememberSaveable { mutableStateOf(Timeframe.M15.name) }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Kash Moni Radar", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Step ${step + 1} of 3", fontSize = 12.sp, color = TextMid)
        when (step) {
            0 -> {
                Text("Alerts, plans and a journal for your own trading.", fontSize = 16.sp)
                Text(
                    "Radar watches the markets on your watchlist and tells you when a setup you chose appears, " +
                        "with a stop and target to plan the trade, the reading behind it so you know why, " +
                        "and a journal to learn from it.",
                    fontSize = 14.sp,
                )
                Text(
                    "Radar is a tool for your own analysis. It is not financial advice, its strategies can lose, " +
                        "and past results (including backtests) don't guarantee future ones. Trading carries real risk of loss.",
                    fontSize = 13.sp,
                    color = TextMid,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                    Text("I understand", fontSize = 14.sp)
                }
                Button(onClick = { step = 1 }, enabled = agreed, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
            }
            1 -> {
                Text("Which markets do you trade?", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in StarterMarket.entries) {
                        val on = m.name in markets
                        FilterChip(selected = on, onClick = { markets = if (on) markets - m.name else markets + m.name }, label = { Text(m.label) })
                    }
                }
                Text("They go on your watchlist; add or remove markets any time from the Markets tab.", fontSize = 12.sp, color = TextMid)
                Button(onClick = { step = 2 }, enabled = markets.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Continue") }
            }
            else -> {
                val t = Timeframe.valueOf(trend)
                Text("What timeframe do you read the trend on?", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                ChoiceChips(Strategies.TREND_TFS, t, { it.label }) { v ->
                    trend = v.name
                    val ok = Strategies.entryTfsFor(v)
                    if (Timeframe.valueOf(entry) !in ok) entry = ok.last().name
                }
                Text("What timeframe do you enter on?", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                ChoiceChips(Strategies.entryTfsFor(t), Timeframe.valueOf(entry), { it.label }) { v -> entry = v.name }
                Text(
                    "1h trend with 15m entries is a good start. Smaller timeframes give more alerts and use more battery.",
                    fontSize = 12.sp,
                    color = TextMid,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        val e = Timeframe.valueOf(entry)
                        val symbols = StarterMarket.entries.filter { it.name in markets }.flatMap { it.symbols }
                        Radar.settings.update { s ->
                            s.copy(
                                watchlist = (s.watchlist.orEmpty() + symbols).distinct(),
                                tzeTrendTfMin = t.minutes,
                                tzeTfMin = e.minutes,
                                tzeAsked = true,
                                alertTfs = listOf(e.minutes, t.minutes).distinct().sorted(),
                                onboarded = true,
                            )
                        }
                        onDone()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Start") }
            }
        }
        if (step > 0) TextButton(onClick = { step-- }) { Text("Back") }
    }
}
