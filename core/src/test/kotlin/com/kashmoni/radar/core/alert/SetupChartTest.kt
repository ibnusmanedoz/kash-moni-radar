package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Strategies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin
import kotlin.random.Random

/** v1.20 — the setup chart shows exactly what the rules saw, and the equity curve adds up. */
class SetupChartTest {

    private val t0 = 1_760_000_400L - 1_760_000_400L % 86_400

    private fun market(n: Int = 1500, seed: Int = 5): CandleSeries {
        val rnd = Random(seed)
        val bars = ArrayList<Candle>()
        var p = 100.0
        for (i in 0 until n) {
            val o = p
            val c = o + 0.02 + rnd.nextDouble(-0.35, 0.35) + 0.15 * sin(i / 9.0)
            bars += Candle(t0 + i * 900L, o, maxOf(o, c) + rnd.nextDouble(0.0, 0.25), minOf(o, c) - rnd.nextDouble(0.0, 0.25), c)
            p = c
        }
        return CandleSeries("TEST", 15, bars)
    }

    @Test
    fun trendZoneEntry_layersMatchItsSteps_onTheLastBars() {
        val s = market()
        val c = TrendZoneEntry(side = Side.BULLISH, zone = ZoneType.VALUE, entry = EntryTrigger.STOCH)
        val chart = SetupChart.of(s, listOf(c), bars = 80)
        assertEquals(80, chart.size)
        assertEquals(s.candles.last(), chart.candles.last())
        assertNotNull(chart.trend); assertNotNull(chart.zone); assertNotNull(chart.stochK)
        val sig = c.signal(s)
        for (j in 0 until 80) {
            val i = s.size - 80 + j
            val st = c.stages(s, i)!!
            assertEquals("trend at $i", st[0].second, chart.trend!![j])
            assertEquals("entry at $i", sig[i], chart.signals[j])
            // an entry arrow only ever sits on shaded (trend) bars
            if (chart.signals[j]) assertTrue(chart.trend!![j])
        }
        assertEquals(chart.size - 1, chart.indexOf(s.candles.last().timeSec + 60))
    }

    @Test
    fun htfStochZone_showsTrendAndStochastic_andEquityCurveAddsUp() {
        val s = market()
        val strat = Strategies.byId("htf-stoch-zone")!!
        val chart = SetupChart.of(s, strat.conditions(Direction.LONG))
        assertNotNull(chart.trend)
        assertNotNull(chart.stochK)
        assertEquals("Stochastic 8,3,3", chart.stochLabel)
        val r = Backtester.run(s, strat.conditions(Direction.LONG), Direction.LONG, strat.stopAtr, strat.targetR, strat.maxBars, 0.1)
        assertEquals(r.trades, r.curve.size)
        if (r.trades > 0) assertEquals(r.totalR, r.curve.last(), 1e-9)
    }
}
