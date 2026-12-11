package com.kashmoni.radar.data.feed

import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import okhttp3.WebSocket
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** A feed failed in a way worth showing to the user ("Deriv says: market is closed", "HTTP 451", …). */
class FeedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** One line of the "Check data feeds" screen. */
data class FeedCheck(val source: String, val ok: Boolean, val detail: String)

private typealias Fetch = suspend () -> List<Candle>

/**
 * Public market data for every instrument. No API keys, no accounts. Every market has more than
 * one source, tried in order, because exchanges block some regions and endpoints move:
 *
 *  - crypto spot    Binance api → Binance data mirror → Bybit → OKX
 *  - crypto perps   Binance fapi → Bybit → OKX
 *  - Deriv          public WebSocket (one shared connection)
 *
 * Candles come back oldest-first; the last one is usually the bar that is still forming.
 */
class MarketData(
    private val client: OkHttpClient = defaultClient(),
    /**
     * v2.0 — the server runs many users' alerts on the same markets: a fetch younger than this is
     * reused (one download per market per wake-up). 0 on the phone = unchanged behaviour.
     */
    private val minCacheSec: Long = 0,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private class Cached(val at: Long, val series: CandleSeries)
    private val cache = ConcurrentHashMap<String, Cached>()

    suspend fun candles(instrument: Instrument, timeframeMin: Int, limit: Int = 300, maxAgeSec: Long = 0): CandleSeries {
        val key = "${instrument.symbol}|$timeframeMin|$limit"
        val now = System.currentTimeMillis() / 1000
        val age = maxOf(maxAgeSec, minCacheSec)
        cache[key]?.let { if (age > 0 && now - it.at <= age) return it.series }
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
            // v2.2 — Bybit-first instruments (gold/silver USDT perps). Binance has no such futures,
            // so Bybit leads and Binance is only the back-up.
            FeedId.BYBIT -> firstWorking(
                listOf(
                    "Bybit perps" to suspend { bybit("linear", sym, timeframeMin, limit) },
                    "Binance futures" to suspend { binance("https://fapi.binance.com", "/fapi/v1/klines", sym, timeframeMin, limit) },
                ),
            )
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
        checks += "Deriv · R_50 (synthetics)" to suspend { deriv("R_50", tf, 5) }
        checks += "Deriv · EURUSD" to suspend { deriv("frxEURUSD", tf, 5) }
        checks += "Deriv · XAUUSD" to suspend { deriv("frxXAUUSD", tf, 5) }
        checks += "Bybit · XAUUSDT perp (gold)" to suspend { bybit("linear", "XAUUSDT", tf, 5) }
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

    /**
     * Fetches up to [limit] bars in pages of [pageMax], walking back in time — exchanges cap one
     * request at 1000 (OKX 300) bars, strategy tests want 3000.
     */
    private suspend fun paged(limit: Int, pageMax: Int, fetch: suspend (n: Int, endMs: Long?) -> List<Candle>): List<Candle> {
        var out = emptyList<Candle>()
        var end: Long? = null
        var pages = 0
        while (out.size < limit && pages < 12) {
            val n = minOf(pageMax, limit - out.size)
            val first = out.firstOrNull()?.timeSec
            val page = fetch(n, end).sortedBy { it.timeSec }.filter { first == null || it.timeSec < first }
            pages++
            if (page.isEmpty()) break
            out = page + out
            end = page.first().timeSec * 1000 - 1
            if (page.size < n) break
        }
        return out
    }

    private suspend fun binance(host: String, path: String, symbol: String, tf: Int, limit: Int): List<Candle> =
        paged(limit.coerceAtLeast(2), 1000) { n, endMs -> binancePage(host, path, symbol, tf, n, endMs) }

    private suspend fun binancePage(host: String, path: String, symbol: String, tf: Int, limit: Int, endMs: Long?): List<Candle> {
        val interval = Timeframe.of(tf).label     // 1m 5m 15m 30m 1h 4h 1d — Binance's own names
        val end = endMs?.let { "&endTime=$it" } ?: ""
        val body = getJson("$host$path?symbol=$symbol&interval=$interval&limit=${limit.coerceIn(2, 1000)}$end")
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

    private suspend fun bybit(category: String, symbol: String, tf: Int, limit: Int): List<Candle> =
        paged(limit.coerceAtLeast(2), 1000) { n, endMs -> bybitPage(category, symbol, tf, n, endMs) }

    private suspend fun bybitPage(category: String, symbol: String, tf: Int, limit: Int, endMs: Long?): List<Candle> {
        val interval = if (tf >= 1440) "D" else tf.toString()
        val end = endMs?.let { "&end=$it" } ?: ""
        val body = getJson(
            "https://api.bybit.com/v5/market/kline?category=$category&symbol=$symbol&interval=$interval&limit=${limit.coerceIn(2, 1000)}$end",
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

    private suspend fun okx(instId: String, tf: Int, limit: Int): List<Candle> =
        paged(limit.coerceAtLeast(2), 300) { n, endMs -> okxPage(instId, tf, n, endMs) }

    private suspend fun okxPage(instId: String, tf: Int, limit: Int, endMs: Long?): List<Candle> {
        val bar = when (tf) {
            1 -> "1m"; 5 -> "5m"; 15 -> "15m"; 30 -> "30m"; 60 -> "1H"; 240 -> "4H"; else -> "1Dutc"
        }
        val after = endMs?.let { "&after=${it + 1}" } ?: ""     // OKX: records earlier than this ts
        val body = getJson("https://www.okx.com/api/v5/market/candles?instId=$instId&bar=$bar&limit=${limit.coerceIn(2, 300)}$after")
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

    /** One shared connection to Deriv's public market-data WebSocket (the old v3 addresses now return HTTP 520). */
    private val derivSocket = DerivSocket(client, DERIV_PUBLIC_WS)

    /**
     * Every symbol Deriv serves right now (its `active_symbols` list). The app hides Deriv markets
     * that aren't on it, so a code Deriv doesn't (or no longer) serves never shows an empty chart.
     * Reads both the new API's `underlying_symbol` and the legacy `symbol` field.
     */
    suspend fun derivActiveSymbols(): Set<String> {
        val msg = derivSocket.request { reqId ->
            buildJsonObject {
                put("active_symbols", "brief")
                put("req_id", reqId)
            }.toString()
        }
        val err = msg["error"] as? JsonObject
        if (err != null) throw FeedException("Deriv says: ${err["message"]?.jsonPrimitive?.content ?: "unknown error"}")
        return msg["active_symbols"]?.jsonArray.orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            (o["underlying_symbol"] ?: o["symbol"])?.jsonPrimitive?.content
        }.toSet()
    }

    private suspend fun deriv(symbol: String, tf: Int, limit: Int): List<Candle> {
        val msg = derivSocket.request { reqId ->
            buildJsonObject {
                put("ticks_history", symbol)
                put("adjust_start_time", 1)
                put("count", limit.coerceIn(2, 5000))
                put("end", "latest")
                put("style", "candles")
                put("granularity", tf * 60)
                put("req_id", reqId)
            }.toString()
        }
        val err = msg["error"] as? JsonObject
        if (err != null) {
            val m = err["message"]?.jsonPrimitive?.content ?: "unknown error"
            throw FeedException("Deriv says: $m ($symbol)")
        }
        val candles = msg["candles"]?.jsonArray ?: throw FeedException("Deriv: reply without candles ($symbol)")
        return candles.map { el ->
            val o = el.jsonObject
            Candle(
                timeSec = o.getValue("epoch").jsonPrimitive.long,
                open = o.getValue("open").jsonPrimitive.double,
                high = o.getValue("high").jsonPrimitive.double,
                low = o.getValue("low").jsonPrimitive.double,
                close = o.getValue("close").jsonPrimitive.double,
            )
        }
    }

    companion object {
        private const val DERIV_PUBLIC_WS = "wss://api.derivws.com/trading/v1/options/ws/public"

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
