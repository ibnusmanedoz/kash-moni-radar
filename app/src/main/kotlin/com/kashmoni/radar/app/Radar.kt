package com.kashmoni.radar.app

import android.app.Application
import android.content.Context
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.data.engine.AlertEngine
import com.kashmoni.radar.data.engine.MarketScanner
import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.feed.NewsFeed
import com.kashmoni.radar.data.feed.Telegram
import com.kashmoni.radar.data.store.AlertStore
import com.kashmoni.radar.data.store.FireLogStore
import com.kashmoni.radar.data.store.QuoteStore
import com.kashmoni.radar.data.store.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import com.kashmoni.radar.app.server.ServerClient
import com.kashmoni.radar.core.alert.Scoreboard
import com.kashmoni.radar.core.server.MeReply
import com.kashmoni.radar.core.market.Instruments
import java.io.File
import java.util.Calendar

class RadarApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Radar.init(this)
    }
}

/** App-wide singletons: one market client, one alert list, one journal, one engine. */
object Radar {
    lateinit var market: MarketData
        private set

    /** SPEC §17: one shared loader for the Decide screen, the scanner and the strategy watches. */
    lateinit var scanner: MarketScanner
        private set
    lateinit var alerts: AlertStore
        private set
    lateinit var log: FireLogStore
        private set
    lateinit var engine: AlertEngine
        private set
    lateinit var quotes: QuoteStore
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var news: NewsFeed
        private set

    private val telegram = Telegram()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** An alarm that rang and hasn't been stopped yet — re-rung every AppSettings.reRingMinutes. */
    private class Unstopped(val rule: AlertRule, val event: FireEvent, var lastRing: Long, var rings: Int)

    @Volatile private var unstopped: Unstopped? = null

    @Volatile var lastTelegramError: String? = null
        private set

    /** Bumps when Deriv's live-symbol list arrives, so market lists can re-filter. */
    private val _listing = MutableStateFlow(0)
    val listing: StateFlow<Int> = _listing

