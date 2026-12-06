package com.kashmoni.radar.data.store

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AppSettings
import com.kashmoni.radar.core.alert.RadarJson
import kotlinx.serialization.Serializable

/** Everything worth keeping when changing phones: alerts and settings (not the journal). */
@Serializable
data class Backup(
    val app: String = "kash-moni-radar",
    val version: Int = 1,
    val createdAt: Long = 0,
    val alerts: List<AlertRule> = emptyList(),
    val settings: AppSettings = AppSettings(),
) {
    fun toJson(): String = RadarJson.encodeToString(serializer(), this)

    companion object {
        fun fromJson(text: String): Backup {
            val b = RadarJson.decodeFromString(serializer(), text)
            require(b.app == "kash-moni-radar") { "Not a Kash Moni Radar backup" }
            return b
        }
    }
}
