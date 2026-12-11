package com.kashmoni.radar.server

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AlertText
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.WakePlan
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.data.engine.AlertEngine
import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.feed.NewsFeed
import com.kashmoni.radar.data.store.AlertStore
import com.kashmoni.radar.data.store.FireLogStore
import com.kashmoni.radar.data.store.SettingsStore
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs every eligible user's alerts with the same [AlertEngine] the phone uses, waking only at the
 * candle closes their alerts need ([WakePlan]), and sends each fire to the user's Telegram chat.
 * Market data is shared: one download per market per wake-up ([MarketData] minCacheSec).
 */
class Runner(
    private val users: Users,
    private val bot: Bot,
    private val market: MarketData,
    private val news: NewsFeed?,
    private val beta: Boolean,
    /** Installs that are always Pro (the owner, testers): RADAR_PRO_USERS=id1,id2 */
    private val alwaysPro: Set<String> = emptySet(),
) {
    class Slot(val alerts: AlertStore, val log: FireLogStore, val settings: SettingsStore, val engine: AlertEngine) {
        @Volatile var lastCheck: Long = 0
        val readySent = HashMap<String, String>()
    }

    private val slots = ConcurrentHashMap<String, Slot>()
    @Volatile var lastLoopAt: Long = 0

    fun isPro(u: User, now: Long = nowSec()): Boolean =
        beta || u.id in alwaysPro || (u.pro && (u.proUntil == 0L || u.proUntil > now))
    fun eligible(u: User): Boolean = isPro(u) && u.active && u.telegramChatId != null

    fun slot(userId: String): Slot = slots.getOrPut(userId) {
        val dir = users.dir(userId)
        val alerts = AlertStore(File(dir, "alerts.json"))
        val log = FireLogStore(File(dir, "fires.json"), cap = 300)
        val settings = SettingsStore(File(dir, "settings.json"))
        val engine = AlertEngine(market, alerts, log, settings, news) { rule, ev -> deliver(userId, rule, ev) }
        engine.setRunning(true)
        Slot(alerts, log, settings, engine)
    }

    private fun deliver(userId: String, rule: AlertRule, ev: FireEvent) {
        val chat = users.get(userId)?.telegramChatId ?: return
        bot.send(chat, AlertText.message(rule, ev) + "\n\nNot financial advice.")
    }

    fun status(u: User): String {
        val s = slot(u.id)
        val n = s.alerts.rules.value.count { it.enabled }
        val fmt = SimpleDateFormat("HH:mm 'UTC'").apply { timeZone = TimeZone.getTimeZone("UTC") }
        val last = if (s.lastCheck > 0) fmt.format(Date(s.lastCheck * 1000)) else "not yet"
        val state = when {
            !isPro(u) -> "⚠️ Pro is not active — server alerts are off."
            !u.active -> "⏸ Paused (/resume to start)."
            n == 0 -> "No alerts switched on in the app yet."
            else -> "▶️ Running."
        }
        return "$state\nWatching $n alert${if (n == 1) "" else "s"} · last check $last"
    }

    /** Runs forever. */
    fun loop() {
        Bot.Status.of = { u -> status(u) }
        while (true) {
            val now = nowSec()
            lastLoopAt = now
            val active = users.all().filter { eligible(it) }
            for (u in active) {
                val s = slot(u.id)
                try {
                    runBlocking { s.engine.tick(now) }
                    s.lastCheck = now
                    sendReady(u, s)
                } catch (e: Exception) {
                    System.err.println("tick ${u.id}: ${e.message}")
                }
            }
            // sleep until the next candle close any active user needs (at most a minute, so new
            // users and changed alerts are picked up quickly)
            var next = now + 60
            for (u in active) {
                val s = slot(u.id)
                WakePlan.nextWake(now, s.alerts.rules.value, s.settings.value.alertTfs)?.let { if (it < next) next = it }
            }
            val sleepMs = ((next - nowSec()) * 1000).coerceIn(2_000, 60_000)
            Thread.sleep(sleepMs)
        }
    }

    /** "Getting ready" notices as silent Telegram messages (once per alert and missing step). */
    private fun sendReady(u: User, s: Slot) {
        if (!s.settings.value.readyNotices) return
        val chat = u.telegramChatId ?: return
        val now = s.engine.upcoming.value.associateBy { it.ruleId }
        s.readySent.keys.retainAll(now.keys)
        for ((id, r) in now) {
            val key = r.waiting + "|" + r.met.size
            if (s.readySent[id] == key) continue
            s.readySent[id] = key
            val text = "⏳ ${r.direction.prefix} ${r.symbol} ${Timeframe.of(r.timeframeMin).label} · ${r.ruleName}\n" +
                r.met.joinToString("\n") { "✓ $it" } + "\n⏳ waiting for: ${r.waiting}"
            bot.send(chat, text, silent = true)
        }
    }

    fun forget(userId: String) {
        slots.remove(userId)?.engine?.setRunning(false)
    }

    companion object {
        fun nowSec() = System.currentTimeMillis() / 1000
    }
}
