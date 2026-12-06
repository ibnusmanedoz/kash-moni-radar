package com.kashmoni.radar.core.market

import kotlinx.serialization.Serializable

/** Trading sessions by UTC hour (SPEC §6): Asian 00–08, London 08–13, New York 13–21, late 21–24. */
@Serializable
enum class Session(val label: String, val tag: String) {
    ASIAN("Asian", "asian"),
    LONDON("London", "london"),
    NY("New York", "ny"),
    LATE("Late", "late");

    companion object {
        fun at(epochSec: Long): Session {
            val hour = Math.floorMod(epochSec / 3600L, 24L).toInt()
            return when (hour) {
                in 0..7 -> ASIAN
                in 8..12 -> LONDON
                in 13..20 -> NY
                else -> LATE
            }
        }
    }
}
