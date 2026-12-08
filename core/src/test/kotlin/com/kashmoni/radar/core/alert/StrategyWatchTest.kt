package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC §17.2 — a strategy watch is an [AlertRule] with no conditions. These tests pin the two things
 * that make that safe: it must never fire through the chart-condition path, and it must survive the
 * JSON round trip the alert store does on every save.
 */
class StrategyWatchTest {

    private fun watchRule(
        id: String? = null,
        level: WatchLevel = WatchLevel.FIT_NOW,
        cadenceMin: Int = 15,
        bars: Int = 1000,
    ) = AlertRule(
        id = "w1",
        name = "Any set-up · XAUUSD",
        symbol = "XAUUSD",
        timeframeMin = cadenceMin,
        conditions = emptyList(),
        direction = AlertDirection.NONE,
        repeat = false,
        ring = false,
        watch = StrategyWatch(id, level, bars),
    )

    private fun tape(n: Int = 200): CandleSeries = CandleSeries(
        "TEST", 15,
        (0 until n).map { i ->
            val c = 2000.0 + kotlin.math.sin(i * 0.3) * 4.0
            Candle(1_767_000_000L + i * 900L, c, c + 0.6, c - 0.6, c, 100.0)
        },
    )

    @Test fun `a watch rule has no condition to fire on`() {
        val rule = watchRule()
        assertTrue(rule.isWatch)
        assertFalse(watchRule().copy(watch = null).isWatch)
        assertNull(
            "an empty condition list must never be treated as a signal",
            AlertEvaluator.check(rule, tape(), 1_767_100_000L),
        )
    }

    @Test fun `the summary says what it waits for and how often it looks`() {
        val summary = watchRule().summary()
        assertTrue(summary, summary.contains("Any strategy"))
        assertTrue(summary, summary.contains(WatchLevel.FIT_NOW.label.lowercase()))
        assertTrue(summary, summary.contains(Timeframe.M15.label))
        assertTrue(summary, summary.contains("1000"))

        val one = watchRule(id = "breakout-adx", level = WatchLevel.VALIDATED, cadenceMin = 60).summary()
        assertTrue(one, one.contains("breakout-adx"))
        assertTrue(one, one.contains(WatchLevel.VALIDATED.label.lowercase()))
        assertTrue(one, one.contains(Timeframe.H1.label))
    }

    @Test fun `a watch survives the JSON round trip the alert store does`() {
        val json = Json { encodeDefaults = true }
        val rule = watchRule(id = "range-mean-revert", level = WatchLevel.VALIDATED, cadenceMin = 240)
        val text = json.encodeToString(AlertRule.serializer(), rule)
        val back = json.decodeFromString(AlertRule.serializer(), text)
        assertEquals(rule, back)
        assertEquals("range-mean-revert", back.watch?.strategyId)
        assertEquals(WatchLevel.VALIDATED, back.watch?.level)
        assertTrue(back.isWatch)
    }

    @Test fun `older saved alerts stay plain alerts`() {
        // An alert saved before watches existed: no "watch" key at all.
        val legacy = """
            {"id":"a1","name":"Gold 2000","symbol":"XAUUSD","timeframeMin":15,"conditions":[],
             "match":"ALL","trigger":"ON_CLOSE","repeat":true,"cooldownMin":0,"enabled":true}
        """.trimIndent().replace("\n", "")
        val json = Json { ignoreUnknownKeys = true }
        val back = json.decodeFromString(AlertRule.serializer(), legacy)
        assertFalse(back.isWatch)
        assertEquals("XAUUSD", back.symbol)
    }
}
