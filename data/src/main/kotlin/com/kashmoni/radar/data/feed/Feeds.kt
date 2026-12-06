package com.kashmoni.radar.data.feed

import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A feed failed in a way worth showing to the user ("Deriv: market is closed", "HTTP 451", …). */
class FeedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Public market data for every instrument. No API keys, no accounts:
 *  - Binance spot    REST api/v3/klines   (falls back to data-api.binance.vision)
 *  - Binance futures REST fapi/v1/klines
 *  - Deriv           WebSocket ticks_history (forex, metals, synthetics)
 *
 * Candles come back oldest-first; the last one is usually the bar that is still forming.
 */
class MarketData(
    private val client: OkHttpClient = defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private class Cached(val at: Long, val series: CandleSeries)
    private val cache = ConcurrentHashMap<String, Cached>()

    /**
     * Candles for [instrument] on [timeframeMin]. [maxAgeSec] lets the UI reuse a very recent
     * fetch instead of hitting the network again; the alert engine passes 0 to always get fresh data.
     */
    suspend fun candles(instrument: Instrument, timeframeMin: Int, limit: Int = 300, maxAgeSec: Long = 0): CandleSeries {
        val key = "${instrument.symbol}|$timeframeMin|$limit"
        val now = System.currentTimeMillis() / 1000
        cache[key]?.let { if (maxAgeSec > 0 && now - it.at <= maxAgeSec) return it.series }
        val bars = when (instrument.feed) {
            FeedId.BINANCE_SPOT -> binance(SPOT_HOSTS, "/api/v3/klines", instrument.feedSymbol, timeframeMin, limit)
            FeedId.BINANCE_FUTURES -> binance(FUTURES_HOSTS, "/fapi/v1/klines", instrument.feedSymbol, timeframeMin, limit)
            FeedId.DERIV -> deriv(instrument.feedSymbol, timeframeMin, limit)
        }
        if (bars.isEmpty()) throw FeedException("${instrument.symbol}: no candles returned")
        val series = CandleSeries(instrument.symbol, timeframeMin, bars)
        cache[key] = Cached(now, series)
        return series
    }

    // ------------------------------------------------------------------------------- Binance

    private suspend fun binance(hosts: List<String>, path: String, symbol: String, tf: Int, limit: Int): List<Candle> =
        withContext(Dispatchers.IO) {
            val interval = Timeframe.of(tf).label     // 1m 5m 15m 30m 1h 4h 1d — Binance's own names
            var last: Exception? = null
            for (host in hosts) {
                val url = "$host$path?symbol=$symbol&interval=$interval&limit=${limit.coerceIn(2, 1000)}"
                try {
                    client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) throw FeedException("Binance HTTP ${resp.code} for $symbol: ${body.take(120)}")
                        return@withContext json.parseToJsonElement(body).jsonArray.map { row ->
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
                } catch (e: Exception) {
                    last = e
                }
            }
            throw (last as? FeedException) ?: FeedException("Binance unreachable for $symbol: ${last?.message}", last)
        }

    // ------------------------------------------------------------------------------- Deriv

    private suspend fun deriv(symbol: String, tf: Int, limit: Int): List<Candle> = withTimeout(20_000) {
        val request = buildJsonObject {
            put("ticks_history", symbol)
            put("adjust_start_time", 1)
            put("count", limit.coerceIn(2, 5000))
            put("end", "latest")
            put("style", "candles")
            put("granularity", tf * 60)
        }.toString()

        suspendCancellableCoroutine<List<Candle>> { cont ->
            val done = AtomicBoolean(false)
            val ws = client.newWebSocket(
                Request.Builder().url(DERIV_WS).build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(request)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (!done.compareAndSet(false, true)) return
                        try {
                            val msg = json.parseToJsonElement(text).jsonObject
                            val err = msg["error"] as? JsonObject
                            if (err != null) {
                                val m = err["message"]?.jsonPrimitive?.content ?: "unknown error"
                                cont.resumeWithException(FeedException("Deriv: $m ($symbol)"))
                            } else {
                                val candles = msg["candles"]?.jsonArray.orEmpty().map { el ->
                                    val o = el.jsonObject
                                    Candle(
                                        timeSec = o.getValue("epoch").jsonPrimitive.long,
                                        open = o.getValue("open").jsonPrimitive.double,
                                        high = o.getValue("high").jsonPrimitive.double,
                                        low = o.getValue("low").jsonPrimitive.double,
                                        close = o.getValue("close").jsonPrimitive.double,
                                    )
                                }
                                cont.resume(candles)
                            }
                        } catch (e: Exception) {
                            cont.resumeWithException(FeedException("Deriv: unreadable reply for $symbol", e))
                        } finally {
                            webSocket.close(1000, null)
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (done.compareAndSet(false, true)) {
                            cont.resumeWithException(FeedException("Deriv unreachable: ${t.message}", t))
                        }
                    }
                },
            )
            cont.invokeOnCancellation { ws.cancel() }
        }
    }

    companion object {
        private val SPOT_HOSTS = listOf("https://api.binance.com", "https://data-api.binance.vision")
        private val FUTURES_HOSTS = listOf("https://fapi.binance.com")
        private const val DERIV_WS = "wss://ws.derivws.com/websockets/v3?app_id=1089"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
