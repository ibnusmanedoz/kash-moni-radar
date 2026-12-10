package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin
import kotlin.random.Random

/** v1.19 — "getting ready": every part of an alert holds except one. */
class UpcomingTest {

    private val t0 = 1_760_000_400L - 1_760_000_400L % 86_400

    private fun market(n: Int = 4000, seed: Int = 7, tf: Int = 15): CandleSeries {
        val rnd = Random(seed)
        val bars = ArrayList<Candle>()
        var p = 100.0
        for (i in 0 until n) {
            val drift = if (i < n / 2) 0.02 else -0.02
            val o = p
            val c = o + drift + rnd.nextDouble(-0.35, 0.35) + 0.15 * sin(i / 9.0)
            bars += Candle(t0 + i * tf * 60L, o, maxOf(o, c) + rnd.nextDouble(0.0, 0.25), minOf(o, c) - rnd.nextDouble(0.0, 0.25), c)
            p = c
        }
        return CandleSeries("TEST", tf, bars)
    }

    private fun rule(vararg c: Condition, match: Match = Match.ALL) =
        AlertRule(id = "r", name = "Test", symbol = "TEST", timeframeMin = 15, conditions = c.toList(), match = match, direction = AlertDirection.BUY)

    /** The series cut so bar [i] is the last closed one, judged a moment after it closed. */
    private fun upTo(s: CandleSeries, i: Int) = CandleSeries(s.symbol, s.timeframeMinutes, s.candles.subList(0, i + 1))
    private fun closeOf(s: CandleSeries, i: Int) = s.candles[i].timeSec + s.timeframeMinutes * 60L + 5

    @Test
    fun trendAndZoneDone_waitingForTheEntry_isGettingReady() {
        val s = market()
        val tze = TrendZoneEntry(side = Side.BULLISH, zone = ZoneType.VALUE)
        val r = rule(tze)
        var ready = 0
        var fired = 0
        for (i in 600 until 2000 step 7) {
            val cut = upTo(s, i)
            val st = tze.stages(cut, i)!!
            val u = Readiness.of(r, cut, closeOf(s, i))
            if (st[0].second && st[1].second && !st[2].second) {
                ready++
                assertNotNull(u)
                assertEquals(listOf("1h trend up", "price in the ${ZoneType.VALUE.label} zone"), u!!.met)
                assertTrue(u.waiting.startsWith("a bullish reversal candle"))
            } else {
                assertNull(u)
            }
            if (st.all { it.second }) fired++
        }
        assertTrue("an uptrend with wiggles should sit in the value zone sometimes ($ready)", ready > 0)
        // only the entry can be the missing step: the entry never holds without trend and zone
        for (i in 600 until 4000 step 11) {
            val st = tze.stages(upTo(s, i), i)!!
            if (st[2].second) assertTrue(st[0].second && st[1].second)
        }
    }

    @Test
    fun plainConditions_oneOfTwoMissing_andAnyOfIsNeverReady() {
        val s = market(n = 300)
        val i = s.size - 1
        val px = s.candles[i].close
        val now = closeOf(s, i)
        val u = Readiness.of(rule(Condition.PriceCompare(px - 1, Compare.GREATER), Condition.PriceCompare(px - 1, Compare.LESS)), s, now)
        assertNotNull(u)
        assertEquals("Price is below ${Condition.fmt(px - 1)}", u!!.waiting)
        // both met = it fires, not "getting ready"; both missing = too far
        assertNull(Readiness.of(rule(Condition.PriceCompare(px - 1, Compare.GREATER), Condition.PriceCompare(px + 1, Compare.LESS)), s, now))
        assertNull(Readiness.of(rule(Condition.PriceCompare(px + 1, Compare.GREATER), Condition.PriceCompare(px - 1, Compare.LESS)), s, now))
        // a single plain condition has no "steps"
        assertNull(Readiness.of(rule(Condition.PriceCompare(px + 1, Compare.GREATER)), s, now))
        assertNull(Readiness.of(rule(Condition.PriceCompare(px - 1, Compare.GREATER), Condition.PriceCompare(px - 1, Compare.LESS), match = Match.ANY), s, now))
        // switched off or a spent one-shot: nothing
        assertNull(Readiness.of(rule(Condition.PriceCompare(px - 1, Compare.GREATER), Condition.PriceCompare(px - 1, Compare.LESS)).copy(enabled = false), s, now))
    }
}
