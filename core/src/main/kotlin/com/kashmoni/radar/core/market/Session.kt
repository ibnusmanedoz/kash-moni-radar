package com.kashmoni.radar.core.market

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Trading sessions by exchange clock (SPEC §6).
 *
 * Since v1.7.0 the London and New York windows follow the real market clocks, so they move with
 * daylight saving: London opens 08:00 Europe/London and New York runs 08:00–17:00 America/New_York.
 * In winter that is London 08–13 UTC / New York 13–22 UTC; in summer London 07–12 UTC / New York
 * 12–21 UTC. Before this the app used fixed UTC hours all year, which mislabelled the session by an
 * hour for roughly half the year — exactly on the London/NY strategies that depend on it.
 *
 * Tokyo has no daylight saving, so the Asian window stays 00:00–07:00 UTC all year.
 */
@Serializable
enum class Session(val label: String, val tag: String) {
    ASIAN("Asian", "asian"),
    LONDON("London", "london"),
    NY("New York", "ny"),
    LATE("Late", "late");

    companion object {
        /** Tokyo 09:00–16:00 JST — constant all year. */
        const val ASIAN_END_HOUR = 7

        private val LONDON_ZONE: ZoneId = ZoneId.of("Europe/London")
        private val NY_ZONE: ZoneId = ZoneId.of("America/New_York")

        /** UTC hour-of-day of each boundary on one day. */
        private data class Boundaries(val londonOpen: Int, val nyOpen: Int, val nyClose: Int)

        /** One entry per UTC day, so a 1000-bar replay asks java.time once per day, not once per bar. */
        private val boundaries = java.util.concurrent.ConcurrentHashMap<Long, Boundaries>()

        fun at(epochSec: Long): Session {
            val hour = Math.floorMod(epochSec / 3600L, 24L).toInt()
            if (hour < ASIAN_END_HOUR) return ASIAN
            val day = Math.floorDiv(epochSec, 86_400L)
            val b = boundaries[day] ?: boundariesFor(day).also { boundaries[day] = it }
            return when {
                hour < b.londonOpen -> ASIAN
                hour < b.nyOpen -> LONDON
                hour < b.nyClose -> NY
                else -> LATE
            }
        }

        /** The UTC hour-of-day at which [local] wall-clock time in [zone] falls on UTC day [day]. */
        private fun utcHourOf(day: Long, zone: ZoneId, local: LocalTime): Int =
            Instant.ofEpochSecond(day * 86_400L + 12 * 3600L)
                .atZone(zone)
                .toLocalDate()
                .atTime(local)
                .atZone(zone)
                .withZoneSameInstant(ZoneOffset.UTC)
                .hour

        private fun boundariesFor(day: Long) = Boundaries(
            londonOpen = utcHourOf(day, LONDON_ZONE, LocalTime.of(8, 0)),
            nyOpen = utcHourOf(day, NY_ZONE, LocalTime.of(8, 0)),
            nyClose = utcHourOf(day, NY_ZONE, LocalTime.of(17, 0)),
        )
    }
}
