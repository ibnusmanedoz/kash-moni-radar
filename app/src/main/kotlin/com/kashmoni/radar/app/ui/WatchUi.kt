package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.StrategyWatch
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.alert.WatchLevel
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Strategies
import com.kashmoni.radar.core.strategy.StrategyDef
import java.util.UUID

/**
 * The alert that watches a MARKET (or one strategy on it) for a set-up becoming available
 * (SPEC §17.2). It has no conditions: the background engine re-reads that market's strategies on
 * every close of [cadenceMin] instead.
 *
 * The defaults are deliberately quiet: say it once, don't ring. A set-up *appearing* is news, not a
 * level being hit — and a ringing phone for "this market is now measurable" helps nobody.
 */
fun strategyWatchRule(
    symbol: String,
    strategy: StrategyDef?,
    level: WatchLevel = WatchLevel.FIT_NOW,
    cadenceMin: Int = 15,
    bars: Int = 1000,
    /** v2.2 — a stable id lets a bulk action replace its own rule instead of piling up duplicates. */
    id: String = UUID.randomUUID().toString(),
): AlertRule = AlertRule(
    id = id,
    name = if (strategy == null) "Any set-up · $symbol" else "${strategy.name} available · $symbol",
    symbol = symbol,
    timeframeMin = cadenceMin,
    conditions = emptyList(),
    direction = AlertDirection.NONE,
    repeat = false,
    cooldownMin = 0,
    ring = false,
    trigger = Trigger.ON_CLOSE,
    watch = StrategyWatch(strategy?.id, level, bars),
    createdAt = System.currentTimeMillis() / 1000,
)

/** The candle closes a watch can be checked on. */
private val watchCadences = listOf(5, 15, 60, 240)

/**
 * "Tell me when a set-up appears here." Used on the Decide screen (whole market) and under the
 * scanner (one strategy × one market). The rule is saved straight away — it has no conditions to
 * edit, and everything else about it (on/off, delete) lives in the ordinary alerts list.
 */
