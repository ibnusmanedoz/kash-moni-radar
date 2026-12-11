package com.kashmoni.radar.core.server

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.AppSettings
import kotlinx.serialization.Serializable

// v2.0 — the app ↔ Radar server contract (JSON), shared by both sides.

@Serializable data class RegisterReply(val userId: String, val token: String, val linkUrl: String)

@Serializable
data class MeReply(
    val userId: String,
    val linked: Boolean,
    val linkUrl: String,
    val pro: Boolean,
    val active: Boolean,
    val alerts: Int,
    val lastCheckAt: Long,
    val beta: Boolean,
    val proUntil: Long = 0,
)

@Serializable data class SyncBody(val rules: List<AlertRule>, val settings: AppSettings? = null)
@Serializable data class SyncReply(val ok: Boolean, val alerts: Int, val running: Boolean)
@Serializable data class ProBody(val purchaseToken: String, val productId: String = "")
@Serializable data class ProReply(val pro: Boolean, val until: Long, val state: String)
@Serializable data class ActiveBody(val active: Boolean)
@Serializable data class OkReply(val ok: Boolean, val message: String = "")