    /**
     * Hide Deriv markets Deriv doesn't serve: last known list first (works offline), then a fresh
     * one from Deriv. If both fail, every market is shown, exactly as before.
     */
    private fun refreshDerivListing(app: Context) {
        val cache = File(app.filesDir, "deriv_symbols.txt")
        try {
            if (cache.exists()) {
                Instruments.setDerivActive(cache.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet())
                _listing.value++
            }
        } catch (_: Exception) { }
        io.launch {
            try {
                val live = market.derivActiveSymbols()
                if (live.size >= 10) {                       // a sane list, not an error page
                    Instruments.setDerivActive(live)
                    cache.writeText(live.sorted().joinToString("\n"))
                    _listing.value++
                }
            } catch (_: Exception) { }
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (::engine.isInitialized) return
        val app = context.applicationContext
        Notifications.createChannels(app)
        market = MarketData()
        scanner = MarketScanner(market)
        alerts = AlertStore(File(app.filesDir, "alerts.json"))
        log = FireLogStore(File(app.filesDir, "fires.json"))
        quotes = QuoteStore(File(app.filesDir, "quotes.json"))
        settings = SettingsStore(File(app.filesDir, "settings.json"))
        news = NewsFeed(File(app.filesDir, "news.json"))
        engine = AlertEngine(
            market, alerts, log, settings, news,
            onBtcFlip = { event -> onBtcFlip(app, event) },
        ) { rule, event -> onFire(app, rule, event) }
        refreshDerivListing(app)
        io.launch {
            settings.settings.collect { st ->
                com.kashmoni.radar.core.strategy.Strategies.tzeOptions = com.kashmoni.radar.core.strategy.Strategies.tzeOptionsOf(
                    st.tzeTrendTfMin, st.tzeTfMin, st.tzeEntry, st.tzeTrend, st.tzeTarget,
                )
            }
        }
        io.launch {
            // v1.19 — one quiet notice per alert that is one step away; gone when it fires or fades
            val shown = HashMap<String, String>()
            engine.upcoming.collect { list ->
                val on = settings.value.readyNotices
                val now = if (on) list.associateBy { it.ruleId } else emptyMap()
                for (id in shown.keys.toList()) if (id !in now) { Notifications.clearReady(app, id); shown.remove(id) }
                for ((id, u) in now) {
                    val key = u.waiting + "|" + u.met.size
                    if (shown[id] != key) { Notifications.ready(app, u); shown[id] = key }
                }
            }
        }
        seedWatchlist()
        // v2.1 — server alerts are free; no Google Play / billing
        startServerSync()
        startScoreKeeper()
    }

    /**
     * The server address. Set once the server is deployed (Settings → Server alerts → address can
     * override it, e.g. for testing).
     */
    const val DEFAULT_SERVER = "https://134-209-20-82.sslip.io"

    fun serverBase(): String = settings.value.serverUrl.ifBlank { DEFAULT_SERVER }

    /**
     * v2.3 — bars for the chart tab. The server caches one download per market and timeframe, shared
     * with the scanner and the server's own alert runner, so the chart and the alerts can never
     * disagree about what a bar closed at. null when the server can't be reached — the caller then
     * reads the exchange feeds directly.
     */
    suspend fun serverCandles(symbol: String, tfMin: Int, bars: Int): com.kashmoni.radar.core.server.CandleReply? =
        try {
            client.candles(serverBase(), symbol, com.kashmoni.radar.core.server.CandleWire.label(tfMin), bars)
        } catch (_: Exception) {
            null
        }

    private val _server = MutableStateFlow<MeReply?>(null)
    /** Last answer from the server about this install (Telegram linked, alerts running). */
    val server: StateFlow<MeReply?> = _server
    @Volatile var serverError: String? = null
        private set

    // ------------------------------------------------------------------ v2.1 server alerts
    private val client = ServerClient()

    /** True when alerts run on the server and the phone can rest. */
    fun serverRunsAlerts(): Boolean {
        val s = settings.value
        return s.serverOn && s.serverToken.isNotBlank() && _server.value?.linked == true
    }

    /**
     * Registers this install with the server quietly (once), so the server knows it before the
     * user has connected anything.
     */
    suspend fun ensureRegistered() {
        val base = serverBase()
        if (base.isBlank() || settings.value.serverToken.isNotBlank()) return
        try {
            val r = client.register(base)
            settings.update { it.copy(serverToken = r.token, serverUserId = r.userId) }
        } catch (e: Exception) {
            serverError = e.message
        }
    }

    /** Registers this install (once) and returns the Telegram link to open. */
    suspend fun connectServer(): String {
        val base = serverBase()
        var s = settings.value
        if (s.serverToken.isBlank()) {
            val r = client.register(base)
            settings.update { it.copy(serverToken = r.token, serverUserId = r.userId) }
            s = settings.value
        }
        val me = client.me(base, s.serverToken)
        _server.value = me
        return me.linkUrl
    }

    suspend fun refreshServer() {
        val s = settings.value
        if (s.serverToken.isBlank()) return
        try {
            _server.value = client.me(serverBase(), s.serverToken)
            serverError = null
        } catch (e: Exception) {
            serverError = e.message
            if (e.message == "not registered") settings.update { it.copy(serverToken = "", serverUserId = "") }
        }
    }

    suspend fun setServerOn(on: Boolean) {
        settings.update { it.copy(serverOn = on) }
        val s = settings.value
        if (s.serverToken.isNotBlank()) {
            try { client.active(serverBase(), s.serverToken, on) } catch (_: Exception) { }
            if (on) syncNow()
        }
        refreshServer()
    }

    suspend fun testServer(): String {
        val s = settings.value
        return try {
            val r = client.test(serverBase(), s.serverToken)
            if (r.ok) "Sent — check Telegram." else "Failed: ${r.message}"
        } catch (e: Exception) {
            "Failed: ${e.message}"
        }
    }

    suspend fun syncNow() {
        val s = settings.value
        if (!s.serverOn || s.serverToken.isBlank()) return
        try {
            client.sync(serverBase(), s.serverToken, alerts.rules.value, s)
            serverError = null
        } catch (e: Exception) {
            serverError = e.message
        }
    }

    /** Server fires → the Journal (so the scoreboard and journal cover them too). */
    suspend fun pullServerFires() {
        val s = settings.value
        if (s.serverToken.isBlank()) return
        try {
            val list = client.fires(serverBase(), s.serverToken, s.lastServerFire)
            if (list.isEmpty()) return
            val known = log.events.value.map { it.id }.toSet()
            list.sortedBy { it.firedAt }.filter { it.id !in known }.forEach { log.add(it.copy(fromServer = true)) }
            settings.update { it.copy(lastServerFire = maxOf(it.lastServerFire, list.maxOf { e -> e.firedAt })) }
        } catch (_: Exception) { }
    }

    @OptIn(FlowPreview::class)
    private fun startServerSync() {
        // alerts or the settings they use changed → send them to the server (3 s after the last change)
        io.launch {
            combine(alerts.rules, settings.settings) { r, st -> Triple(r, st.serverOn, st.alertTfs to st.newsBeforeMin) }
                .distinctUntilChanged()
                .drop(1)
                .debounce(3_000)
                .collect { syncNow() }
        }
        // status + server fires every 2 minutes while the app is alive
        io.launch {
            while (true) {
                ensureRegistered()
                refreshServer()
                pullServerFires()
                delay(120_000)
            }
        }
    }

    // ------------------------------------------------------------------ v2.0 scoreboard
    /** Settles fired alerts from the candles after them (their own plan, whether taken or not). */
    suspend fun refreshScoreboard() {
        val now = System.currentTimeMillis() / 1000
        val todo = Scoreboard.pending(log.events.value, now).filter { now - it.firedAt >= it.timeframeMin * 60L }
        for ((key, group) in todo.groupBy { it.symbol to it.timeframeMin }) {
            val inst = Instruments.resolve(key.first) ?: continue
            val series = try { market.candles(inst, key.second, limit = 1000) } catch (_: Exception) { continue }
            for (e in group) {
                Scoreboard.settle(e, series)?.let { done ->
                    log.edit(e.id) { it.copy(autoHow = done.autoHow, autoR = done.autoR, autoAt = done.autoAt) }
                }
            }
        }
    }

    private fun startScoreKeeper() {
        io.launch {
            delay(5_000)
            while (true) {
                try { refreshScoreboard() } catch (_: Exception) { }
                delay(15 * 60_000L)
            }
        }
    }

    // ------------------------------------------------------------------ watchlist
    /** First run of v1.12: start the watchlist from what you already follow (alerts + old scan list). */
    private fun seedWatchlist() {
        if (settings.value.watchlist != null) return
        val seed = (settings.value.scanManualSymbols + alerts.rules.value.filter { it.enabled }.map { it.symbol })
            .filter { Instruments.resolve(it) != null }
            .distinct()
        settings.update { it.copy(watchlist = seed) }
    }

    fun watchlist(): List<String> = settings.value.watchlist.orEmpty()

    fun inWatchlist(symbol: String): Boolean = symbol in watchlist()

    fun toggleWatchlist(symbol: String) {
        settings.update { s ->
            val now = s.watchlist.orEmpty()
            s.copy(watchlist = if (symbol in now) now - symbol else now + symbol)
        }
    }

    /** A market you set an alert on belongs on your watchlist. */
    fun addToWatchlist(symbol: String) {
        if (Instruments.resolve(symbol) == null || inWatchlist(symbol)) return
        settings.update { s -> s.copy(watchlist = s.watchlist.orEmpty() + symbol) }
    }

    /** Watchlist symbols as instruments: catalogue order first, then custom Binance pairs you typed. */
    fun watchlistInstruments(list: List<String> = watchlist()): List<com.kashmoni.radar.core.market.Instrument> {
        val wanted = list.toSet()
        val known = Instruments.listed().filter { it.symbol in wanted }
        val custom = list.filter { s -> Instruments.all.none { it.symbol == s } }.mapNotNull { Instruments.resolve(it) }
        return known + custom
    }

    private fun quietNow(): Boolean = settings.value.isQuiet(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    private fun onFire(context: Context, rule: AlertRule, event: FireEvent) {
        val s = settings.value
        val alarm = rule.ring && !quietNow()
        Notifications.alertFired(context, rule, event, alarm, s.ringSeconds)
        if (alarm) unstopped = Unstopped(rule, event, System.currentTimeMillis() / 1000, 1)
        if (s.telegramOn) {
            val text = Notifications.title(rule, event) + "\n" + Notifications.body(event)
            io.launch { sendTelegram(text) }
        }
    }

    private fun onBtcFlip(context: Context, event: FireEvent) {
        val rule = AlertRule(
            id = AlertEngine.BTC_FLIP_ID, name = event.alertName, symbol = event.symbol, timeframeMin = event.timeframeMin,
            conditions = emptyList(), direction = event.direction, ring = false,
        )
        Notifications.alertFired(context, rule, event, alarm = false, ringSeconds = 0)
        if (settings.value.telegramOn) {
            val text = Notifications.title(rule, event) + "\n" + Notifications.body(event)
            io.launch { sendTelegram(text) }
        }
    }

    suspend fun sendTelegram(text: String): Boolean {
        val s = settings.value
        return try {
            telegram.send(s.telegramToken, s.telegramChatId, text)
            lastTelegramError = null
            true
        } catch (e: Exception) {
            lastTelegramError = e.message ?: "failed"
            false
        }
    }

    /** STOP was pressed on the alarm. */
    fun acknowledge() {
        unstopped = null
    }

    /** Called by the background service every tick: rings an unstopped alarm again (up to 5 times). */
    /** v1.21 — when an unstopped alarm should ring again (so the waker wakes for it). */
    fun reRingDueAt(): Long? {
        val u = unstopped ?: return null
        val every = settings.value.reRingMinutes
        if (every <= 0 || u.rings >= 5) return null
        return u.lastRing + every * 60L
    }

    fun maybeReRing(context: Context, nowSec: Long) {
        val u = unstopped ?: return
        val every = settings.value.reRingMinutes
        if (every <= 0 || u.rings >= 5) return
        if (nowSec - u.lastRing < every * 60L || quietNow()) return
        u.lastRing = nowSec
        u.rings++
        Notifications.alertFired(context, u.rule, u.event, alarm = true, ringSeconds = settings.value.ringSeconds)
    }
}
