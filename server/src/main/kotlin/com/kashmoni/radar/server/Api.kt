package com.kashmoni.radar.server

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AppSettings
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.RadarJson
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.kashmoni.radar.core.server.ActiveBody
import com.kashmoni.radar.core.server.CandleReply
import com.kashmoni.radar.core.server.MeReply
import com.kashmoni.radar.core.server.OkReply
import com.kashmoni.radar.core.server.RegisterReply
import com.kashmoni.radar.core.server.SyncBody
import com.kashmoni.radar.core.server.SyncReply
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * The small JSON API the app talks to (behind Caddy's HTTPS on the server).
 *   POST /v1/register        → new user (token shown once)
 *   GET  /v1/me              → link + server-alert state
 *   PUT  /v1/alerts          → replace this user's alerts (and the settings they use)
 *   POST /v1/active          → pause / resume server alerts
 *   GET  /v1/fires?since=sec → alerts the server fired (the app copies them into its Journal)
 *   POST /v1/test            → a test message to the user's Telegram
 *   GET  /v1/candles         → cached bars for the chart tab (public, no token: market data only)
 *   GET  /privacy, /health
 *
 * v2.1 — the /v1/pro endpoint (Google Play subscription) is gone; server alerts are free.
 * v2.3 — /v1/candles: the app's chart reads bars from here, so the chart, the scanner and the
 *        server's own alerts all see the same cached bars.
 */
class Api(
    private val users: Users,
    private val runner: Runner,
    private val bot: Bot,
    private val candles: CandleService,
) {
    private val registers = ConcurrentHashMap<String, MutableList<Long>>()

    fun start(port: Int) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 64)
        server.executor = Executors.newFixedThreadPool(4)
        server.createContext("/") { ex ->
            try {
                route(ex)
            } catch (e: Exception) {
                reply(ex, 500, RadarJson.encodeToString(OkReply.serializer(), OkReply(false, "server error")))
            } finally {
                ex.close()
            }
        }
        server.start()
    }

    private fun route(ex: HttpExchange) {
        val path = ex.requestURI.path
        val m = ex.requestMethod
        when {
            path == "/health" -> reply(ex, 200, "ok", "text/plain")
            path == "/privacy" || path == "/" -> reply(ex, 200, privacyHtml, "text/html; charset=utf-8")
            path == "/v1/register" && m == "POST" -> register(ex)
            path == "/v1/candles" && m == "GET" -> candleBars(ex)
            path.startsWith("/v1/") -> {
                val u = auth(ex) ?: return reply(ex, 401, err("not registered"))
                users.update(u.id) { it.copy(lastSeen = Runner.nowSec()) }
                when {
                    path == "/v1/me" && m == "GET" -> me(ex, users.get(u.id)!!)
                    path == "/v1/alerts" && m == "PUT" -> sync(ex, u)
                    path == "/v1/active" && m == "POST" -> active(ex, u)
                    path == "/v1/fires" && m == "GET" -> fires(ex, u)
                    path == "/v1/test" && m == "POST" -> test(ex, u)
                    else -> reply(ex, 404, err("unknown"))
                }
            }
            else -> reply(ex, 404, err("unknown"))
        }
    }

    private fun register(ex: HttpExchange) {
        // at most 10 new users per address per hour (keeps scripts from filling the disk)
        val ip = ex.requestHeaders.getFirst("X-Forwarded-For")?.split(",")?.first()?.trim() ?: ex.remoteAddress.address.hostAddress
        val now = Runner.nowSec()
        val list = registers.getOrPut(ip) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > 3600 }
            if (list.size >= 10) return reply(ex, 429, err("too many"))
            list += now
        }
        val (u, token) = users.create(now)
        reply(ex, 200, RadarJson.encodeToString(RegisterReply.serializer(), RegisterReply(u.id, token, bot.linkUrl(u))))
    }

    private fun me(ex: HttpExchange, u: User) {
        val s = runner.slot(u.id)
        // pro/beta are always true since v2.1 — they only exist for app builds that still had the
        // Play paywall (see MeReply). Nothing in Radar 2.1 reads them.
        val r = MeReply(
            userId = u.id, linked = u.telegramChatId != null, linkUrl = bot.linkUrl(u), pro = true,
            active = u.active, alerts = s.alerts.rules.value.count { it.enabled }, lastCheckAt = s.lastCheck,
            beta = true, proUntil = 0,
        )
        reply(ex, 200, RadarJson.encodeToString(MeReply.serializer(), r))
    }

    private fun sync(ex: HttpExchange, u: User) {
        val body = RadarJson.decodeFromString(SyncBody.serializer(), read(ex))
        val s = runner.slot(u.id)
        // phone-only things are not needed on the server and never stored there
        val rules = body.rules.take(200)
        val keep = rules.map { it.id }.toSet()
        s.alerts.rules.value.filter { it.id !in keep }.forEach { s.alerts.delete(it.id) }
        s.alerts.importAll(rules)
        body.settings?.let { st -> s.settings.update { st.copy(telegramToken = "", telegramChatId = "") } }
        reply(ex, 200, RadarJson.encodeToString(SyncReply.serializer(), SyncReply(true, rules.count { it.enabled }, runner.eligible(users.get(u.id)!!))))
    }

    private fun active(ex: HttpExchange, u: User) {
        val body = RadarJson.decodeFromString(ActiveBody.serializer(), read(ex))
        users.update(u.id) { it.copy(active = body.active) }
        reply(ex, 200, RadarJson.encodeToString(OkReply.serializer(), OkReply(true)))
    }

    private fun fires(ex: HttpExchange, u: User) {
        val since = ex.requestURI.query?.split("&")?.firstOrNull { it.startsWith("since=") }?.substringAfter("=")?.toLongOrNull() ?: 0
        val list = runner.slot(u.id).log.events.value.filter { it.firedAt > since }.take(100)
        reply(ex, 200, RadarJson.encodeToString(ListSerializer(FireEvent.serializer()), list))
    }

    private fun test(ex: HttpExchange, u: User) {
        val chat = users.get(u.id)?.telegramChatId ?: return reply(ex, 200, RadarJson.encodeToString(OkReply.serializer(), OkReply(false, "Telegram not connected")))
        val ok = bot.send(chat, "🔔 Test from Kash Moni Radar — server alerts will arrive here.")
        reply(ex, 200, RadarJson.encodeToString(OkReply.serializer(), OkReply(ok, if (ok) "sent" else bot.lastError.orEmpty())))
    }

    /**
     * v2.3 — GET /v1/candles?symbol=XAUUSDT&tf=H4&n=400
     *
     * Public on purpose: it is public market data, it carries no account and no token. The phone's
     * chart, the scanner and the server's own alert runner all read these bars, so they can't
     * disagree about what a bar closed at.
     */
    private fun candleBars(ex: HttpExchange) {
        val q = queryParams(ex)
        val symbol = q["symbol"].orEmpty().trim()
        val tf = q["tf"].orEmpty().trim().ifEmpty { "H4" }
        val n = q["n"]?.toIntOrNull()
        try {
            val body = runBlocking { candles.get(symbol, tf, n) }
            reply(ex, 200, RadarJson.encodeToString(CandleReply.serializer(), body))
        } catch (e: CandleError) {
            reply(ex, 400, err(e.message ?: "bad request"))
        } catch (e: Exception) {
            reply(ex, 502, err("market data unavailable: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    private fun queryParams(ex: HttpExchange): Map<String, String> =
        ex.requestURI.rawQuery?.split("&")?.mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null
            else URLDecoder.decode(part.substring(0, i), "UTF-8") to
                URLDecoder.decode(part.substring(i + 1), "UTF-8")
        }?.toMap().orEmpty()

    private fun auth(ex: HttpExchange): User? {
        val h = ex.requestHeaders.getFirst("Authorization") ?: return null
        if (!h.startsWith("Bearer ")) return null
        return users.byToken(h.removePrefix("Bearer ").trim())
    }

    private fun read(ex: HttpExchange): String {
        val bytes = ex.requestBody.readNBytes(512 * 1024 + 1)
        require(bytes.size <= 512 * 1024) { "too large" }
        return String(bytes, Charsets.UTF_8)
    }

    private fun err(msg: String) = RadarJson.encodeToString(OkReply.serializer(), OkReply(false, msg))

    private fun reply(ex: HttpExchange, code: Int, body: String, type: String = "application/json") {
        val b = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(code, b.size.toLong())
        ex.responseBody.use { it.write(b) }
    }

    private val privacyHtml: String by lazy {
        Api::class.java.getResourceAsStream("/privacy.html")?.readBytes()?.toString(Charsets.UTF_8) ?: "Privacy policy"
    }
}
