package com.kashmoni.radar.data.store

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.RadarJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * A list persisted as one JSON file. Writes go to a temp file first and are then renamed, so a
 * crash or a killed process can never leave a half-written (and therefore lost) alert list.
 */
open class JsonListStore<T>(private val file: File, private val serializer: KSerializer<T>) {

    private val listSerializer = ListSerializer(serializer)
    private val state = MutableStateFlow(load())
    val items: StateFlow<List<T>> = state.asStateFlow()

    private fun load(): List<T> = try {
        if (file.exists()) RadarJson.decodeFromString(listSerializer, file.readText()) else emptyList()
    } catch (e: Exception) {
        // Keep the unreadable file for inspection instead of silently overwriting it.
        file.copyTo(File(file.path + ".corrupt"), overwrite = true)
        emptyList()
    }

    @Synchronized
    protected fun update(transform: (List<T>) -> List<T>) {
        val next = transform(state.value)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(RadarJson.encodeToString(listSerializer, next))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
        state.value = next
    }
}

class AlertStore(file: File) : JsonListStore<AlertRule>(file, AlertRule.serializer()) {
    val rules: StateFlow<List<AlertRule>> get() = items

    fun get(id: String): AlertRule? = items.value.firstOrNull { it.id == id }

    fun upsert(rule: AlertRule) = update { list ->
        if (list.any { it.id == rule.id }) list.map { if (it.id == rule.id) rule else it } else list + rule
    }

    fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    /**
     * v2.5.2 — wipe the whole list. One tap that clears 52 basket alerts beats 52 taps, and the
     * server is told about the empty list by the usual rules-sync, so nothing keeps alerting.
     * Fired-alert history and journal entries live in their own stores and are deliberately untouched.
     */
    fun deleteAll() = update { emptyList() }

    fun setEnabled(id: String, enabled: Boolean) = update { list ->
        // Re-enabling a one-shot alert re-arms it.
        list.map { if (it.id == id) it.copy(enabled = enabled, fireCount = if (enabled && !it.repeat) 0 else it.fireCount) else it }
    }

    /** Restore from a backup: alerts with the same id are replaced, others added. */
    fun importAll(rules: List<AlertRule>) = update { list ->
        val incoming = rules.associateBy { it.id }
        list.filterNot { it.id in incoming } + rules
    }

    fun enabledCount(): Int = items.value.count { it.enabled }
}

class FireLogStore(file: File, private val cap: Int = 500) : JsonListStore<FireEvent>(file, FireEvent.serializer()) {
    val events: StateFlow<List<FireEvent>> get() = items

    /** Newest first. */
    fun add(event: FireEvent) = update { list -> (listOf(event) + list).take(cap) }

    fun get(id: String): FireEvent? = items.value.firstOrNull { it.id == id }

    /** Replace one entry in place, keeping its position (so the list never reshuffles under you). */
    fun edit(id: String, transform: (FireEvent) -> FireEvent) = update { list ->
        list.map { if (it.id == id) transform(it) else it }
    }

    /**
     * M6 — record what you did about an alert. [taken] = null puts the entry back to unanswered,
     * which is allowed on purpose: a mis-tap must not become a fake trade record.
     */
    fun journal(
        id: String,
        taken: Boolean?,
        outcomeR: Double? = null,
        note: String? = null,
        at: Long = System.currentTimeMillis() / 1000,
        /** M7 — the price you actually filled at (null = you did not record one). */
        entryPrice: Double? = null,
        /** M7 — where the trade ended: typed by you, or the level the candles reached. */
        exitPrice: Double? = null,
        /** M7 — "stop" / "target" / "time" / "open" when the trade was settled from candles. */
        settledHow: String? = null,
    ) = edit(id) { e ->
        if (taken != true) {
            // Skipped or put back to unanswered: no fill, no result, nothing pretending to be one.
            e.copy(taken = taken, outcomeR = null, note = note ?: e.note, closedAt = 0,
                entryPrice = null, exitPrice = null, settledHow = null)
        } else {
            e.copy(
                taken = true,
                outcomeR = outcomeR,
                note = note ?: e.note,
                closedAt = if (outcomeR != null) at else 0,
                entryPrice = entryPrice ?: e.entryPrice,
                exitPrice = exitPrice,
                settledHow = if (exitPrice == null) null else settledHow,
            )
        }
    }

    /** M6 — the alerts still waiting for an answer, newest first. */
    fun pendingCount(): Int = items.value.count { it.taken == null }

    fun clear() = update { emptyList() }
}
