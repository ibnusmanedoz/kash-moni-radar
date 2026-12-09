package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.plan.SettleReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/** v1.16 — 1h trend + stochastic zone entries with a take-profit that is a condition, not a price. */
class StochZoneTest {

    private val t0 = 1_760_000_400L - 1_760_000_400L % 3600   // on the hour

    /** 15m bars: an up-drifting wave, so the stochastic cycles through both zones. */
    private fun wave(n: Int = 600, drift: Double = 0.02): CandleSeries {
        val bars = ArrayList<Candle>()
        var prev = 100.0
        for (i in 0 until n) {
            val c = 100.0 + 4.0 * sin(i / 5.0) + drift * i
            val h = maxOf(prev, c) + 0.3
            val l = minOf(prev, c) - 0.3
            bars += Candle(t0 + i * 900L, prev, h, l, c)
            prev = c
        }
        return CandleSeries("TEST", 15, bars)
    }

    @Test
    fun htfTrend_neverUsesTheUnfinishedHour() {
        val s = wave(n = 602, drift = 0.15)                          // a clear uptrend; the last bar sits mid-hour
        val up = Condition.HtfTrend(up = true).signal(s)
        assertTrue("an uptrend should be found after warm-up", up.drop(300).count { it } > 200)
        // Smash the last bar's close: it belongs to the hour still in progress, so the
        // trend reading on that bar must not change.
        val last = s.size - 1
        val tampered = CandleSeries("TEST", 15, s.candles.mapIndexed { i, c -> if (i == last) c.copy(close = 1.0, low = 0.5) else c })
        val upT = Condition.HtfTrend(up = true).signal(tampered)
        assertEquals(up[last], upT[last])
    }

    @Test
    fun conditionExit_closesWhenKReachesTheOppositeZone_andSettleAgrees() {
        val s = wave()
        val cond = Condition.StochZoneTrade(Side.BULLISH)
        val trades = Backtester.trades(s, listOf(cond), Direction.LONG, 1.0, 2.0, 48)
        assertTrue("the wave should give several trades", trades.size >= 3)
        val k = Stochastic.compute(s.highs, s.lows, s.closes).k
        val stops = cond.exits(s).first
        for (t in trades) {
            val entry = s.closes[t.entryBar]
            val risk = entry - stops[t.entryBar]
            if (t.r > -1.0 + 1e-9) {
                // not stopped: either %K reached 80 on the exit bar, or the time-out
                val tookProfit = k[t.exitBar] > 80.0
                val timedOut = t.exitBar - t.entryBar == 48
                assertTrue(tookProfit || timedOut)
                assertEquals((s.closes[t.exitBar] - entry) / risk, t.r, 1e-9)
            }
        }
        // the journal's settle replays the first trade the same way
        val st = Strategies.byId("htf-stoch-zone")!!.copy(long = listOf(cond))
        val first = trades.first()
        val levels = Levels.fromStrategy(st, buy = true, series = s, market = MarketClass.FOREX, index = first.entryBar)
        assertNotNull(levels)
        assertTrue(levels!!.indicatorExit)
        assertEquals(stops[first.entryBar], levels.stop, 1e-9)
        val settled = Levels.settle(levels.copy(costPct = 0.0), s, first.entryBar)
        assertEquals(first.exitBar, first.entryBar + settled.bars)
        assertEquals(first.r, settled.r, 1e-9)
        assertTrue(settled.reason == SettleReason.TARGET || settled.reason == SettleReason.STOP || settled.reason == SettleReason.TIMEOUT)
        // and the alert's text says how the take profit works instead of a price
        assertTrue(Levels.planLine(levels, null).contains("TP when"))
    }
}
