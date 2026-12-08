package com.kashmoni.radar.core.plan

import com.kashmoni.radar.core.alert.AlertDirection
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Journal
import com.kashmoni.radar.core.alert.RadarJson
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M7 — asking for the real fill is only worth it if the answer survives the round trip to disk and
 * comes back out in the numbers. These tests pin that down: the JSON, the R from your own prices,
 * and the execution-lag statistic the journal shows.
 */
class FillJournalTest {

    private val levels = LevelSet(
        buy = true,
        signalEntry = 2650.00,
        entry = 2650.00,
        stop = 2646.80,
        target = 2656.40,
        atr = 2.13,
        stopAtr = 1.5,
        targetR = 2.0,
        costPct = 0.05,
        maxBars = 48,
    )

    private fun event(
        taken: Boolean? = null,
        outcomeR: Double? = null,
        entryPrice: Double? = null,
        exitPrice: Double? = null,
        settledHow: String? = null,
        lv: LevelSet? = levels,
    ) = FireEvent(
        id = "e1",
        direction = AlertDirection.BUY,
        alertId = "a1",
        alertName = "Pullback EMA · long",
        symbol = "XAUUSD",
        timeframeMin = 15,
        barTime = 1_760_000_000L,
        firedAt = 1_760_000_060L,
        price = 2650.0,
        details = listOf("✓ EMA(20) above EMA(50)"),
        levels = lv,
        taken = taken,
        outcomeR = outcomeR,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        settledHow = settledHow,
    )

    @Test
    fun levelsSurviveTheTripToDisk() {
        val json = RadarJson.encodeToString(event(taken = true, outcomeR = 1.95, entryPrice = 2651.2, exitPrice = 2656.4, settledHow = "target"))
        val back = RadarJson.decodeFromString<FireEvent>(json)
        val lv = back.levels
        assertNotNull(lv)
        assertEquals(LevelSource.SIGNAL, lv!!.source)
        assertEquals(2650.00, lv.signalEntry, 1e-9)
        assertEquals(2646.80, lv.stop, 1e-9)
        assertEquals(2656.40, lv.target, 1e-9)
        assertEquals(2.0, lv.targetR, 1e-9)
        assertEquals(0.05, lv.costPct, 1e-9)
        assertEquals(2651.2, back.entryPrice!!, 1e-9)
        assertEquals("target", back.settledHow)
    }

    @Test
    fun anAlertWithNoLevelsStillRoundTrips() {
        val back = RadarJson.decodeFromString<FireEvent>(RadarJson.encodeToString(event(lv = null)))
        assertNull(back.levels)
    }

    @Test
    fun rComesOutOfYourOwnPrices() {
        // Long filled at 2651.20 with the stop still at 2646.80: risk 4.40.
        assertEquals((2656.40 - 2651.20) / 4.40, Journal.rFor(2651.20, 2656.40, 2646.80)!!, 1e-9)
        assertEquals(-1.0, Journal.rFor(2651.20, 2646.80, 2646.80)!!, 1e-9)
        assertEquals(0.0, Journal.rFor(2651.20, 2651.20, 2646.80)!!, 1e-9)
        // A short is measured the other way round.
        assertEquals(1.0, Journal.rFor(100.0, 98.0, 102.0)!!, 1e-9)
        assertNull(Journal.rFor(100.0, 98.0, 100.0))
    }

    @Test
    fun beingLateShowsUpAsSlippage() {
        // Filled 1.20 above the signal: 0.27R worse than the plan, on a 4.40 stop.
        val e = event(taken = true, entryPrice = 2651.20)
        val slip = Journal.fillSlippage(e)
        assertNotNull(slip)
        assertEquals(1.20 / 4.40, slip!!, 1e-9)
        // Nothing recorded, nothing claimed.
        assertNull(Journal.fillSlippage(event(taken = true)))
        assertNull(Journal.fillSlippage(event(taken = true, entryPrice = 2651.2, lv = null)))
    }

    @Test
    fun theJournalCountsMeasuredResultsAndTheLag() {
        val events = listOf(
            event(taken = true, outcomeR = 1.95, entryPrice = 2651.20, exitPrice = 2656.40, settledHow = "target"),
            event(taken = true, outcomeR = -1.0, entryPrice = 2649.00, exitPrice = 2646.80, settledHow = "stop"),
            event(taken = true, outcomeR = 2.0),                       // taken, no prices: a typed R
            event(taken = true),                                        // taken, still open
            event(taken = false),
            event(),                                                    // never answered
        )
        val s = Journal.stats(events)
        assertEquals(6, s.fired)
        assertEquals(4, s.taken)
        assertEquals(1, s.skipped)
        assertEquals(1, s.undecided)
        assertEquals(1, s.open)
        assertEquals(3, s.closed)
        assertEquals(2, s.measured)
        assertEquals(2, s.priced)
        assertNotNull(s.avgSlippageR)
        // Slippage is measured against the risk the fill actually has, not the one the signal bar had:
        // filling 1.20 above the signal widens the stop to 4.40 (0.27R), while filling 1.00 BELOW it
        // pulls the stop in to 2.20 — a worse fill on a short, and a tighter (0.45R) lag on a long.
        val expected = (1.20 / 4.40 + -1.00 / 2.20) / 2.0
        assertEquals(expected, s.avgSlippageR!!, 1e-9)
        assertTrue(s.summary().contains("late") || s.summary().contains("better"))
        assertEquals(2.95, s.totalR, 1e-9)
    }

    @Test
    fun avgSlippagePointsIsTheSameThingInPrice() {
        val events = listOf(
            event(taken = true, entryPrice = 2651.20),
            event(taken = true, entryPrice = 2650.80),
        )
        val pts = Journal.avgSlippagePoints(events)
        assertNotNull(pts)
        // +1.20 and +0.80 of price, i.e. 120 and 80 points on gold's 0.01 step.
        assertEquals(1.00, pts!!, 1e-9)
        assertNull(Journal.avgSlippagePoints(listOf(event(taken = true))))
    }
}
