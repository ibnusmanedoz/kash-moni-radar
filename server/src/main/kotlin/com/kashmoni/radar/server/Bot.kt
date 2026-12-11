package com.kashmoni.radar.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * The one Kash Moni Telegram bot. Users connect by opening t.me/<bot>?start=<code> from the app
 * (Telegram sends "/start <code>"); after that every server alert for that user arrives in that chat.
 * Long polling (getUpdates): no public webhook needed.
 */
class Bot(private val token: String, val username: String, private val users: Users) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(70, TimeUnit.SECONDS)
        .build()
    @Volatile var lastError: String? = null

    fun linkUrl(u: User): String = "https://t.me/$username?start=${u.linkCode}"

    fun send(chatId: Long, text: String, silent: Boolean = false): Boolean = try {
        val body = FormBody.Builder()
            .add("chat_id", chatId.toString())
            .add("text", text.take(4000))
            .add("disable_web_page_preview", "true")
            .add("disable_notification", silent.toString())
            .build()
        http.newCall(Request.Builder().url("https://api.telegram.org/bot$token/sendMessage").post(body).build())
            .execute().use { r ->
                if (!r.isSuccessful) {
                    lastError = "sendMessage HTTP ${r.code}: ${r.body?.string().orEmpty().take(120)}"
                    // 403 = the user blocked the bot: disconnect them so we stop trying.
                    if (r.code == 403) users.all().firstOrNull { it.telegramChatId == chatId }
                        ?.let { u -> users.update(u.id) { it.copy(telegramChatId = null) } }
                }
                r.isSuccessful
            }
    } catch (e: Exception) {
        lastError = "sendMessage: ${e.message}"
        false
    }

    /** Runs forever on its own thread. */
    fun pollForever() {
        var offset = 0L
        while (true) {
            try {
                val url = "https://api.telegram.org/bot$token/getUpdates?timeout=50&offset=$offset&allowed_updates=%5B%22message%22%5D"
                val text = http.newCall(Request.Builder().url(url).build()).execute().use { it.body?.string().orEmpty() }
                val root = json.parseToJsonElement(text).jsonObject
                for (upd in root["result"]?.jsonArray.orEmpty()) {
                    val o = upd.jsonObject
                    offset = maxOf(offset, (o["update_id"]?.jsonPrimitive?.long ?: 0) + 1)
                    val msg = o["message"]?.jsonObject ?: continue
                    handle(msg)
                }
                lastError = null
            } catch (e: Exception) {
                lastError = "getUpdates: ${e.message}"
                Thread.sleep(5_000)
            }
        }
    }

    private fun handle(msg: JsonObject) {
        val chatId = msg["chat"]?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull ?: return
        val text = msg["text"]?.jsonPrimitive?.content?.trim().orEmpty()
        val linked = users.all().firstOrNull { it.telegramChatId == chatId }
        when {
            text.startsWith("/start") -> {
                val code = text.removePrefix("/start").trim()
                val u = if (code.isNotEmpty()) users.byLinkCode(code) else null
                if (u == null) {
                    send(chatId, "Open Kash Moni Radar → Settings → Server alerts → Connect Telegram, to link this chat to your app.")
                } else {
                    // one chat per user; a chat moved from another user is released there
                    users.all().filter { it.telegramChatId == chatId && it.id != u.id }
                        .forEach { o -> users.update(o.id) { it.copy(telegramChatId = null) } }
                    users.update(u.id) { it.copy(telegramChatId = chatId, active = true) }
                    send(chatId, "✅ Connected. Your Radar server alerts will arrive here.\n\n/pause stops them, /resume starts them again, /status shows what is running.\n\nAlerts are tools, not financial advice.")
                }
            }
            linked == null -> send(chatId, "This chat isn't connected yet. Open Kash Moni Radar → Settings → Server alerts → Connect Telegram.")
            text == "/pause" -> {
                users.update(linked.id) { it.copy(active = false) }
                send(chatId, "⏸ Server alerts paused. /resume to start again.")
            }
            text == "/resume" -> {
                users.update(linked.id) { it.copy(active = true) }
                send(chatId, "▶️ Server alerts running.")
            }
            text == "/status" -> send(chatId, Status.of?.invoke(linked) ?: "Running.")
            text == "/stop" -> {
                users.update(linked.id) { it.copy(telegramChatId = null) }
                send(chatId, "Disconnected. Connect again from the app any time.")
            }
            else -> send(chatId, "Commands: /status, /pause, /resume, /stop")
        }
    }

    /** Filled by [Runner] so /status can describe a user's alerts. */
    object Status {
        @Volatile var of: ((User) -> String)? = null
    }
}
