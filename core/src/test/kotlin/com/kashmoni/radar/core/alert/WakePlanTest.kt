package com.kashmoni.radar.core.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.21 — Radar wakes only for the candle closes your alerts need. */
class WakePlanTest {

    private val hour = 1_767_225_600L // a UTC hour boundary

    private fun rule(tf: Int, trigger: Trigger = Trigger.ON_CLOSE, enabled: Boolean = true) =
        AlertRule(id = "r$tf$trigger", name = "", symbol = "X", timeframeMin = tf, conditions = emptyList(), trigger = trigger, enabled = enabled)

    @Test
    fun wakesJustAfterTheNextClose() {
        assertEquals(hour + 15 * 60 + WakePlan.GRACE_SEC, WakePlan.nextWake(hour + 10, listOf(rule(15)), null))
        // a moment before the grace runs out → still this close
        assertEquals(hour + WakePlan.GRACE_SEC, WakePlan.nextWake(hour + 2, listOf(rule(15)), null))
        // 15m and 1h together: the 15m close comes first
        assertEquals(hour + 900 + 6, WakePlan.nextWake(hour + 100, listOf(rule(60), rule(15)), null))
        assertNull(WakePlan.nextWake(hour, listOf(rule(15, enabled = false)), null))
        assertNull(WakePlan.nextWake(hour, emptyList(), null))
    }

    @Test
    fun wakeCountsMatchTheTimeframes() {
        assertEquals(1, WakePlan.wakesPerHour(listOf(rule(60)), null))
        assertEquals(4, WakePlan.wakesPerHour(listOf(rule(15), rule(60)), null))
        assertEquals(60, WakePlan.wakesPerHour(listOf(rule(1)), null))
        // the old loop woke 240 times an hour no matter what
        assertTrue(WakePlan.wakesPerHourFor(listOf(15, 60)) < 240 / 50)
    }

    @Test
    fun smallestChosenTimeframeIsTheFastestCheck() {
        // a 5m alert when the trader chose 15m and 1h: checked every 15m
        assertEquals(15, WakePlan.effectiveTf(5, listOf(15, 60)))
        assertEquals(4, WakePlan.wakesPerHour(listOf(rule(5)), listOf(15, 60)))
        assertEquals(12, WakePlan.wakesPerHour(listOf(rule(5)), listOf(5, 60)))
        // live-price alerts: 1 minute for 1m/5m traders, 5 minutes otherwise
        assertEquals(hour + 60, WakePlan.nextWake(hour, listOf(rule(15, Trigger.INTRABAR)), listOf(1)))
        assertEquals(hour + 300, WakePlan.nextWake(hour, listOf(rule(15, Trigger.INTRABAR)), listOf(15)))
        assertTrue(WakePlan.fast(listOf(1, 15)))
        assertTrue(!WakePlan.fast(listOf(15, 60)))
        assertEquals("very low", WakePlan.batteryWord(WakePlan.wakesPerHourFor(listOf(60))))
        assertEquals("high", WakePlan.batteryWord(WakePlan.wakesPerHourFor(listOf(1))))
    }
}
