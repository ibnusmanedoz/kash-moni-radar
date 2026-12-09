package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.Levels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.15 — the user's 1h strategy on a hand-drawn chart: impulse with BOS, 0.5-0.786 pullback, engulfing. */
class FibPullbackTest {

    private val t0 = 1_760_000_000L

    /** o, h, l, c per bar. */
    private fun chart(bars: List<DoubleArray>) =
        CandleSeries("TEST", 60, bars.mapIndexed { i, b -> Candle(t0 + i * 3600L, b[0], b[1], b[2], b[3]) })

    private fun bar(o: Double, h: Double, l: Double, c: Double) = doubleArrayOf(o, h, l, c)

    /** Flat ~100, a swing high at bar 10 (102), leg start 98 at bar 15, impulse to 110.5 at bar 22,
     *  pullback to 102.5 (past 0.5 = 104.25, above 0.786 = 100.68), engulfing at bar 29, then up to 111. */
    private fun setup(deepLow: Double = 102.5): CandleSeries {
        val b = ArrayList<DoubleArray>()
        for (i in 0 until 10) b += bar(100.0, 100.5, 99.5, if (i % 2 == 0) 100.2 else 99.8)
        b += bar(100.0, 102.0, 99.6, 100.1)                           // 10: swing high 102
        for (i in 11 until 15) b += bar(100.0, 100.5, 99.5, 99.9)
        b += bar(99.9, 100.2, 98.0, 99.0)                             // 15: leg start 98
        val up = listOf(100.5, 102.0, 103.8, 105.5, 107.2, 108.9, 110.0)
        var prev = 99.0
        for (c in up) { b += bar(prev, c + 0.3, prev - 0.2, c); prev = c } // 16..22
        b[22] = bar(108.9, 110.5, 108.7, 110.0)                       // 22: leg end 110.5
        val down = listOf(109.0, 107.5, 106.0, 104.6, 103.4)          // 23..27
        prev = 110.0
        for (c in down) { b += bar(prev, prev + 0.2, c - 0.2, c); prev = c }
        b += bar(104.0, 104.1, deepLow, 103.0)                        // 28: bearish, the deepest low
        b += bar(102.9, 104.8, 102.8, 104.5)                          // 29: bullish engulfing
        prev = 104.5
        for (k in 1..8) { val c = 104.5 + k * 0.9; b += bar(prev, c + 0.3, prev - 0.2, c); prev = c } // 30..37 → 111.7
        return chart(b)
    }

    @Test
    fun signalsOnceOnTheEngulfingInTheZone_withTheLegsStopAndTarget() {
        val s = setup()
        val cond = Condition.FibPullback(Side.BULLISH)
        val sig = cond.signal(s)
        assertEquals(listOf(29), sig.indices.filter { sig[it] })
        val (stops, targets) = cond.exits(s)
        assertTrue(stops[29] < 102.8 && stops[29] > 102.3)             // just below the entry candle's low (102.8)
        val legStops = Condition.FibPullback(Side.BULLISH, stopAtCandle = false).exits(s).first
        assertTrue(legStops[29] < 98.0 && legStops[29] > 97.5)         // the old mode: beyond the leg's start
        assertEquals(110.5, targets[29], 1e-9)                           // the leg's end
    }

    @Test
    fun backtestAndAlertLevelsUseTheStructure_andTheTradeHitsTheLegsEnd() {
        val s = setup()
        val st = Strategies.byId("fib-impulse-pullback")!!
        val trades = Backtester.trades(s, st.long, Direction.LONG, st.stopAtr, st.targetR, st.maxBars)
        assertEquals(1, trades.size)
        val t = trades.single()
        assertEquals(29, t.entryBar)
        val stop = Condition.FibPullback(Side.BULLISH).exits(s).first[29]
        val expectedR = (110.5 - 104.5) / (104.5 - stop)
        assertEquals(expectedR, t.r, 1e-9)
        assertTrue("a tight stop under the entry candle makes it about 3:1 here", t.r > 2.5 && t.r < 4.0)

        val levels = Levels.fromStrategy(st, buy = true, series = s, market = MarketClass.FOREX, index = 29)
        assertNotNull(levels)
        assertEquals(stop, levels!!.stop, 1e-9)
        assertEquals(110.5, levels.target, 1e-9)
        assertEquals(expectedR, levels.rr, 1e-9)
    }

    @Test
    fun noTradeWhenThePullbackGoesBeyondTheDeepLevel() {
        val s = setup(deepLow = 100.0)                                   // below 0.786 (100.68)
        val sig = Condition.FibPullback(Side.BULLISH).signal(s)
        assertTrue(sig.none { it })
    }

    @Test
    fun theBearishMirrorSignalsToo() {
        val up = setup()
        // reflect every price around 200: highs become lows, the bullish chart becomes a bearish one
        val mirrored = CandleSeries("TEST", 60, up.candles.map { c -> Candle(c.timeSec, 200 - c.open, 200 - c.low, 200 - c.high, 200 - c.close) })
        val sig = Condition.FibPullback(Side.BEARISH).signal(mirrored)
        assertEquals(listOf(29), sig.indices.filter { sig[it] })
    }
}
