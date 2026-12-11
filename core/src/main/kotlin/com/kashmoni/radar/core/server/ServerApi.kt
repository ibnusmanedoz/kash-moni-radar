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
    val active: Boolean,
    val alerts: Int,
    val lastCheckAt: Long,
    /**
     * v2.1 — there is no Pro any more: server alerts are free, so the server always answers
     * `pro = true, beta = true`. The three fields are kept only so app builds from before the change
     * (v2.0.x, which still had the Play paywall) keep reading this reply instead of erroring.
     * Radar 2.1 ignores them completely.
     */
    val pro: Boolean = true,
    val beta: Boolean = true,
    val proUntil: Long = 0,
)

@Serializable data class SyncBody(val rules: List<AlertRule>, val settings: AppSettings? = null)
@Serializable data class SyncReply(val ok: Boolean, val alerts: Int, val running: Boolean)
@Serializable data class ActiveBody(val active: Boolean)
@Serializable data class OkReply(val ok: Boolean, val message: String = "")
