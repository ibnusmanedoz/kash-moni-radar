package com.kashmoni.radar.data.store

import com.kashmoni.radar.core.alert.AppSettings
import com.kashmoni.radar.core.alert.RadarJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** The app's preferences as one small JSON file. */
class SettingsStore(private val file: File) {
    private val state = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = state.asStateFlow()
    val value: AppSettings get() = state.value

    private fun load(): AppSettings = try {
        if (file.exists()) RadarJson.decodeFromString(AppSettings.serializer(), file.readText()) else AppSettings()
    } catch (e: Exception) {
        AppSettings()
    }

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(state.value)
        val tmp = File(file.path + ".tmp")
        tmp.writeText(RadarJson.encodeToString(AppSettings.serializer(), next))
        if (!tmp.renameTo(file)) file.writeText(tmp.readText())
        state.value = next
    }
}
