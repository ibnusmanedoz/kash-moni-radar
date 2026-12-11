package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.LevelSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.0 — every fired alert with a plan is settled from the candles after it, like the backtester. */
class ScoreboardTest {

    private val t0 = 1_767_225_600L

    private fun series(vararg bars: Candle) = CandleSeries("BTCUSDT", 15, bars.toList())

    private fun event(name: String, bar: Long, stop: Double, target: Double, entry: Double = 100.0) = FireEvent(
        id = "$name-$bar", alertId = name, alertName = name, symbol = "BTCUSDT", timeframeMin = 15,
        barTime = bar, firedAt = bar + 900, price = entry, details = emptyList(),
        levels = LevelSet(
            buy = true, signalEntry = entry, entry = entry, stop = stop, target = target,
            atr = 1.0, stopAtr = 1.0, targetR = (target - entry) / (entry - stop), costPct = 0.0, maxBars = 48,
        ),
    )

    @Test
    fun targetStopAndStillOpen() {
        val s = series(
            Candle(t0, 100.0, 100.5, 99.5, 100.0),
            Candle(t0 + 900, 100.0, 102.5, 99.8, 102.0),     // reaches the +2R target
            Candle(t0 + 1800, 102.0, 102.2, 98.5, 99.0),    // and later the stop of another alert
        )
        val win = Scoreboard.settle(event("A", t0, stop = 99.0, target = 102.0), s)
        assertNotNull(win)
        assertEquals("target", win!!.autoHow)
        assertEquals(2.0, win.autoR!!, 1e-9)

        val loss = Scoreboard.settle(event("B", t0 + 900, stop = 99.0, target = 106.0, entry = 102.0), s)
        assertEquals("stop", loss!!.autoHow)
        assertEquals(-1.0, loss.autoR!!, 1e-9)

        // nothing happened yet: not settled
        assertNull(Scoreboard.settle(event("C", t0 + 1800, stop = 90.0, target = 120.0, entry = 99.0), s))
    }

    @Test
    fun linesAddUpPerAlert() {
        val a1 = event("A", t0, 99.0, 102.0).copy(autoHow = "target", autoR = 2.0)
        val a2 = event("A", t0 + 900, 99.0, 102.0).copy(autoHow = "stop", autoR = -1.0)
        val a3 = event("A", t0 + 1800, 99.0, 102.0)                       // still open
        val b1 = event("B", t0, 99.0, 102.0).copy(autoHow = "stop", autoR = -1.0)
        val noPlan = FireEvent(id = "x", alertId = "P", alertName = "P", symbol = "BTCUSDT", timeframeMin = 15,
            barTime = t0, firedAt = t0, price = 1.0, details = emptyList())
        val lines = Scoreboard.lines(listOf(a1, a2, a3, b1, noPlan))
        assertEquals(2, lines.size)                                       // alerts without a plan are not scored
        val a = lines.first { it.name == "A" }
        assertEquals(3, a.fired); assertEquals(1, a.wins); assertEquals(1, a.losses); assertEquals(1, a.open)
        assertEquals(1.0, a.totalR, 1e-9)
        assertTrue(Scoreboard.short(a).startsWith("1 ✓ 1 ✗"))
        assertEquals(listOf(a3), Scoreboard.pending(listOf(a1, a3, noPlan), t0 + 3600))
    }
}
