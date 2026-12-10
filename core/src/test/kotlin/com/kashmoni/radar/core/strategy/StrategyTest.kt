package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.RadarJson
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.indicators.Macd
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategyTest {

    private val t0 = 1_760_000_000L

    /** open = previous close, high/low 0.2 beyond the body. */
    private fun tape(closes: List<Double>, tfMin: Int = 5): CandleSeries {
        val bars = closes.mapIndexed { i, c ->
            val o = if (i == 0) c else closes[i - 1]
            Candle(t0 + i * tfMin * 60L, o, maxOf(o, c) + 0.2, minOf(o, c) - 0.2, c)
        }
        return CandleSeries("TEST", tfMin, bars)
    }

    @Test
    fun catalog_hasTheFourteenSpecStrategies() {
        assertEquals(26, Strategies.all.size)            // 19 classic (17 retired in v1.17) + 7 Trend + Zone + Entry
        assertEquals(26, Strategies.all.map { it.id }.toSet().size)
        assertEquals(9, Strategies.active.size)          // 7 zones + the trader's Fib pullback and Stochastic zone
        for (s in Strategies.all.filter { it.available }) {
            assertTrue("${s.id} long rules", s.long.isNotEmpty())
            assertTrue("${s.id} short rules", s.short.isNotEmpty())
        }
        assertTrue(Strategies.byId("news-straddle")!!.available)
    }

    @Test
    fun everyStrategyCondition_canBeSavedAsAnAlert() {
        val conds = Strategies.all.flatMap { it.long + it.short }
        val rule = AlertRule("x", "all", "BTCUSDT", 5, conds)
        val back = RadarJson.decodeFromString<AlertRule>(RadarJson.encodeToString(rule))
        assertEquals(rule, back)
    }

    @Test
    fun backtest_winningLongHitsItsTarget() {
        // 100,101,…,129: cross above 120.5 at bar 21 (close 121). ATR(14) = 1.4 → risk 2.1,
        // target 1.9R = 124.99: bar 24's high is 124.2, bar 25's is 125.2 → exits on bar 25.
        val s = tape((0..29).map { 100.0 + it })
        val r = Backtester.run(s, listOf(Condition.PriceCross(120.5, Cross.ABOVE)), Direction.LONG, 1.5, 1.9, 48)
        assertEquals(1, r.trades)
        assertEquals(1, r.wins)
        assertEquals(1.9, r.expectancyR, 1e-9)
        assertEquals(0.0, r.maxDrawdownR, 1e-9)
        val t = Backtester.trades(s, listOf(Condition.PriceCross(120.5, Cross.ABOVE)), Direction.LONG, 1.5, 1.9, 48).single()
        assertEquals(21, t.entryBar)
        assertEquals(25, t.exitBar)
    }

    @Test
    fun backtest_losingLongIsStoppedForMinus1R() {
        // up to 121 (bar 21), then down one point a bar: stop 118.9 is hit at bar 23 (low 118.8)
        val closes = (0..21).map { 100.0 + it } + (1..8).map { 121.0 - it }
        val trades = Backtester.trades(tape(closes), listOf(Condition.PriceCross(120.5, Cross.ABOVE)), Direction.LONG, 1.5, 2.0, 48)
        assertEquals(1, trades.size)
        assertEquals(-1.0, trades[0].r, 1e-9)
        assertEquals(23, trades[0].exitBar)
    }

    @Test
    fun backtest_tradeStillOpenAtTheEndIsNotCounted() {
        val s = tape((0..22).map { 100.0 + it })      // enters at bar 21, data ends at 22
        val r = Backtester.run(s, listOf(Condition.PriceCross(120.5, Cross.ABOVE)), Direction.LONG, 1.5, 2.0, 48)
        assertEquals(0, r.trades)
    }

    @Test
    fun ranker_respectsLegalityAndSessionGuard() {
        val spot = Instruments.resolve("BTCUSDT")!!
        val fut = Instruments.resolve("BTCUSDT.P")!!
        val r50 = Instruments.resolve("R_50")!!
        val r10 = Instruments.resolve("R_10")!!
        val pullback = Strategies.byId("pullback-ema")!!
        val synth = Strategies.byId("synth-momentum")!!
        val asian = Strategies.byId("asian-fade")!!
        val eur = Instruments.resolve("EURUSD")!!

        assertFalse("spot crypto can't short", Ranker.isLegal(pullback, spot, Direction.SHORT, null))
        assertTrue(Ranker.isLegal(pullback, fut, Direction.SHORT, null))
        assertTrue(Ranker.isLegal(synth, r50, Direction.LONG, null))
        assertFalse("synth-momentum is R_50+ only", Ranker.isLegal(synth, r10, Direction.LONG, null))

        val london = MarketState(TrendTag.RANGE, VolTag.QUIET, Session.LONDON, null, null, 15.0, 0.6)
        val asia = london.copy(session = Session.ASIAN)
        assertNull("asian-fade hidden in London", Ranker.score(asian, eur, Direction.LONG, london, null))
        assertNotNull(Ranker.score(asian, eur, Direction.LONG, asia, null))
    }

    @Test
    fun ranker_prefersStrategiesThatFitTheCondition() {
        val eur = Instruments.resolve("EURUSD")!!
        val trendingLondon = MarketState(TrendTag.UP, VolTag.NORMAL, Session.LONDON, BiasTag.UP, null, 30.0, 1.0)
        val pullbackLong = Ranker.score(Strategies.byId("pullback-ema")!!, eur, Direction.LONG, trendingLondon, null)!!
        val pullbackShort = Ranker.score(Strategies.byId("pullback-ema")!!, eur, Direction.SHORT, trendingLondon, null)!!
        val meanRevert = Ranker.score(Strategies.byId("range-mean-revert")!!, eur, Direction.LONG, trendingLondon, null)!!
        assertTrue(pullbackLong.score > pullbackShort.score)
        assertTrue(pullbackLong.score > meanRevert.score)
        assertTrue(pullbackLong.whyNow.contains("trending up"))
    }

    @Test
    fun btcDownGuard_penalisesSpotLongs() {
        val spot = Instruments.resolve("ETHUSDT")!!
        val up = MarketState(TrendTag.UP, VolTag.NORMAL, Session.NY, BiasTag.UP, BiasTag.UP, 30.0, 1.0)
        val down = up.copy(btc = BiasTag.DOWN)
        val s = Strategies.byId("pullback-ema")!!
        val a = Ranker.score(s, spot, Direction.LONG, up, null)!!
        val b = Ranker.score(s, spot, Direction.LONG, down, null)!!
        assertTrue(b.score <= a.score - 20)
        assertTrue(b.whyNot.any { it.startsWith("BTC 4h down") })
    }

    @Test
    fun sessions_followTheExchangeClocks() {
        // 2025-10-09 is still British Summer Time: London opens 07:00 UTC, New York runs 12:00–21:00 UTC.
        val summer = 1_760_054_400L - Math.floorMod(1_760_054_400L, 86_400L)   // a UTC midnight
        assertEquals(Session.ASIAN, Session.at(summer + 6 * 3600 + 3599))
        assertEquals(Session.LONDON, Session.at(summer + 7 * 3600))
        assertEquals(Session.LONDON, Session.at(summer + 11 * 3600 + 3599))
        assertEquals(Session.NY, Session.at(summer + 12 * 3600))
        assertEquals(Session.NY, Session.at(summer + 20 * 3600 + 3599))
        assertEquals(Session.LATE, Session.at(summer + 21 * 3600))

        // A winter day (Jan 2026, both zones on standard time): London 08:00–13:00 UTC, New York 13:00–22:00.
        val winter = 1_768_000_000L - Math.floorMod(1_768_000_000L, 86_400L)
        assertEquals(Session.ASIAN, Session.at(winter + 7 * 3600 + 3599))
        assertEquals(Session.LONDON, Session.at(winter + 8 * 3600))
        assertEquals(Session.NY, Session.at(winter + 13 * 3600))
        assertEquals(Session.LATE, Session.at(winter + 22 * 3600))
    }

    @Test
    fun marketReader_seesAnUptrend() {
        val closes = (0 until 120).map { 100.0 + it * 0.5 + if (it % 3 == 0) -0.3 else 0.0 }
        val state = MarketReader.read(tape(closes), htf = tape(closes))!!
        assertEquals(TrendTag.UP, state.trend)
        assertEquals(BiasTag.UP, state.htf)
        assertTrue("trending_up" in state.tags && "htf_up" in state.tags)
    }

    @Test
    fun fvgRetrace_findsTheDipIntoAnUnfilledGap() {
        val bars = ArrayList<Candle>()
        repeat(30) { bars += Candle(t0 + it * 300L, 100.0, 100.5, 99.5, 100.0) }      // flat → ATR ≈ 1
        fun add(o: Double, h: Double, l: Double, c: Double) { bars += Candle(t0 + bars.size * 300L, o, h, l, c) }
        add(100.5, 103.2, 100.4, 103.0)   // impulse
        add(103.0, 103.5, 102.0, 103.2)   // gap: 100.5 (high two bars back) < 102.0
        add(103.2, 103.6, 102.5, 103.3)   // holds above the gap
        add(103.3, 103.4, 101.5, 102.3)   // dips into the gap, closes above its bottom → signal
        val s = CandleSeries("FVG", 5, bars)
        val sig = Condition.FvgRetrace(Side.BULLISH).signal(s)
        assertFalse(sig[bars.size - 2])
        assertTrue(sig[bars.size - 1])
    }

    @Test
    fun macdHistogramCross_matchesTheSignOfTheHistogram() {
        val closes = (0 until 80).map { 100.0 + 5 * kotlin.math.sin(it / 6.0) }
        val s = tape(closes)
        val h = Macd.compute(s.closes).hist
        val sig = Condition.MacdHistCross(Cross.ABOVE).signal(s)
        var crosses = 0
        for (i in 1 until closes.size) {
            val expected = !h[i - 1].isNaN() && !h[i].isNaN() && h[i - 1] <= 0 && h[i] > 0
            assertEquals("bar $i", expected, sig[i])
            if (expected) crosses++
        }
        assertTrue("the sine wave must produce at least one bullish flip", crosses >= 1)
    }

    @Test
    fun stochZoneStrategyUsesTheTradersEightThreeThree() {
        val st = Strategies.byId("htf-stoch-zone")!!
        for (c in st.long + st.short) {
            if (c is com.kashmoni.radar.core.alert.Condition.StochZoneTrade) {
                assertEquals(8, c.k)
                assertEquals(3, c.d)
                assertEquals(3, c.slowing)
                // the take-profit reads the same stochastic
                val exit = c.exitWhen() as com.kashmoni.radar.core.alert.Condition.StochCompare
                assertEquals(8, exit.k)
            }
        }
    }
}
