package com.kashmoni.radar.data.engine

import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.store.AlertStore
import com.kashmoni.radar.data.store.FireLogStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** What the Radar screen shows about the background engine. */
data class EngineStatus(
    val running: Boolean = false,
    val lastCheckAt: Long = 0,
    val watching: Int = 0,
    val lastError: String? = null,
    val lastErrorAt: Long = 0,
)

/**
 * The background brain. [tick] is called every few seconds by the foreground service; it decides
 * which symbol × timeframe pairs actually need fresh candles, fetches each pair ONCE, and runs every
 * alert on that pair through [AlertEvaluator].
 *
 *  - "on candle close" pairs are fetched once per new bar, a few seconds after the bar closes
 *    (and retried every tick until that fetch succeeds);
 *  - "intra-candle" pairs are fetched every [intrabarEverySec] seconds.
 *
 * So a 15m on-close alert costs 4 small requests an hour — kind to battery and data.
 */
class AlertEngine(
    private val market: MarketData,
    private val alerts: AlertStore,
    private val log: FireLogStore,
    private val intrabarEverySec: Long = 30,
    private val closeGraceSec: Long = 4,
    private val onFire: (AlertRule, FireEvent) -> Unit,
) {
    private val lastFetch = HashMap<String, Long>()
    private val lastBarHandled = HashMap<String, Long>()
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun setRunning(running: Boolean) {
        _status.value = _status.value.copy(running = running)
    }

    suspend fun tick(nowSec: Long) {
        val active = alerts.rules.value.filter { it.enabled }
        val groups = active.groupBy { it.symbol to it.timeframeMin }
        for ((key, rules) in groups) {
            val (symbol, tf) = key
            val instrument = Instruments.resolve(symbol)
            if (instrument == null) {
                fail("Unknown symbol $symbol", nowSec)
                continue
            }
            val tfSec = tf * 60L
            val barOpen = nowSec / tfSec * tfSec
            val k = "$symbol|$tf"

            val wantsIntrabar = rules.any { it.trigger == Trigger.INTRABAR } &&
                nowSec - (lastFetch[k] ?: 0L) >= intrabarEverySec
            val wantsClose = rules.any { it.trigger == Trigger.ON_CLOSE } &&
                (lastBarHandled[k] ?: 0L) < barOpen && nowSec - barOpen >= closeGraceSec
            if (!wantsIntrabar && !wantsClose) continue

            val series = try {
                market.candles(instrument, tf, limit = 300)
            } catch (e: Exception) {
                fail(e.message ?: e.javaClass.simpleName, nowSec)
                continue
            }
            lastFetch[k] = nowSec
            lastBarHandled[k] = barOpen

            for (r in rules) {
                val rule = alerts.get(r.id) ?: continue          // may have been edited meanwhile
                if (rule.trigger == Trigger.ON_CLOSE && !wantsClose) continue
                if (rule.trigger == Trigger.INTRABAR && !wantsIntrabar) continue
                val out = AlertEvaluator.evaluate(rule, series, nowSec) ?: continue
                val updated = AlertEvaluator.afterFire(rule, out, nowSec)
                alerts.upsert(updated)
                val event = FireEvent(
                    id = UUID.randomUUID().toString(),
                    direction = rule.direction,
                    alertId = rule.id,
                    alertName = rule.name,
                    symbol = rule.symbol,
                    timeframeMin = rule.timeframeMin,
                    barTime = out.barTime,
                    firedAt = nowSec,
                    price = out.price,
                    details = out.firedDetails,
                )
                log.add(event)
                onFire(updated, event)
            }
        }
        _status.value = _status.value.copy(lastCheckAt = nowSec, watching = active.size)
    }

    /** Forget fetch history, e.g. after alerts were edited, so the next tick re-checks immediately. */
    fun reset() {
        lastFetch.clear()
        lastBarHandled.clear()
    }

    private fun fail(message: String, nowSec: Long) {
        _status.value = _status.value.copy(lastError = message, lastErrorAt = nowSec)
    }
}
