package com.kashmoni.radar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.Hairline
import com.kashmoni.radar.app.ui.theme.MonoNumber
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.Subtle
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Snapshot
import com.kashmoni.radar.core.alert.Trend
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.strategy.TrendMeter
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A handful of symbols load at once, so scrolling the list doesn't flood the network. */
private val loadGate = Semaphore(6)

/** Rows refresh when their cached quote is older than this. */
private const val FRESH_SEC = 45L

private sealed interface Quote {
    data object Loading : Quote
    data class Ready(val snap: Snapshot) : Quote
    data class Failed(val message: String) : Quote
}

private suspend fun loadQuote(instrument: Instrument, tf: Int): Quote = loadGate.withPermit {
    try {
        // 150 bars is plenty for the list (EMA 50, ADX 14, RSI 14); the alert engine fetches more.
        val series = Radar.market.candles(instrument, tf, limit = 150, maxAgeSec = 30)
        val snap = Snapshot.of(series) ?: return@withPermit Quote.Failed("no data")
        Radar.quotes.put(instrument.symbol, tf, snap)
        Quote.Ready(snap)
    } catch (e: Exception) {
        Quote.Failed(e.message ?: "unreachable")
    }
}

@Composable
fun trendColor(t: Trend) = when (t) {
    Trend.UP -> OkGreen
    Trend.DOWN -> DangerRed
    Trend.RANGE -> WarnAmber
    Trend.WARMING -> TextMid
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun MarketsScreen(
    onNewAlert: (symbol: String, timeframeMin: Int) -> Unit,
    onPlan: (PlanSeed) -> Unit = {},
    onNews: () -> Unit = {},
    /** v2.5.3 — "Pick a strategy": hand this market to the Decide tab instead of building an alert. */
    onDecide: (symbol: String) -> Unit = {},
) {
    var tf by remember { mutableStateOf(Timeframe.M15) }
    var market by remember { mutableStateOf<MarketClass?>(null) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Pair<Instrument, Snapshot>?>(null) }

    val q = query.trim()
    val listing by Radar.listing.collectAsState()
    val appSettings by Radar.settings.settings.collectAsState()
    val watch = appSettings.watchlist.orEmpty()
    // v1.12: the list is YOUR watchlist; "All markets" (or typing a search) browses everything.
    var browseAll by rememberSaveable { mutableStateOf(false) }
    val showAll = browseAll || q.isNotEmpty()
    val list = remember(market, q, listing, showAll, watch) {
        val pool = if (showAll) Instruments.listed() else Radar.watchlistInstruments(watch)
        val base = pool.filter { market == null || it.market == market }
        val filtered = if (q.isEmpty()) base else base.filter {
            it.symbol.contains(q, ignoreCase = true) || it.label.contains(q, ignoreCase = true)
        }
        // A Binance pair that isn't in the catalog (e.g. PEPEUSDT) can still be watched.
        val custom = Instruments.resolve(q)?.takeIf { c -> filtered.none { it.symbol == c.symbol } }
        if (custom != null) listOf(custom) + filtered else filtered
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        NewsStrip(onOpen = onNews)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search or type a Binance pair") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
        }
        Spacer(Modifier.height(6.dp))
        ChoiceChips(listOf(false, true), browseAll, { if (it) "All markets" else "My watchlist (${watch.size})" }) { browseAll = it }
        ChoiceChips(listOf<MarketClass?>(null) + MarketClass.entries, market, { it?.label ?: "All" }) { market = it }
        ChoiceChips(Timeframe.entries, tf, { it.label }) { tf = it }
        Spacer(Modifier.height(4.dp))

        if (!showAll && list.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (watch.isEmpty()) "Your watchlist is empty" else "Nothing from your watchlist in this class",
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Pick the markets you trade. Only those show here, and only those get scanned.",
                    fontSize = 13.sp,
                    color = TextMid,
                )
                Button(onClick = { browseAll = true; market = null }) { Text("Add markets") }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp), modifier = Modifier.fillMaxSize()) {
            // v2.5.1: "Getting ready" lives inside the list, not above it. As a fixed block it grew
            // past the screen on a busy day and squeezed the list to zero height — the Markets tab
            // showed nothing but the card and could not be scrolled. It is collapsed by default so
            // the markets are the first thing you see.
            item(key = "getting-ready") { GettingReady() }
            items(list, key = { it.symbol }) { inst ->
                // Show the last known quote instantly (even from a previous app session), refresh if stale.
                val cached = remember(inst.symbol, tf) { Radar.quotes.get(inst.symbol, tf.minutes) }
                var quote by remember(inst.symbol, tf) {
                    mutableStateOf<Quote>(cached?.let { Quote.Ready(it.snap) } ?: Quote.Loading)
                }
                LaunchedEffect(inst.symbol, tf, reload) {
                    val age = cached?.let { System.currentTimeMillis() / 1000 - it.at } ?: Long.MAX_VALUE
                    if (reload > 0 || age > FRESH_SEC) {
                        val fresh = loadQuote(inst, tf.minutes)
                        // Keep showing the old price if a refresh fails; only show errors when we have nothing.
                        if (fresh is Quote.Ready || quote !is Quote.Ready) quote = fresh
                    }
                }
                MarketRow(inst, quote, starred = inst.symbol in watch, onStar = { Radar.toggleWatchlist(inst.symbol) }) {
                    val qv = quote
                    if (qv is Quote.Ready) detail = inst to qv.snap
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
        }
    }

    detail?.let { (inst, snap) ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text("${inst.symbol} · ${tf.label}") },
            text = { SnapshotTable(inst, snap) },
            // v2.5.3 — the sheet is a small action menu, so the buttons are laid out as one block
            // (a FlowRow wraps them on narrow screens instead of the dialog guessing for us).
            confirmButton = {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Button(onClick = {
                        detail = null
                        onNewAlert(inst.symbol, tf.minutes)
                    }) { Text("New alert") }
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(onClick = { detail = null; onDecide(inst.symbol) }) { Text("Pick a strategy") }
                        TextButton(onClick = { detail = null; onPlan(PlanSeed(inst.symbol, tf.minutes)) }) { Text("Plan a trade") }
                        TextButton(onClick = { detail = null }) { Text("Close") }
                    }
                }
            },
        )
    }
}

