package com.kashmoni.radar.app.server

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AppSettings
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.RadarJson
import com.kashmoni.radar.core.server.ActiveBody
import com.kashmoni.radar.core.server.CandleReply
import com.kashmoni.radar.core.server.MeReply
import com.kashmoni.radar.core.server.OkReply
import com.kashmoni.radar.core.server.RegisterReply
import com.kashmoni.radar.core.server.SyncBody
import com.kashmoni.radar.core.server.SyncReply
import com.kashmoni.radar.data.feed.MarketData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** v2.1 — talks to the Radar server (free server alerts). All calls run on the IO dispatcher. */
class ServerClient(private val http: OkHttpClient = MarketData.defaultClient()) {

    class ServerException(msg: String) : Exception(msg)

    private val jsonType = "application/json".toMediaType()

    private suspend fun <T> call(
        base: String, method: String, path: String, token: String?, body: String?, out: KSerializer<T>,
    ): T = withContext(Dispatchers.IO) {
        if (base.isBlank()) throw ServerException("No server address set")
        val b = Request.Builder().url(base.trimEnd('/') + path)
        if (token != null) b.header("Authorization", "Bearer $token")
        when (method) {
            "GET" -> b.get()
            else -> b.method(method, (body ?: "{}").toRequestBody(jsonType))
        }
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code == 401) throw ServerException("not registered")
            if (!r.isSuccessful) throw ServerException("Server HTTP ${r.code}")
            RadarJson.decodeFromString(out, text)
        }
    }

    suspend fun register(base: String): RegisterReply = call(base, "POST", "/v1/register", null, "{}", RegisterReply.serializer())

    suspend fun me(base: String, token: String): MeReply = call(base, "GET", "/v1/me", token, null, MeReply.serializer())

    suspend fun sync(base: String, token: String, rules: List<AlertRule>, settings: AppSettings): SyncReply {
        // phone-only secrets never leave the phone
        val safe = settings.copy(telegramToken = "", telegramChatId = "", serverToken = "")
        val body = RadarJson.encodeToString(SyncBody.serializer(), SyncBody(rules, safe))
        return call(base, "PUT", "/v1/alerts", token, body, SyncReply.serializer())
    }

    suspend fun active(base: String, token: String, on: Boolean): OkReply =
        call(base, "POST", "/v1/active", token, RadarJson.encodeToString(ActiveBody.serializer(), ActiveBody(on)), OkReply.serializer())

    suspend fun fires(base: String, token: String, since: Long): List<FireEvent> =
        call(base, "GET", "/v1/fires?since=$since", token, null, ListSerializer(FireEvent.serializer()))

    suspend fun test(base: String, token: String): OkReply = call(base, "POST", "/v1/test", token, "{}", OkReply.serializer())

    /**
     * v2.3 — bars for the chart tab. Public endpoint (no token): market data only. The server caches
     * one download per market and timeframe, so the chart, the scanner and the server's own alerts
     * all read the same bars.
     */
    suspend fun candles(base: String, symbol: String, tf: String, bars: Int): CandleReply =
        call(base, "GET", "/v1/candles?symbol=${enc(symbol)}&tf=${enc(tf)}&n=$bars", null, null, CandleReply.serializer())

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