@Composable
fun WatchCard(
    symbol: String,
    strategy: StrategyDef? = null,
    defaultLevel: WatchLevel = WatchLevel.FIT_NOW,
    defaultCadence: Int = 15,
    /**
     * Set-ups already on offer on this market. Above zero the card must ask about the NEXT one:
     * opening with "nothing worth taking yet" while the screen lists a recommended set-up made the
     * screen contradict itself.
     */
    picksNow: Int = 0,
    onSaved: (AlertRule) -> Unit = {},
) {
    var level by remember(symbol, strategy?.id) { mutableStateOf(defaultLevel) }
    var cadence by remember(symbol, strategy?.id) { mutableIntStateOf(defaultCadence) }
    var savedAt by remember(symbol, strategy?.id) { mutableStateOf<String?>(null) }

    SectionCard(
        title = if (strategy == null) "Watch this market" else "Watch this strategy",
        accent = SignalTeal,
    ) {
        Text(
            when {
                strategy != null ->
                    "Radar can tell you when ${strategy.name} becomes available on $symbol."
                picksNow > 0 ->
                    "$picksNow ${if (picksNow == 1) "set-up is" else "set-ups are"} on offer on $symbol right " +
                        "now. Radar can still speak when the next one appears, so you don't have to keep " +
                        "reopening this screen."
                else ->
                    "Nothing worth taking on $symbol yet? Radar can tell you the moment something appears — " +
                        "no need to keep opening this screen."
            },
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        Text("Speak when…", fontSize = 12.sp, color = TextMid)
        ChoiceChips(WatchLevel.entries, level, { it.label }) { level = it }
        Hint(level.detail)
        Text("…checked on every close of", fontSize = 12.sp, color = TextMid)
        ChoiceChips(watchCadences, cadence, { Timeframe.of(it).label }) { cadence = it }
        Hint(
            "Each check loads this market's strategy candles once and runs the same evidence test the " +
                "Decide screen uses, so it costs a few requests per candle close — on this market only. " +
                "It arrives as a normal notification (no alarm) and is listed in Alerts, where you can switch it off.",
        )
        Button(
            onClick = {
                val wanted = strategyWatchRule(symbol, strategy, level, cadence)
                val rule = wanted
                Radar.alerts.upsert(rule)
                Radar.addToWatchlist(rule.symbol)
                savedAt = formatClock(rule.createdAt)
                onSaved(rule)
            },
        ) {
            Text(
                when {
                    strategy != null -> "Notify me when it appears"
                    picksNow > 0 -> "Notify me about the next $symbol set-up"
                    else -> "Notify me about $symbol"
                },
            )
        }
        savedAt?.let {
            Text(
                "Watching from now on · " + Timeframe.of(cadence).label + " closes · manage it in Alerts",
                fontSize = 12.sp,
                color = OkGreen,
            )
        }
        Hint("It speaks once, then stops. Open the watch in Alerts to re-arm it or make it repeat.")
    }
}

/**
 * v2.2 — the whole trend basket in one tap: create the strategy's real alerts on the 26 markets it
 * was measured on, long and short (52 rules, stable ids, so a second tap replaces rather than
 * duplicates). Unlike a strategy watch — which only says "this set-up is available now" — these are
 * entry alerts that fire with the strategy's own stop and 5R target attached.
 */
@Composable
fun BasketAlertCard(strategyId: String = "h4-donchian") {
    val strategy = Strategies.byId(strategyId) ?: return
    val symbols = remember { Instruments.trendBasket.filter { Instruments.resolve(it) != null } }
    val rules by Radar.alerts.rules.collectAsState()
    val prefix = "basket-$strategyId-"
    val mine = rules.count { it.id.startsWith(prefix) }
    val want = symbols.size * 2
    SectionCard(title = "Trade the trend basket", accent = SignalTeal) {
        Text(
            "${strategy.name} on the ${symbols.size} markets it was measured on — long and short, " +
                "$want alerts in all. 23 crypto perpetuals plus Bybit's gold and silver perps, which " +
                "trade around the clock.",
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        Hint(
            "Measured: ~17 signals a week across the basket, about 1 win in 5, each one 5R when it " +
                "works — the wins are rare and large, so the losing runs are long. Every alert checks " +
                "on the 4h close only, rings once per direction per day, and arrives with the " +
                "strategy's own stop and target attached.",
        )
        if (mine >= want) {
            Text("$want alerts are on · every market, long and short", fontSize = 12.sp, color = OkGreen)
            TextButton(onClick = {
                rules.filter { it.id.startsWith(prefix) }.forEach { Radar.alerts.delete(it.id) }
                Radar.engine.reset()
            }) { Text("Remove all $want basket alerts", color = WarnAmber) }
        } else {
            Button(onClick = {
                symbols.forEach { sym ->
                    Direction.entries.forEach { d ->
                        Radar.alerts.upsert(
                            strategyAlertRule(
                                symbol = sym,
                                strategy = strategy,
                                direction = d,
                                id = "$prefix$sym-" + if (d == Direction.LONG) "L" else "S",
                            ),
                        )
                    }
                    Radar.addToWatchlist(sym)
                }
                Radar.engine.reset()
            }) {
                Text(if (mine > 0) "Create the missing ${want - mine} alerts" else "Create $want alerts (${symbols.size} markets × long/short)")
            }
            Hint("They appear in Alerts like any other rule — switch off or delete the markets you don't want.")
        }
    }
}

/**
 * The one-line "🔔 Watch" button used under a scanner row or on a strategy card. It saves straight
 * away and flips to a tick, so the user can see that something happened.
 */
@Composable
fun WatchButton(
    symbol: String,
    strategy: StrategyDef,
    level: WatchLevel = WatchLevel.VALIDATED,
    cadenceMin: Int? = null,
    label: String = "Watch",
) {
    var done by remember(symbol, strategy.id, level) { mutableStateOf(false) }
    TextButton(
        enabled = !done,
        onClick = {
            val wanted = strategyWatchRule(symbol, strategy, level, cadenceMin ?: strategy.entryTf.first().minutes)
            Radar.alerts.upsert(wanted)
            Radar.addToWatchlist(symbol)
            done = true
        },
    ) { Text(if (done) "🔔 watching" else "🔔 $label") }
}

/** Small helper row: label on the left, value on the right. */
@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(key, fontSize = 12.sp, color = TextMid, modifier = Modifier.weight(1f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * A watch has no conditions to edit, so tapping one in Alerts opens this instead of the condition
 * builder: change what it waits for, whether it repeats, re-arm it or delete it.
 */
@Composable
fun WatchDialog(rule: AlertRule, onDismiss: () -> Unit) {
    val watch = rule.watch ?: return
    var level by remember(rule.id) { mutableStateOf(watch.level) }
    var cadence by remember(rule.id) { mutableIntStateOf(rule.timeframeMin) }
    var repeats by remember(rule.id) { mutableStateOf(rule.repeat) }
    var on by remember(rule.id) { mutableStateOf(rule.enabled) }
    var confirmDelete by remember(rule.id) { mutableStateOf(false) }

    fun save(wanted: AlertRule) {
        Radar.alerts.upsert(wanted)
        Radar.engine.reset()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(rule.name.ifBlank { rule.symbol }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(rule.summary(), fontSize = 12.sp, color = TextMid, lineHeight = 17.sp)
                Text("Speak when…", fontSize = 12.sp, color = TextMid)
                ChoiceChips(WatchLevel.entries, level, { it.label }) { level = it }
                Hint(level.detail)
                Text("Checked on every close of", fontSize = 12.sp, color = TextMid)
                ChoiceChips(watchCadences, cadence, { Timeframe.of(it).label }) { cadence = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("On", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = { on = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Speak every time, not just once", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = repeats, onCheckedChange = { repeats = it })
                }
                if (!rule.repeat && rule.fireCount > 0) {
                    Hint("This watch has already spoken ${rule.fireCount}× and switched itself off.")
                    TextButton(
                        onClick = {
                            save(rule.copy(fireCount = 0, lastFiredBar = 0, lastFiredAt = 0, enabled = true))
                        },
                    ) { Text("Re-arm it (say it once more)") }
                }
                if (rule.lastFiredAt > 0) Hint("Last spoke ${formatClock(rule.lastFiredAt)}.")
                Hint("It arrives as a notification, not an alarm: a set-up appearing is news, not a level being hit.")
                if (confirmDelete) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Delete this watch?", fontSize = 14.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { Radar.alerts.delete(rule.id); Radar.engine.reset(); onDismiss() }) {
                            Text("Delete", color = DangerRed)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                save(
                    rule.copy(
                        timeframeMin = cadence,
                        repeat = repeats,
                        enabled = on,
                        watch = watch.copy(level = level),
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
