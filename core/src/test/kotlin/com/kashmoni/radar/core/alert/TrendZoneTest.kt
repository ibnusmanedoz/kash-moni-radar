package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Strategies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** v1.17 — Trend + Zone + Entry: 1h trend, seven zones, candle/stochastic triggers, tight stops. */
class TrendZoneTest {

    private val t0 = 1_760_000_400L - 1_760_000_400L % 86_400   // midnight UTC

    /** 15m bars: a random walk that trends up for a while, then down, with wiggles in between. */
    private fun market(n: Int = 4000, seed: Int = 7, tf: Int = 15): CandleSeries {
        val rnd = Random(seed)
        val bars = ArrayList<Candle>()
        var p = 100.0
        for (i in 0 until n) {
            val drift = if (i < n / 2) 0.02 else -0.02
            val o = p
            val c = o + drift + rnd.nextDouble(-0.35, 0.35) + 0.15 * sin(i / 9.0)
            val h = maxOf(o, c) + rnd.nextDouble(0.0, 0.25)
            val l = minOf(o, c) - rnd.nextDouble(0.0, 0.25)
            bars += Candle(t0 + i * tf * 60L, o, h, l, c)
            p = c
        }
        return CandleSeries("TEST", tf, bars)
    }

    @Test
    fun htfTrend_readsUpThenDown_andNeverPeeksAtTheOpenHour() {
        val s = market(n = 4002)
        val htf = HtfBars.build(s, 60)
        val st = HtfStructure.of(htf, TrendMode.STRUCTURE_EMA)
        val first = (1000 until 2000).count { st.trend.getOrElse(htf.done[it]) { 0 } == 1 }
        val second = (3000 until 4000).count { st.trend.getOrElse(htf.done[it]) { 0 } == -1 }
        assertTrue("uptrend half should read up most of the time ($first)", first > 500)
        assertTrue("downtrend half should read down most of the time ($second)", second > 500)
        // the last bar is mid-hour: changing it must not change the 1h reading on it
        val last = s.size - 1
        val tampered = CandleSeries("TEST", 15, s.candles.mapIndexed { i, c -> if (i == last) c.copy(close = 1.0, low = 0.5) else c })
        val h2 = HtfBars.build(tampered, 60)
        assertEquals(htf.done[last], h2.done[last])
        assertEquals(st.trend[htf.done[last]], HtfStructure.of(h2, TrendMode.STRUCTURE_EMA).trend[h2.done[last]])
    }

    @Test
    fun everyZoneAndTrigger_tradesOnlyWithTheTrend_withTightStopsAndAtLeast2R() {
        val s = market()
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        val htf = HtfBars.build(s, 60)
        var anySignals = 0
        for (zone in ZoneType.entries) for (entry in EntryTrigger.entries) for (target in TargetMode.entries) for (side in Side.entries) {
            val c = TrendZoneEntry(side = side, zone = zone, entry = entry, target = target)
            val sig = c.signal(s)
            val (stops, targets) = c.exits(s)
            val st = HtfStructure.of(htf, c.trend)
            val bull = side == Side.BULLISH
            for (i in sig.indices) {
                if (!sig[i]) continue
                anySignals++
                assertEquals("$zone/$entry: trades only with the 1h trend", if (bull) 1 else -1, st.trend[htf.done[i]])
                val entryPx = s.closes[i]
                val risk = abs(entryPx - stops[i])
                assertTrue("$zone/$entry: stop on the right side", if (bull) stops[i] < entryPx else stops[i] > entryPx)
                // tight: just beyond the entry candle (or the 3 candles of a star) + 0.1 ATR
                val from = maxOf(0, i - 2)
                var ext = if (bull) s.lows[i] else s.highs[i]
                for (j in from..i) ext = if (bull) minOf(ext, s.lows[j]) else maxOf(ext, s.highs[j])
                val beyond = if (bull) ext - stops[i] else stops[i] - ext
                assertTrue("$zone/$entry: buffer is at most 0.1 ATR beyond the entry candles", beyond <= 0.1 * atr[i] + 1e-9)
                val reward = abs(targets[i] - entryPx)
                if (target == TargetMode.FIXED_2R) assertEquals(2.0 * risk, reward, 1e-9)
                else assertTrue("$zone: next swing is never closer than 2R", reward >= 2.0 * risk - 1e-9)
            }
            // and the backtester runs it end to end
            Backtester.trades(s, listOf(c), if (bull) Direction.LONG else Direction.SHORT, 1.0, 2.0, 48)
        }
        assertTrue("the synthetic market should produce some setups ($anySignals)", anySignals > 20)
    }

    @Test
    fun sessionSweep_onlyFiresAtTheLondonOrNewYorkOpen() {
        val s = market()
        for (side in Side.entries) {
            val sig = TrendZoneEntry(side = side, zone = ZoneType.SESSION_SWEEP).signal(s)
            for (i in sig.indices) if (sig[i]) {
                // the trigger is at most 2 bars after the sweep bar, so allow the window + 30 minutes
                val hourMin = (s.candles[i].timeSec % 86_400L) / 60L
                assertTrue("hour ${hourMin / 60}", hourMin in 7 * 60..10 * 60 + 30 || hourMin in 12 * 60..15 * 60 + 30)
            }
        }
    }

    @Test
    fun theFamily_isSevenStrategiesThatFollowTheOptions() {
        val saved = Strategies.tzeOptions
        try {
            Strategies.tzeOptions = Strategies.TzeOptions(entryTf = com.kashmoni.radar.core.market.Timeframe.M5, entry = EntryTrigger.STOCH)
            val fam = Strategies.active.filter { it.id.startsWith("tze-") }
            assertEquals(7, fam.size)
            assertTrue(fam.all { it.entryTf.single().minutes == 5 })
            assertTrue(fam.all { (it.long.single() as TrendZoneEntry).entry == EntryTrigger.STOCH })
            // the retired classics still resolve, so old alerts keep working
            assertTrue(Strategies.byId("pullback-ema")!!.retired)
            assertTrue(Strategies.active.none { it.id == "pullback-ema" })
        } finally {
            Strategies.tzeOptions = saved
        }
    }
}
