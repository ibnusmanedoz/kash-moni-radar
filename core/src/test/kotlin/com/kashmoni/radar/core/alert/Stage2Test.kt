package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.indicators.Supertrend
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.news.NewsCalendar
import com.kashmoni.radar.core.news.NewsEvent
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage2Test {

    private val tf = 5
    private val t0 = 1_760_000_000L

    private fun series(vararg closes: Double, symbol: String = "TEST", minutes: Int = tf): CandleSeries {
        val bars = closes.mapIndexed { i, c ->
            val o = if (i == 0) c else closes[i - 1]
            Candle(t0 + i * minutes * 60L, o, maxOf(o, c) + 0.5, minOf(o, c) - 0.5, c, volume = 100.0)
        }
        return CandleSeries(symbol, minutes, bars)
    }

    private fun nowAfter(s: CandleSeries) = s.candles.last().timeSec + s.timeframeMinutes * 60L + 1

    @Test
    fun bullishEngulfing_isDetected() {
        val bars = listOf(
            Candle(t0, 100.0, 100.5, 99.5, 100.0),
            Candle(t0 + 300, 101.0, 101.2, 99.8, 100.0),   // bearish
            Candle(t0 + 600, 99.9, 101.6, 99.7, 101.5),    // engulfs it
        )
        val s = CandleSeries("T", 5, bars)
        assertEquals("Bullish engulfing", Patterns.bullish(s, 2))
        assertNull(Patterns.bearish(s, 2))
        assertTrue(Condition.CandlePattern(Side.BULLISH, Patterns.Kind.ENGULFING).test(s, 2))
        assertFalse(Condition.CandlePattern(Side.BULLISH, Patterns.Kind.PIN_BAR).test(s, 2))
    }

    @Test
    fun volumeSpike_needsVolume() {
        val bars = (0 until 25).map { Candle(t0 + it * 300L, 100.0, 101.0, 99.0, 100.0, volume = if (it == 24) 500.0 else 100.0) }
        val s = CandleSeries("T", 5, bars)
        assertTrue(Condition.VolumeSpike(2.0, 20).test(s, 24))
        assertFalse(Condition.VolumeSpike(2.0, 20).test(s, 23))
        val noVol = CandleSeries("T", 5, bars.map { it.copy(volume = 0.0) })
        assertFalse(Condition.VolumeSpike(2.0, 20).test(noVol, 24))
    }

    @Test
    fun supertrend_flipsDownThenUp() {
        val up = (0 until 40).map { 100.0 + it }
        val down = (0 until 40).map { 139.0 - it * 2 }
        val back = (0 until 40).map { 61.0 + it * 2 }
        val s = series(*(up + down + back).toDoubleArray())
        val st = Supertrend.compute(s.highs, s.lows, s.closes)
        assertEquals(1, st.dir[35])
        assertEquals(-1, st.dir[75])
        assertEquals(1, st.dir[s.size - 1])
        val flipsDown = Condition.SupertrendFlip(Side.BEARISH).signal(s).count { it }
        val flipsUp = Condition.SupertrendFlip(Side.BULLISH).signal(s).count { it }
        assertEquals(1, flipsDown)
        assertEquals(1, flipsUp)
        assertTrue(Condition.SupertrendDir(Side.BULLISH).test(s, s.size - 1))
    }

    @Test
    fun twoStep_firesWhenStep2FollowsStep1WithinWindow() {
        // step 1: price crosses above 100 at bar 2; step 2: price above 105 at bar 5
        val s = series(98.0, 99.0, 101.0, 102.0, 104.0, 106.0)
        val r = AlertRule(
            "a", "two", "TEST", tf, listOf(Condition.PriceCross(100.0, Cross.ABOVE)),
            step2 = listOf(Condition.PriceCompare(105.0, Compare.GREATER)), step2WithinBars = 5,
        )
        assertNotNull(AlertEvaluator.evaluate(r, s, nowAfter(s)))
        val tooLate = r.copy(step2WithinBars = 2)
        assertNull(AlertEvaluator.evaluate(tooLate, s, nowAfter(s)))
        // after it fired, the same step-1 event can't fire it again
        val fired = AlertEvaluator.afterFire(r, AlertEvaluator.evaluate(r, s, nowAfter(s))!!, nowAfter(s))
        val s2 = series(98.0, 99.0, 101.0, 102.0, 104.0, 106.0, 107.0)
        assertNull(AlertEvaluator.evaluate(fired, s2, nowAfter(s2)))
    }

    @Test
    fun confirmation_onOtherTimeframe() {
        val entry = series(98.0, 99.0, 101.0)
        val h1Up = series(*(0 until 60).map { 100.0 + it }.toDoubleArray(), minutes = 60)
        val h1Down = series(*(0 until 60).map { 200.0 - it }.toDoubleArray(), minutes = 60)
        val r = AlertRule(
            "a", "mtf", "TEST", tf, listOf(Condition.PriceCross(100.0, Cross.ABOVE)),
            confirm = listOf(TfCondition(60, Condition.MaCompare(20, 50, Compare.GREATER))),
        )
        val now = maxOf(nowAfter(entry), nowAfter(h1Up))
        assertNotNull(AlertEvaluator.evaluate(r, entry, now, mapOf(60 to h1Up)))
        assertNull(AlertEvaluator.evaluate(r, entry, now, mapOf(60 to h1Down)))
        assertNull("no data = not confirmed", AlertEvaluator.evaluate(r, entry, now))
    }

    @Test
    fun newsNear_usesTheCalendar() {
        val s = series(1.10, 1.11, 1.12, symbol = "EURUSD")
        val closeOfLast = s.candles.last().timeSec + tf * 60L
        val saved = NewsCalendar.events
        try {
            NewsCalendar.events = listOf(NewsEvent(closeOfLast - 600, "USD", "CPI", "High"))
            assertTrue(Condition.NewsNear(0, 30).test(s, s.size - 1))
            assertFalse(Condition.NewsNear(0, 5).test(s, s.size - 1))
            assertNotNull(NewsCalendar.near("EURUSD", closeOfLast, 15, 15))
            assertNull("synthetics ignore news", NewsCalendar.near("R_50", closeOfLast, 15, 15))
            NewsCalendar.events = listOf(NewsEvent(closeOfLast - 600, "JPY", "BoJ", "High"))
            assertNull(NewsCalendar.near("EURUSD", closeOfLast, 15, 15))
        } finally {
            NewsCalendar.events = saved
        }
    }

    @Test
    fun grade_risesWithConfirmations() {
        val up = series(*(0 until 80).map { 100.0 + it * 0.8 }.toDoubleArray())
        val htfUp = series(*(0 until 80).map { 100.0 + it }.toDoubleArray(), minutes = 60)
        val htfDown = series(*(0 until 80).map { 200.0 - it }.toDoubleArray(), minutes = 60)
        val good = Grader.grade(up, buy = true, htf = htfUp, btc = null)!!
        val bad = Grader.grade(up, buy = true, htf = htfDown, btc = null)!!
        assertTrue(good.ok.contains("higher-TF trend"))
        assertTrue(bad.missing.contains("higher-TF trend"))
        assertTrue(good.grade.ordinal <= bad.grade.ordinal)
        assertTrue(Grade.A.atLeast(Grade.B))
        assertFalse(Grade.C.atLeast(Grade.B))
    }

    @Test
    fun backtestCosts_reduceR() {
        val closes = (0 until 60).map { 100.0 + (it % 10) }.toDoubleArray()
        val s = series(*closes)
        val c = listOf(Condition.PriceCross(104.5, Cross.ABOVE))
        val free = Backtester.run(s, c, Direction.LONG, 1.5, 2.0, 48)
        val paid = Backtester.run(s, c, Direction.LONG, 1.5, 2.0, 48, costPct = 0.2)
        assertEquals(free.trades, paid.trades)
        assertTrue(paid.totalR < free.totalR)
    }

    @Test
    fun newRuleFields_roundTrip() {
        val r = AlertRule(
            "x", "n", "EURUSD", 15,
            listOf(Condition.CandlePattern(Side.BEARISH, Patterns.Kind.STAR), Condition.NewsNear(5, 10)),
            confirm = listOf(TfCondition(240, Condition.SupertrendDir(Side.BEARISH))),
            step2 = listOf(Condition.VolumeSpike(), Condition.SupertrendFlip()),
            minGrade = Grade.B, newsPause = true,
        )
        val back = RadarJson.decodeFromString<AlertRule>(RadarJson.encodeToString(r))
        assertEquals(r, back)
        // an alert saved by the previous version still loads
        val old = """{"id":"o","name":"old","symbol":"BTCUSDT","timeframeMin":5,"conditions":[{"type":"rsi_cross","level":30.0,"cross":"ABOVE","period":14}]}"""
        val o = RadarJson.decodeFromString<AlertRule>(old)
        assertTrue(o.confirm.isEmpty() && o.step2.isEmpty() && o.minGrade == null && !o.newsPause)
    }
}
