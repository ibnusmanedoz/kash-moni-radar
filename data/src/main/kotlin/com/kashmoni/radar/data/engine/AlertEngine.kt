package com.kashmoni.radar.data.engine

import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Grader
import com.kashmoni.radar.core.alert.Trigger
import com.kashmoni.radar.core.alert.Readiness
import com.kashmoni.radar.core.alert.Upcoming
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.alert.StrategyWatch
import com.kashmoni.radar.core.alert.WatchLevel
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.ScanEngine
import com.kashmoni.radar.core.strategy.Strategies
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
    /** Strategy watches: what each one last announced, so a repeating watch only speaks on a change. */
    private val watchShowing = HashMap<String, String>()
    private var lastBtcBar = 0L
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    /** v1.19 — alerts one step from firing, oldest first. */
    private val _upcoming = MutableStateFlow<List<Upcoming>>(emptyList())
    val upcoming: StateFlow<List<Upcoming>> = _upcoming.asStateFlow()

    private fun setUpcoming(ruleId: String, u: Upcoming?) {
        val cur = _upcoming.value
        val old = cur.firstOrNull { it.ruleId == ruleId }
        val kept = u?.let { if (old != null && old.waiting == it.waiting) it.copy(since = old.since) else it }
        if (old == kept) return
        _upcoming.value = (cur.filterNot { it.ruleId == ruleId } + listOfNotNull(kept)).sortedBy { it.since }
    }

    fun setRunning(running: Boolean) {
        _status.value = _status.value.copy(running = running)
    }

    suspend fun tick(nowSec: Long) {
        try {
            news?.ensureFresh(nowSec)
        } catch (ignored: Exception) {
        }
        val active = alerts.rules.value.filter { it.enabled }
        val chartIds = active.filterNot { it.isWatch }.map { it.id }.toSet()
        if (_upcoming.value.any { it.ruleId !in chartIds }) _upcoming.value = _upcoming.value.filter { it.ruleId in chartIds }
        // Strategy watches are not chart conditions: they get one load per bar of their own
        // timeframe and never a 300-bar condition fetch (SPEC §17.2).
        val watches = active.filter { it.isWatch }
        val groups = active.filterNot { it.isWatch }.groupBy { it.symbol to it.timeframeMin }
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
        try {
            runWatches(watches, nowSec)
        } catch (e: Exception) {
            fail("watch: ${e.message ?: e.javaClass.simpleName}", nowSec)
        }
        if (settings.value.btcFlipAlert) checkBtcFlip(nowSec)
        _status.value = _status.value.copy(lastCheckAt = nowSec, watching = active.size)
    }

    private suspend fun runRule(rule: AlertRule, instrument: Instrument, entrySeries: CandleSeries, nowSec: Long) {
        // v1.18: rules that read a trend timeframe get its real candles attached
        val higherTfs = (rule.conditions + rule.step2).flatMap { it.higherTimeframes() }.filter { it > rule.timeframeMin }.toSet()
        val series = entrySeries.withHigher(higherTfs.mapNotNull { m -> fetchOrNull(instrument, m, 60)?.let { m to it } }.toMap())
        val others = HashMap<Int, CandleSeries>()
        for (tf2 in rule.confirm.map { it.timeframeMin }.distinct()) {
            fetchOrNull(instrument, tf2, 60)?.let { others[tf2] = it }
        }
        setUpcoming(rule.id, try { Readiness.of(rule, series, nowSec, others) } catch (e: Exception) { null })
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
        // M7 — the levels this alert is worth. A rule built from a strategy carries that strategy's
        // own exits (stop = stopAtr × ATR(14), target = targetR × risk); a hand-built condition alert
        // has no exit rule, so it carries none rather than a made-up one.
        val levels = rule.strategyId
            ?.let { id -> Strategies.byId(id) }
            ?.let { st -> Levels.fromStrategy(st, buy, judged, instrument.market, costPct = Backtester.costPct(instrument)) }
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
            levels = levels,
        )
        setUpcoming(rule.id, null)
        log.add(event)
        onFire(updated, event)
    }

    /**
     * Strategy watches (SPEC §17.2). For each watch, once per close of its own timeframe: load the
     * market's strategy candles once, ask the same engine the Decide screen uses whether anything is
     * available there, and speak only when the watch's own level is met.
     *
     * Everything else (one-shot vs repeating, cooldown, Telegram copy, the journal) is the ordinary
     * alert plumbing, so a watch behaves like any other alert in the rest of the app.
     */
    private suspend fun runWatches(rules: List<AlertRule>, nowSec: Long) {
        if (rules.isEmpty()) return
        val scanner = MarketScanner(market)
        for (r in rules) {
            val rule = alerts.get(r.id) ?: continue          // may have been edited meanwhile
            val watch = rule.watch ?: continue
            if (!rule.enabled) continue
            val instrument = Instruments.resolve(rule.symbol) ?: continue
            val tfSec = rule.timeframeMin * 60L
            val barOpen = nowSec / tfSec * tfSec
            val k = "watch|${rule.id}"
            if ((lastBarHandled[k] ?: 0L) >= barOpen) continue
            if (nowSec - barOpen < closeGraceSec) continue
            if (!rule.repeat && rule.fireCount > 0) {
                // A one-shot watch that has already spoken: stop looking at it.
                lastBarHandled[k] = barOpen
                continue
            }
            val cooldown = rule.cooldownMin * 60L
            if (cooldown > 0 && rule.lastFiredAt > 0 && nowSec - rule.lastFiredAt < cooldown) continue

            val strategies = watch.strategyId?.let { id -> Strategies.byId(id)?.let { listOf(it) } }
                ?: ScanEngine.legalFor(instrument)
            if (strategies.isEmpty()) continue

            val barTime = barOpen - tfSec
            lastBarHandled[k] = barOpen

            val problems = ArrayList<String>()
            val bag = try {
                scanner.load(instrument, strategies, watch.bars, problems, extraTf = rule.timeframeMin)
            } catch (e: Exception) {
                fail("${rule.name}: ${e.message ?: e.javaClass.simpleName}", nowSec)
                continue
            }
            val available = ScanEngine.availability(instrument, bag, strategies, watch.bars)
            val hit = available.qualifies(watch)
            if (hit == null) {
                watchShowing.remove(k)          // gone: the next time it appears is news again
                continue
            }
            // A repeating watch speaks when a set-up APPEARS, not on every candle while it lasts
            // ("enough evidence" can stay true for weeks and would otherwise ring every bar).
            val sig = "${hit.strategy.id}|${hit.direction}"
            if (rule.fireCount == 0) watchShowing.remove(k)   // new or re-armed: tell what's there now
            if (watchShowing[k] == sig) continue
            watchShowing[k] = sig
            val bt = hit.backtest
            // M7 — levels from the strategy that just became available, on its own entry timeframe.
            val levels = bag[hit.strategy.entryTf.first().minutes]
                ?.let { Levels.fromStrategy(hit.strategy, hit.direction == Direction.LONG, it, instrument.market, costPct = Backtester.costPct(instrument)) }

            val out = AlertEvaluator.Outcome(
                fired = true,
                barTime = barTime,
                price = available.price ?: 0.0,
                checks = emptyList(),
                series = null,
            )
            val updated = AlertEvaluator.afterFire(rule, out, nowSec)
            alerts.upsert(updated)
            val why = ArrayList<String>()
            if (watch.anyStrategy) why += "Available now: ${hit.strategy.name}"
            else why += "${hit.strategy.name} is available on ${rule.symbol}"
            why += hit.direction.label + " · " + Timeframe.of(hit.strategy.entryTf.first().minutes).label
            if (bt != null) {
                why += "%d trades · %.0f%% won · %+.2fR per trade".format(bt.trades, bt.winRate * 100, bt.expectancyR)
                why += "evidence test on ${bt.bars} bars" + if (bt.costPct > 0) " (costs included)" else ""
            }
            why += when (watch.level) {
                WatchLevel.FIT_NOW -> "Evidence is there and this market is set up for it now"
                WatchLevel.VALIDATED -> "Enough evidence on this market — the moment may not be right"
            }
            val event = FireEvent(
                id = UUID.randomUUID().toString(),
                direction = when (hit.direction) {
                    Direction.LONG -> AlertDirection.BUY
                    Direction.SHORT -> AlertDirection.SELL
                },
                alertId = rule.id,
                alertName = rule.name,
                symbol = rule.symbol,
                timeframeMin = rule.timeframeMin,
                barTime = barTime,
                firedAt = nowSec,
                price = out.price,
                details = why,
                grade = null,
                levels = levels,
            )
            log.add(event)
            onFire(updated, event)
        }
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
