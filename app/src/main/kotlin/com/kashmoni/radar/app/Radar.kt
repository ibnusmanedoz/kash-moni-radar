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
import kotlinx.coroutines.launch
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
