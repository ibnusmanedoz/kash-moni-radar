package com.kashmoni.radar.data.feed

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * ONE long-lived connection to Deriv's public WebSocket, shared by every request. Opening a fresh
 * socket per symbol (TLS handshake each time) was what made forex/metals/synthetics slow; now many
 * requests travel over the same socket at once and are matched to their replies by `req_id`.
 * If the socket drops, every waiting request fails fast and the next one reconnects.
 */
internal class DerivSocket(private val client: OkHttpClient, private val url: String) {

    private val json = Json { ignoreUnknownKeys = true }
    private val ids = AtomicInteger(1000)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()
    private val lock = Any()
    private var socket: WebSocket? = null
    private var opened: CompletableDeferred<Unit>? = null

    /** Sends the message built by [build] (given its req_id) and returns Deriv's reply to it. */
    suspend fun request(timeoutMs: Long = 15_000, build: (reqId: Int) -> String): JsonObject {
        val id = ids.incrementAndGet()
        val reply = CompletableDeferred<JsonObject>()
        pending[id] = reply
        try {
            return withTimeout(timeoutMs) {
                val (ws, ready) = connection()
                ready.await()
                if (!ws.send(build(id))) throw FeedException("Deriv: connection closed")
                reply.await()
            }
        } catch (e: TimeoutCancellationException) {
            throw FeedException("Deriv: no reply in ${timeoutMs / 1000} s")
        } finally {
            pending.remove(id)
        }
    }

    private fun connection(): Pair<WebSocket, CompletableDeferred<Unit>> = synchronized(lock) {
        val current = socket
        val ready = opened
        if (current != null && ready != null) return current to ready

        val nextReady = CompletableDeferred<Unit>()
        val created = client.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    nextReady.complete(Unit)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val msg = try {
                        json.parseToJsonElement(text).jsonObject
                    } catch (e: Exception) {
                        return
                    }
                    val id = msg["req_id"]?.jsonPrimitive?.intOrNull ?: return
                    pending[id]?.complete(msg)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val why = response?.let { "HTTP ${it.code}" } ?: (t.message ?: t.javaClass.simpleName)
                    dropped(webSocket, FeedException("Deriv: $why", t))
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    dropped(webSocket, FeedException("Deriv: connection closed ($code)"))
                }
            },
        )
        socket = created
        opened = nextReady
        created to nextReady
    }

    private fun dropped(ws: WebSocket, error: FeedException) {
        synchronized(lock) {
            if (socket === ws) {
                opened?.completeExceptionally(error)
                socket = null
                opened = null
            }
        }
        for (d in pending.values) d.completeExceptionally(error)
    }
}
