package com.kashmoni.radar.data.store

import com.kashmoni.radar.core.alert.RadarJson
import com.kashmoni.radar.core.alert.Snapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class CachedQuote(val snap: Snapshot, val at: Long)

/**
 * Last known indicator snapshot per symbol × timeframe, kept in memory and saved to disk, so the
 * Markets list shows prices instantly (even right after the app starts) and only refreshes rows
 * that are older than a few seconds.
 */
class QuoteStore(private val file: File) {
    private val map = ConcurrentHashMap<String, CachedQuote>()
    @Volatile private var lastSave = 0L

    init {
        try {
            if (file.exists()) {
                map.putAll(RadarJson.decodeFromString(MapSerializer(String.serializer(), CachedQuote.serializer()), file.readText()))
            }
        } catch (e: Exception) {
            // A broken cache is just an empty cache.
        }
    }

    fun key(symbol: String, tf: Int) = "$symbol|$tf"

    fun get(symbol: String, tf: Int): CachedQuote? = map[key(symbol, tf)]

    fun put(symbol: String, tf: Int, snap: Snapshot) {
        val now = System.currentTimeMillis() / 1000
        map[key(symbol, tf)] = CachedQuote(snap, now)
        if (now - lastSave >= 10) save(now)
    }

    @Synchronized
    private fun save(now: Long) {
        lastSave = now
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(RadarJson.encodeToString(MapSerializer(String.serializer(), CachedQuote.serializer()), HashMap(map)))
            if (!tmp.renameTo(file)) file.writeText(tmp.readText())
        } catch (e: Exception) {
            // Cache only — never worth crashing over.
        }
    }

    fun flush() = save(System.currentTimeMillis() / 1000)
}
