package com.kashmoni.radar.data.feed

import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A feed failed in a way worth showing to the user ("Deriv says: market is closed", "HTTP 451", …). */
class FeedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** One line of the "Check data feeds" screen. */
data class FeedCheck(val source: String, val ok: Boolean, val detail: String)

private typealias Fetch = suspend () -> List<Candle>

/**
 * Public market data for every instrument. No API keys, no accounts. Every market has more than
 * one source, tried in order, because exchanges block some regions and endpoints move:
 *
 *  - crypto spot    Binance api → Binance data mirror → Bybit spot
 *  - crypto perps   Binance fapi → Bybit linear
 *  - Deriv          new public WebSocket → legacy derivws → legacy binaryws
 *
 * Candles come back oldest-first; the last one is usually the bar that is still forming.
 */
class MarketData(
    private val client: OkHttpClient = defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private class Cached(val at: Long, val series: CandleSeries)
    private val cache = ConcurrentHashMap<String, Cached>()

    /** Index into [DERIV_ENDPOINTS] that worked last, tried first next time. */
    @Volatile private var derivPreferred = 0

    suspend fun candles(instrument: Instrument, timeframeMin: Int, limit: Int = 300, maxAgeSec: Long = 0): CandleSeries {
        val key = "${instrument.symbol}|$timeframeMin|$limit"
        val now = System.currentTimeMillis() / 1000
        cache[key]?.let { if (maxAgeSec > 0 && now - it.at <= maxAgeSec) return it.series }
        val sym = instrument.feedSymbol
        val bars = when (instrument.feed) {
            FeedId.BINANCE_SPOT -> firstWorking(
                listOf(
                    "Binance" to suspend { binance("https://api.binance.com", "/api/v3/klines", sym, timeframeMin, limit) },
                    "Binance mirror" to suspend { binance("https://data-api.binance.vision", "/api/v3/klines", sym, timeframeMin, limit) },
                    "Bybit" to suspend { bybit("spot", sym, timeframeMin, limit) },
                    "OKX" to suspend { okx(okxSpotId(sym), timeframeMin, limit) },
                ),
            )
            FeedId.BINANCE_FUTURES -> firstWorking(
                listOf(
                    "Binance futures" to suspend { binance("https://fapi.binance.com", "/fapi/v1/klines", sym, timeframeMin, limit) },
                    "Bybit perps" to suspend { bybit("linear", sym, timeframeMin, limit) },
                    "OKX perps" to suspend { okx(okxSpotId(sym) + "-SWAP", timeframeMin, limit) },
                ),
            )
            FeedId.DERIV -> deriv(sym, timeframeMin, limit)
        }
        if (bars.isEmpty()) throw FeedException("${instrument.symbol}: no candles returned")
        val series = CandleSeries(instrument.symbol, timeframeMin, bars.sortedBy { it.timeSec })
        cache[key] = Cached(now, series)
        return series
    }

    /** Tests every source on its own — what the "Check data feeds" screen shows. */
    suspend fun diagnose(): List<FeedCheck> {
        val tf = 15
        val checks = ArrayList<Pair<String, Fetch>>()
        checks += "Binance spot · api.binance.com" to suspend { binance("https://api.binance.com", "/api/v3/klines", "BTCUSDT", tf, 5) }
        checks += "Binance spot · data-api.binance.vision" to suspend { binance("https://data-api.binance.vision", "/api/v3/klines", "BTCUSDT", tf, 5) }
        checks += "Bybit spot" to suspend { bybit("spot", "BTCUSDT", tf, 5) }
        checks += "Binance futures · fapi.binance.com" to suspend { binance("https://fapi.binance.com", "/fapi/v1/klines", "BTCUSDT", tf, 5) }
        checks += "Bybit perpetuals" to suspend { bybit("linear", "BTCUSDT", tf, 5) }
        checks += "OKX spot" to suspend { okx("BTC-USDT", tf, 5) }
        checks += "OKX perpetuals" to suspend { okx("BTC-USDT-SWAP", tf, 5) }
        for (ep in DERIV_ENDPOINTS) checks += "Deriv ${ep.label} · R_50" to suspend { derivOnce(ep, "R_50", tf, 5) }
        checks += "Deriv · EURUSD" to suspend { deriv("frxEURUSD", tf, 5) }
        checks += "Deriv · XAUUSD" to suspend { deriv("frxXAUUSD", tf, 5) }
        return checks.map { (name, fetch) ->
            try {
                val bars = fetch()
                val last = bars.maxByOrNull { it.timeSec }
                FeedCheck(name, bars.isNotEmpty(), if (last != null) "OK · last price ${last.close}" else "empty reply")
            } catch (e: Exception) {
                FeedCheck(name, false, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun firstWorking(sources: List<Pair<String, Fetch>>): List<Candle> {
        val errors = ArrayList<String>()
        for ((name, fetch) in sources) {
            try {
                val bars = fetch()
                if (bars.isNotEmpty()) return bars
                errors += "$name: empty"
            } catch (e: Exception) {
                errors += "$name: ${e.message?.take(80)}"
            }
        }
        throw FeedException(errors.joinToString(" · "))
    }

    // ------------------------------------------------------------------------------- HTTP

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw FeedException("HTTP ${resp.code} ${body.take(100)}")
            body
        }
    }

    // ------------------------------------------------------------------------------- Binance

    private suspend fun binance(host: String, path: String, symbol: String, tf: Int, limit: Int): List<Candle> {
        val interval = Timeframe.of(tf).label     // 1m 5m 15m 30m 1h 4h 1d — Binance's own names
        val body = getJson("$host$path?symbol=$symbol&interval=$interval&limit=${limit.coerceIn(2, 1000)}")
        return json.parseToJsonElement(body).jsonArray.map { row ->
            val a = row.jsonArray
            Candle(
                timeSec = a[0].jsonPrimitive.long / 1000,
                open = a[1].jsonPrimitive.content.toDouble(),
                high = a[2].jsonPrimitive.content.toDouble(),
                low = a[3].jsonPrimitive.content.toDouble(),
                close = a[4].jsonPrimitive.content.toDouble(),
                volume = a[5].jsonPrimitive.content.toDouble(),
            )
        }
    }

    // ------------------------------------------------------------------------------- Bybit

    private suspend fun bybit(category: String, symbol: String, tf: Int, limit: Int): List<Candle> {
        val interval = if (tf >= 1440) "D" else tf.toString()
        val body = getJson(
            "https://api.bybit.com/v5/market/kline?category=$category&symbol=$symbol&interval=$interval&limit=${limit.coerceIn(2, 1000)}",
        )
        val root = json.parseToJsonElement(body).jsonObject
        val code = root["retCode"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0) throw FeedException("Bybit: ${root["retMsg"]?.jsonPrimitive?.content ?: "error $code"}")
        val list = root["result"]?.jsonObject?.get("list")?.jsonArray.orEmpty()
        return list.map { row ->
            val a = row.jsonArray
            Candle(
                timeSec = a[0].jsonPrimitive.content.toLong() / 1000,
                open = a[1].jsonPrimitive.content.toDouble(),
                high = a[2].jsonPrimitive.content.toDouble(),
                low = a[3].jsonPrimitive.content.toDouble(),
                close = a[4].jsonPrimitive.content.toDouble(),
                volume = a[5].jsonPrimitive.content.toDouble(),
            )
        }.sortedBy { it.timeSec }        // Bybit returns newest first
    }

    // ------------------------------------------------------------------------------- OKX

    /** BTCUSDT → BTC-USDT (OKX instrument id; perps add "-SWAP"). */
    private fun okxSpotId(symbol: String): String {
        val quote = listOf("USDT", "USDC", "BTC", "ETH").firstOrNull { symbol.endsWith(it) && symbol.length > it.length } ?: "USDT"
        return symbol.removeSuffix(quote) + "-" + quote
    }

    private suspend fun okx(instId: String, tf: Int, limit: Int): List<Candle> {
        val bar = when (tf) {
            1 -> "1m"; 5 -> "5m"; 15 -> "15m"; 30 -> "30m"; 60 -> "1H"; 240 -> "4H"; else -> "1Dutc"
        }
        val body = getJson("https://www.okx.com/api/v5/market/candles?instId=$instId&bar=$bar&limit=${limit.coerceIn(2, 300)}")
        val root = json.parseToJsonElement(body).jsonObject
        val code = root["code"]?.jsonPrimitive?.content ?: "?"
        if (code != "0") throw FeedException("OKX: ${root["msg"]?.jsonPrimitive?.content ?: "error $code"}")
        return root["data"]?.jsonArray.orEmpty().map { row ->
            val a = row.jsonArray
            Candle(
                timeSec = a[0].jsonPrimitive.content.toLong() / 1000,
                open = a[1].jsonPrimitive.content.toDouble(),
                high = a[2].jsonPrimitive.content.toDouble(),
                low = a[3].jsonPrimitive.content.toDouble(),
                close = a[4].jsonPrimitive.content.toDouble(),
                volume = a[5].jsonPrimitive.content.toDouble(),
            )
        }.sortedBy { it.timeSec }        // OKX returns newest first
    }

    // ------------------------------------------------------------------------------- Deriv

    private class DerivEndpoint(val label: String, val url: String)

    private suspend fun deriv(symbol: String, tf: Int, limit: Int): List<Candle> {
        val order = DERIV_ENDPOINTS.indices.sortedBy { if (it == derivPreferred) -1 else it }
        val errors = ArrayList<String>()
        for (i in order) {
            try {
                val bars = derivOnce(DERIV_ENDPOINTS[i], symbol, tf, limit)
                derivPreferred = i
                return bars
            } catch (e: FeedException) {
                // A real answer from Deriv ("market closed", "unknown symbol") won't change on another endpoint.
                if (e.message?.startsWith("Deriv says") == true) throw e
                errors += "${DERIV_ENDPOINTS[i].label}: ${e.message?.take(80)}"
            }
        }
        throw FeedException("Deriv unreachable — " + errors.joinToString(" · "))
    }

    private suspend fun derivOnce(ep: DerivEndpoint, symbol: String, tf: Int, limit: Int): List<Candle> {
        val reqId = 7
        val request = buildJsonObject {
            put("ticks_history", symbol)
            put("adjust_start_time", 1)
            put("count", limit.coerceIn(2, 5000))
            put("end", "latest")
            put("style", "candles")
            put("granularity", tf * 60)
            put("req_id", reqId)
        }.toString()

        return try {
            withTimeout(12_000) {
                suspendCancellableCoroutine<List<Candle>> { cont ->
                    val done = AtomicBoolean(false)
                    fun finish(ws: WebSocket, block: () -> Unit) {
                        if (done.compareAndSet(false, true)) {
                            block()
                            ws.close(1000, null)
                        }
                    }
                    val ws = client.newWebSocket(
                        Request.Builder().url(ep.url).build(),
                        object : WebSocketListener() {
                            override fun onOpen(webSocket: WebSocket, response: Response) {
                                webSocket.send(request)
                            }

                            override fun onMessage(webSocket: WebSocket, text: String) {
                                val msg = try {
                                    json.parseToJsonElement(text).jsonObject
                                } catch (e: Exception) {
                                    return
                                }
                                // Ignore greetings and replies to anything but our request.
                                if (msg["req_id"]?.jsonPrimitive?.intOrNull != reqId) return
                                val err = msg["error"] as? JsonObject
                                if (err != null) {
                                    val m = err["message"]?.jsonPrimitive?.content ?: "unknown error"
                                    finish(webSocket) { cont.resumeWithException(FeedException("Deriv says: $m ($symbol)")) }
                                    return
                                }
                                val candles = msg["candles"]?.jsonArray ?: return
                                val parsed = try {
                                    candles.map { el ->
                                        val o = el.jsonObject
                                        Candle(
                                            timeSec = o.getValue("epoch").jsonPrimitive.long,
                                            open = o.getValue("open").jsonPrimitive.double,
                                            high = o.getValue("high").jsonPrimitive.double,
                                            low = o.getValue("low").jsonPrimitive.double,
                                            close = o.getValue("close").jsonPrimitive.double,
                                        )
                                    }
                                } catch (e: Exception) {
                                    finish(webSocket) { cont.resumeWithException(FeedException("unreadable candles", e)) }
                                    return
                                }
                                finish(webSocket) { cont.resume(parsed) }
                            }

                            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                                val why = response?.let { "HTTP ${it.code}" } ?: (t.message ?: t.javaClass.simpleName)
                                if (done.compareAndSet(false, true)) cont.resumeWithException(FeedException(why, t))
                            }

                            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                                if (done.compareAndSet(false, true)) cont.resumeWithException(FeedException("closed $code $reason"))
                            }
                        },
                    )
                    cont.invokeOnCancellation { ws.cancel() }
                }
            }
        } catch (e: TimeoutCancellationException) {
            throw FeedException("no reply in 12 s")
        }
    }

    companion object {
        private val DERIV_ENDPOINTS = listOf(
            DerivEndpoint("public api.derivws.com", "wss://api.derivws.com/trading/v1/options/ws/public"),
            DerivEndpoint("ws.derivws.com", "wss://ws.derivws.com/websockets/v3?app_id=1089"),
            DerivEndpoint("ws.binaryws.com", "wss://ws.binaryws.com/websockets/v3?app_id=1089"),
        )

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .dns(FallbackDns())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/**
 * Uses the phone's normal DNS first. Only when that can't find a host ("Unable to resolve host" —
 * some networks don't resolve exchange domains) it asks Cloudflare, then Google, over HTTPS.
 */
private class FallbackDns : Dns {
    private val bootstrap = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val resolvers: List<Dns> = listOf(
        DnsOverHttps.Builder().client(bootstrap)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            .build(),
        DnsOverHttps.Builder().client(bootstrap)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            .build(),
    )

    override fun lookup(hostname: String): List<InetAddress> {
        try {
            return Dns.SYSTEM.lookup(hostname)
        } catch (e: UnknownHostException) {
            for (r in resolvers) {
                try {
                    val found = r.lookup(hostname)
                    if (found.isNotEmpty()) return found
                } catch (ignored: Exception) {
                }
            }
            throw e
        }
    }
}
