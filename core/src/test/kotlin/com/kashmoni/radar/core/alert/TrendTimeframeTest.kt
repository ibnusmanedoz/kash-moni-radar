package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.ScanEngine
import com.kashmoni.radar.core.strategy.Strategies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin
import kotlin.random.Random

/** v1.18 — any trend / entry timeframe pair, and real trend candles attached to the entry chart. */
class TrendTimeframeTest {

    private val t0 = 1_760_000_400L - 1_760_000_400L % 86_400

    private fun walk(n: Int, tf: Int, seed: Int = 3): CandleSeries {
        val rnd = Random(seed)
        val out = ArrayList<Candle>()
        var p = 100.0
        for (i in 0 until n) {
            val o = p
            val c = o + (if (i < n / 2) 0.01 else -0.01) + rnd.nextDouble(-0.2, 0.2) + 0.1 * sin(i / 7.0)
            out += Candle(t0 + i * tf * 60L, o, maxOf(o, c) + rnd.nextDouble(0.0, 0.1), minOf(o, c) - rnd.nextDouble(0.0, 0.1), c)
            p = c
        }
        return CandleSeries("T", tf, out)
    }

    /** Real 1h candles built the way an exchange would, from the same 1m data. */
    private fun bucketsOf(s: CandleSeries, minutes: Int): CandleSeries {
        val span = minutes * 60L
        val out = ArrayList<Candle>()
        for (k in s.candles) {
            val b = Math.floorDiv(k.timeSec, span) * span
            val last = out.lastOrNull()
            if (last == null || last.timeSec != b) out += Candle(b, k.open, k.high, k.low, k.close)
            else out[out.size - 1] = last.copy(high = maxOf(last.high, k.high), low = minOf(last.low, k.low), close = k.close)
        }
        return CandleSeries("T", minutes, out)
    }

    @Test
    fun realTrendCandles_giveTheSameTrendAsRebuildingThem_withoutPeekingAhead() {
        val m1 = walk(6000, 1)
        val h1 = bucketsOf(m1, 60)
        val rebuilt = HtfBars.build(m1, 60)
        val withReal = HtfBars.build(m1.withHigher(mapOf(60 to h1)), 60)
        for (i in m1.candles.indices) {
            assertEquals(rebuilt.done[i], withReal.done[i])
            val d = rebuilt.done[i]
            if (d >= 0) assertEquals(rebuilt.c[d], withReal.c[d], 1e-9)
        }
        // only the trend candles from the last 300 hours: the older part is rebuilt, the rest real
        val recent = CandleSeries("T", 60, h1.candles.takeLast(40))
        val mixed = HtfBars.build(m1.withHigher(mapOf(60 to recent)), 60)
        assertEquals(rebuilt.done.last(), mixed.done.last())
        assertEquals(rebuilt.c[rebuilt.done.last()], mixed.c[mixed.done.last()], 1e-9)
        // the open hour is never used, even though the real feed already has it
        for (i in m1.candles.indices) {
            val d = withReal.done[i]
            val barClose = m1.candles[i].timeSec + 60
            if (d >= 0) assertTrue(h1.candles[d].timeSec + 3600 <= barClose)
            if (d + 1 < h1.size) assertTrue(h1.candles[d + 1].timeSec + 3600 > barClose)
        }
    }

    @Test
    fun withJust300EntryCandles_realTrendCandlesStillGiveATrend() {
        val m1 = walk(30_000, 1)
        val short = CandleSeries("T", 1, m1.candles.takeLast(300))
        val h1 = CandleSeries("T", 60, bucketsOf(m1, 60).candles.takeLast(300))
        val bare = Condition.HtfTrend(up = true, htfMinutes = 60).signal(short).any { it } || Condition.HtfTrend(up = false, htfMinutes = 60).signal(short).any { it }
        assertFalse("300 one-minute candles are 5 hours: no 1h EMA50 without real candles", bare)
        val withReal = short.withHigher(mapOf(60 to h1))
        val any = Condition.HtfTrend(up = true, htfMinutes = 60).signal(withReal).any { it } || Condition.HtfTrend(up = false, htfMinutes = 60).signal(withReal).any { it }
        assertTrue(any)
        // attached candles survive dropping the forming bar
        assertEquals(h1, withReal.closedOnly().higher[60])
    }

    @Test
    fun timeframeChoices_defaultTo1hAnd15m_andFixImpossiblePairs() {
        val d = Strategies.tzeOptionsOf(60, 15, EntryTrigger.CANDLE, TrendMode.STRUCTURE_EMA, TargetMode.FIXED_2R)
        assertEquals(Timeframe.H1, d.trendTf); assertEquals(Timeframe.M15, d.entryTf)
        val scalp = Strategies.tzeOptionsOf(5, 1, EntryTrigger.STOCH, TrendMode.EMA, TargetMode.FIXED_2R)
        assertEquals(Timeframe.M5, scalp.trendTf); assertEquals(Timeframe.M1, scalp.entryTf)
        // entry not below the trend chart → nearest allowed one
        val bad = Strategies.tzeOptionsOf(15, 60, EntryTrigger.CANDLE, TrendMode.EMA, TargetMode.FIXED_2R)
        assertTrue(bad.entryTf.minutes < 15)
        assertEquals(listOf(Timeframe.M1), Strategies.entryTfsFor(Timeframe.M5))
        assertTrue(Strategies.entryTfsFor(Timeframe.D1).all { it.minutes >= 30 })
        val saved = Strategies.tzeOptions
        try {
            Strategies.tzeOptions = scalp
            val fam = Strategies.active.filter { it.id.startsWith("tze-") }
            assertEquals(7, fam.size)
            assertTrue(fam.all { it.trendTf == Timeframe.M5 && it.entryTf.single() == Timeframe.M1 })
            assertTrue(fam.all { (it.long.single() as TrendZoneEntry).htfMinutes == 5 })
            assertTrue(fam.first().summary.startsWith("5m trend"))
            // a 5000-bar 1m scan loads enough 5m trend candles to cover it
            assertTrue(ScanEngine.trendBarsFor(fam, 5, 5000) >= 1000)
        } finally {
            Strategies.tzeOptions = saved
        }
    }

    @Test
    fun oldSettingsStillLoad_withTheDefaults() {
        val st = AppSettings()
        assertEquals(60, st.tzeTrendTfMin)
        assertEquals(15, st.tzeTfMin)
        assertFalse(st.tzeAsked)
    }
}
