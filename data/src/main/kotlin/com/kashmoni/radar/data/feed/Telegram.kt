package com.kashmoni.radar.data.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Sends a copy of an alert to your own Telegram bot (create one with @BotFather; the chat id is your
 * own chat with the bot). Only the alert text is sent — nothing else leaves the phone.
 */
class Telegram(private val client: OkHttpClient = MarketData.defaultClient()) {

    suspend fun send(token: String, chatId: String, text: String) = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("chat_id", chatId.trim())
            .add("text", text)
            .add("disable_web_page_preview", "true")
            .build()
        val req = Request.Builder().url("https://api.telegram.org/bot${token.trim()}/sendMessage").post(body).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val detail = resp.body?.string().orEmpty().take(160)
                throw FeedException("Telegram HTTP ${resp.code}: $detail")
            }
        }
    }
}