/**
 * The trend glyph from the v1.10.1 mock-up (option 5): four ascending signal bars, one for each
 * quarter of the trend reading. Colour carries the direction, the count carries the strength, and
 * the number beside it ("ADX 31") keeps the glyph honest — it says how hard the market is moving,
 * never how likely a trade is to work.
 *
 * A reading the app could not take ([Trend.WARMING] — not enough bars yet) draws dashed and empty.
 * An empty *solid* glyph means "flat", so "no reading" must never look the same as it.
 *
 * Markets list only, on purpose: one place to judge it before it spreads anywhere else.
 */
@Composable
private fun TrendBars(colour: Color, adx: Double?, dashed: Boolean) {
    val lit = if (dashed) 0 else TrendMeter.bars(adx)
    // Hoisted, not read in place: theme colours are @Composable, and drawBehind's block is a plain
    // DrawScope lambda, so reading them inside it does not compile.
    val idleFill = Subtle
    val outline = Hairline
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp),
    ) {
        repeat(TrendMeter.BARS) { i ->
            val shape = RoundedCornerShape(1.5.dp)
            val up = i < lit
            Box(
                Modifier
                    .width(3.5.dp)
                    .height((6f + i * 2.7f).dp)
                    .clip(shape)
                    .background(if (up) colour else idleFill)
                    .drawBehind {
                        if (up) return@drawBehind
                        drawRoundRect(
                            color = outline,
                            topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                            size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                            cornerRadius = CornerRadius(1.5.dp.toPx()),
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = if (dashed) {
                                    PathEffect.dashPathEffect(floatArrayOf(2.5f, 2.5f), 0f)
                                } else {
                                    null
                                },
                            ),
                        )
                    },
            )
        }
    }
}

@Composable
private fun MarketRow(inst: Instrument, quote: Quote, starred: Boolean, onStar: () -> Unit, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ★ = on your watchlist. A text glyph, not an icon: the outline star isn't in the core icon set.
        IconButton(onClick = onStar, modifier = Modifier.size(36.dp)) {
            Text(if (starred) "★" else "☆", fontSize = 20.sp, color = if (starred) RadarGold else TextMid)
        }
        Column(Modifier.weight(1f)) {
            Text(inst.symbol, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "${inst.label} · ${inst.market.label}",
                fontSize = 11.sp,
                color = TextMid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when (quote) {
            Quote.Loading -> Text("…", color = TextMid)
            is Quote.Failed -> Text(
                quote.message.take(160),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 4,
                color = WarnAmber,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            is Quote.Ready -> {
                val s = quote.snap
                Column(horizontalAlignment = Alignment.End) {
                    Text(fmtPrice(s.price), style = MonoNumber, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        s.changePct?.let {
                            Text(
                                "%+.2f%%".format(it),
                                fontSize = 11.sp,
                                color = if (it >= 0) OkGreen else DangerRed,
                            )
                        }
                        Text("RSI ${fmtOrDash(s.rsi, 0)}", fontSize = 11.sp, color = TextMid)
                        Text("ADX ${fmtOrDash(s.adx, 0)}", fontSize = 11.sp, color = TextMid)
                        TrendBars(trendColor(s.trend), s.adx, dashed = s.trend == Trend.WARMING)
                        Pill(s.trend.label, trendColor(s.trend))
                    }
                }
            }
        }
    }
}

@Composable
fun SnapshotTable(inst: Instrument, s: Snapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(inst.label, color = TextMid, fontSize = 12.sp)
        Pill(s.trend.label, trendColor(s.trend))
        Spacer(Modifier.height(4.dp))
        KV("Price", fmtPrice(s.price))
        KV("RSI (14)", fmtOrDash(s.rsi))
        KV("Stoch %K / %D (14,3,3)", "${fmtOrDash(s.stochK)} / ${fmtOrDash(s.stochD)}")
        KV("MACD / signal (12,26,9)", "${fmtPrice(s.macd)} / ${fmtPrice(s.macdSignal)}")
        KV("MACD histogram", fmtPrice(s.macdHist))
        KV("ADX (14)", fmtOrDash(s.adx))
        KV("+DI / −DI", "${fmtOrDash(s.plusDi)} / ${fmtOrDash(s.minusDi)}")
        KV("EMA 20 / 50", "${fmtPrice(s.ema20)} / ${fmtPrice(s.ema50)}")
        KV("Bollinger (20,2)", "${fmtPrice(s.bbLower)} – ${fmtPrice(s.bbUpper)}")
        KV("ATR (14)", fmtPrice(s.atr))
        Hint("Values on the current (forming) bar, MT5 default settings.")
    }
}

@Composable
fun KV(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, fontSize = 13.sp, color = TextMid, modifier = Modifier.weight(1f))
        Text(v, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
