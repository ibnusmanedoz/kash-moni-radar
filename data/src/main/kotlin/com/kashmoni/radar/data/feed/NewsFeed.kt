package com.kashmoni.radar.data.feed

import com.kashmoni.radar.core.alert.RadarJson
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.news.NewsEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.OffsetDateTime

/**
 * This week's economic calendar from ForexFactory's public JSON feed. Fetched at most every
 * 6 hours (the feed asks for light use), kept on disk so a restart doesn't need the network,
 * and published to [NewsCalendar] for the alert engine and the conditions.
 */
class NewsFeed(
    private val file: File,
    private val client: OkHttpClient = MarketData.defaultClient(),
) {
    @Serializable
    private data class Saved(val at: Long, val events: List<NewsEvent>)

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    @Volatile private var lastTry = 0L
    @Volatile var lastError: String? = null
        private set

    init {
        try {
            if (file.exists()) {
                val saved = RadarJson.decodeFromString(Saved.serializer(), file.readText())
                NewsCalendar.events = saved.events
                NewsCalendar.loadedAt = saved.at
            }
        } catch (ignored: Exception) {
        }
    }

    /** Refreshes when the calendar is older than [maxAgeSec]; failures retry after 15 minutes. */
    suspend fun ensureFresh(nowSec: Long, maxAgeSec: Long = 6 * 3600): Boolean = lock.withLock {
        if (nowSec - NewsCalendar.loadedAt < maxAgeSec) return@withLock true
        if (nowSec - lastTry < 15 * 60) return@withLock false
        lastTry = nowSec
        try {
            val events = fetch()
            NewsCalendar.events = events
            NewsCalendar.loadedAt = nowSec
            lastError = null
            file.parentFile?.mkdirs()
            file.writeText(RadarJson.encodeToString(Saved.serializer(), Saved(nowSec, events)))
            true
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    private suspend fun fetch(): List<NewsEvent> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(URL).header("Accept", "application/json").build()
        val body = client.newCall(req).execute().use { resp ->
            val b = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw FeedException("News calendar: HTTP ${resp.code}")
            b
        }
        json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            try {
                NewsEvent(
                    timeSec = OffsetDateTime.parse(o["date"]!!.jsonPrimitive.content).toEpochSecond(),
                    currency = o["country"]?.jsonPrimitive?.content.orEmpty(),
                    title = o["title"]?.jsonPrimitive?.content.orEmpty(),
                    impact = o["impact"]?.jsonPrimitive?.content.orEmpty(),
                )
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.timeSec }
    }

    companion object {
        const val URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
    }
}
