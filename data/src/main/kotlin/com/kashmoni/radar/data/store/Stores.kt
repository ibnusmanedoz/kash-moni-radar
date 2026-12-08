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

    fun clear() = update { emptyList() }
}
