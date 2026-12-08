package com.kashmoni.radar.data.engine

import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Grader
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.feed.NewsFeed
import com.kashmoni.radar.data.store.AlertStore
import com.kashmoni.radar.data.store.FireLogStore
import com.kashmoni.radar.data.store.SettingsStore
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
    /** Last alert held back by the news pause, e.g. "EURUSD · US CPI". */
    val newsHeld: String? = null,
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
 * Extra timeframes (confirmations, the grade's higher timeframe, BTC for altcoins) are fetched only
 * for alerts that need them, from a short cache.
 */
class AlertEngine(
    private val market: MarketData,
    private val alerts: AlertStore,
    private val log: FireLogStore,
    private val settings: SettingsStore,
    private val news: NewsFeed?,
    private val intrabarEverySec: Long = 30,
    private val closeGraceSec: Long = 4,
    private val onBtcFlip: (FireEvent) -> Unit = {},
    private val onFire: (AlertRule, FireEvent) -> Unit,
) {
    private val lastFetch = HashMap<String, Long>()
    private val lastBarHandled = HashMap<String, Long>()
    private var lastBtcBar = 0L
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun setRunning(running: Boolean) {
        _status.value = _status.value.copy(running = running)
    }

    suspend fun tick(nowSec: Long) {
        try {
            news?.ensureFresh(nowSec)
        } catch (ignored: Exception) {
        }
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
                try {
                    runRule(rule, instrument, series, nowSec)
                } catch (e: Exception) {
                    fail("${rule.name}: ${e.message ?: e.javaClass.simpleName}", nowSec)
                }
            }
        }
        if (settings.value.btcFlipAlert) checkBtcFlip(nowSec)
        _status.value = _status.value.copy(lastCheckAt = nowSec, watching = active.size)
    }

    private suspend fun runRule(rule: AlertRule, instrument: Instrument, series: CandleSeries, nowSec: Long) {
        val others = HashMap<Int, CandleSeries>()
        for (tf2 in rule.confirm.map { it.timeframeMin }.distinct()) {
            fetchOrNull(instrument, tf2, 60)?.let { others[tf2] = it }
        }
        val out = AlertEvaluator.evaluate(rule, series, nowSec, others) ?: return

        val s = settings.value
        if (rule.newsPause) {
            val e = NewsCalendar.near(rule.symbol, nowSec, s.newsBeforeMin, s.newsAfterMin)
            if (e != null) {
                _status.value = _status.value.copy(newsHeld = "${rule.symbol} · ${e.currency} ${e.title}")
                return
            }
        }

        val judged = out.series ?: series
        val buy = when (rule.direction) {
            AlertDirection.BUY -> true
            AlertDirection.SELL -> false
            AlertDirection.NONE -> judged.candles.last().isBullish
        }
        val htf = Grader.higherTf(rule.timeframeMin)?.let { fetchOrNull(instrument, it, 300) }
            ?.let { AlertEvaluator.closedBars(it, nowSec) }
        val isCrypto = instrument.market == MarketClass.CRYPTO_SPOT || instrument.market == MarketClass.CRYPTO_FUT
        val btc = if (isCrypto && instrument.feedSymbol != "BTCUSDT") {
            Instruments.resolve("BTCUSDT")?.let { fetchOrNull(it, rule.timeframeMin, 120) }
        } else null
        val grade = Grader.grade(judged, buy, htf, btc)
        val min = rule.minGrade
        if (min != null && (grade == null || !grade.grade.atLeast(min))) return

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
            grade = grade?.grade,
            gradeNotes = grade?.let { g -> g.ok.map { "✓ $it" } + g.missing.map { "✗ $it" } }.orEmpty(),
        )
        log.add(event)
        onFire(updated, event)
    }

    /** Bitcoin 4h trend flip: EMA20 crossing EMA50 on the bar that just closed. */
    private suspend fun checkBtcFlip(nowSec: Long) {
        val tfSec = 240 * 60L
        val barOpen = nowSec / tfSec * tfSec
        if (lastBtcBar >= barOpen || nowSec - barOpen < closeGraceSec) return
        val btc = Instruments.resolve("BTCUSDT") ?: return
        val series = try {
            market.candles(btc, 240, limit = 300)
        } catch (e: Exception) {
            return
        }
        lastBtcBar = barOpen
        val closed = AlertEvaluator.closedBars(series, nowSec)
        if (closed.size < 60) return
        val i = closed.size - 1
        val up = Condition.MaCross(20, 50, Cross.ABOVE).test(closed, i)
        val down = Condition.MaCross(20, 50, Cross.BELOW).test(closed, i)
        if (!up && !down) return
        val event = FireEvent(
            id = UUID.randomUUID().toString(),
            direction = if (up) AlertDirection.BUY else AlertDirection.SELL,
            alertId = BTC_FLIP_ID,
            alertName = "BTC 4h trend flip",
            symbol = "BTCUSDT",
            timeframeMin = 240,
            barTime = closed.candles[i].timeSec,
            firedAt = nowSec,
            price = closed.candles[i].close,
            details = listOf(
                if (up) "EMA20 crossed above EMA50 on 4h — Bitcoin's trend is turning up"
                else "EMA20 crossed below EMA50 on 4h — Bitcoin's trend is turning down; careful with spot longs",
            ),
        )
        log.add(event)
        onBtcFlip(event)
    }

    private suspend fun fetchOrNull(instrument: Instrument, tf: Int, maxAgeSec: Long): CandleSeries? = try {
        market.candles(instrument, tf, limit = 300, maxAgeSec = maxAgeSec)
    } catch (e: Exception) {
        null
    }

    /** Forget fetch history, e.g. after alerts were edited, so the next tick re-checks immediately. */
    fun reset() {
        lastFetch.clear()
        lastBarHandled.clear()
    }

    private fun fail(message: String, nowSec: Long) {
        _status.value = _status.value.copy(lastError = message, lastErrorAt = nowSec)
    }

    companion object {
        const val BTC_FLIP_ID = "btc-flip"
    }
}
