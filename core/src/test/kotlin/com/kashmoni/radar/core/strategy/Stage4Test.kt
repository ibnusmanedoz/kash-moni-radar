package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.7.0 "honesty pass": daylight-saving sessions, a real UNKNOWN trend, trend strength/maturity,
 * the compression tag, the trend-shift signal and the evidence gate in the ranker.
 */
class Stage4Test {

    private fun series(closes: List<Double>, tfMin: Int = 15, t0: Long = 1_767_000_000L, wick: Double = 0.2): CandleSeries =
        CandleSeries(
            "TEST",
            tfMin,
            closes.mapIndexed { i, c ->
                val o = if (i == 0) c else closes[i - 1]
                Candle(
                    timeSec = t0 + i * tfMin * 60L,
                    open = o,
                    high = maxOf(o, c) + wick,
                    low = minOf(o, c) - wick,
                    close = c,
                    volume = 100.0,
                )
            },
        )

    /** Bars built from explicit high/low/close triples — needed for ranges and squeezes. */
    private fun bars(triples: List<Triple<Double, Double, Double>>, tfMin: Int = 15): CandleSeries =
        CandleSeries(
            "TEST",
            tfMin,
            triples.mapIndexed { i, t ->
                Candle(1_767_000_000L + i * tfMin * 60L, open = t.third, high = t.first, low = t.second, close = t.third, volume = 100.0)
            },
        )

    private fun ramp(n: Int, start: Double, step: Double) = (0 until n).map { start + it * step }

    private fun zigzag(reps: Int) =
        (0 until reps).flatMap { listOf(100.0, 100.3, 99.9, 100.2, 99.8, 100.1) }

    // ------------------------------------------------------------------ sessions (DST)

    @Test
    fun `sessions follow the exchange clocks through the year`() {
        fun utc(iso: String) = java.time.Instant.parse(iso).epochSecond

        // Winter: London opens 08:00 UTC, New York 13:00–22:00 UTC.
        assertEquals(Session.ASIAN, Session.at(utc("2026-01-15T07:30:00Z")))
        assertEquals(Session.LONDON, Session.at(utc("2026-01-15T08:30:00Z")))
        assertEquals(Session.LONDON, Session.at(utc("2026-01-15T12:30:00Z")))
        assertEquals(Session.NY, Session.at(utc("2026-01-15T13:30:00Z")))
        assertEquals(Session.NY, Session.at(utc("2026-01-15T21:30:00Z")))
        assertEquals(Session.LATE, Session.at(utc("2026-01-15T22:30:00Z")))

        // Summer: London 07:00 UTC, New York 12:00–21:00 UTC — the hour the old fixed UTC bands got wrong.
        assertEquals(Session.ASIAN, Session.at(utc("2026-07-15T06:30:00Z")))
        assertEquals(Session.LONDON, Session.at(utc("2026-07-15T07:30:00Z")))
        assertEquals(Session.LONDON, Session.at(utc("2026-07-15T11:30:00Z")))
        assertEquals(Session.NY, Session.at(utc("2026-07-15T12:30:00Z")))
        assertEquals(Session.NY, Session.at(utc("2026-07-15T20:30:00Z")))
        assertEquals(Session.LATE, Session.at(utc("2026-07-15T21:30:00Z")))

        // Tokyo has no daylight saving, so the Asian window never moves.
        assertEquals(Session.ASIAN, Session.at(utc("2026-01-15T00:30:00Z")))
        assertEquals(Session.ASIAN, Session.at(utc("2026-07-15T00:30:00Z")))
    }

    // ------------------------------------------------------------------ trend read

    @Test
    fun `trend read is honest about missing data and reports strength and age`() {
        // Too few bars: the app says "I can't read this" by returning nothing at all.
        assertNull(MarketReader.read(series(ramp(50, 100.0, 0.5))))

        val up = MarketReader.read(series(ramp(200, 100.0, 0.5)))
        assertNotNull(up)
        up!!
        assertEquals(TrendTag.UP, up.trend)
        assertEquals(TrendStrength.STRONG, up.strength)
        assertEquals(TrendAge.EARLY, up.age)
        assertTrue(up.ageBars >= 100)
        assertTrue(up.reliable)
        assertTrue("up trend must not be tagged ranging", "ranging" !in up.tags)
        assertTrue("strong_trend" in up.tags)

        val down = MarketReader.read(series(ramp(200, 200.0, -0.5)))
        assertEquals(TrendTag.DOWN, down!!.trend)

        val flat = MarketReader.read(series(zigzag(40)))
        assertEquals(TrendTag.RANGE, flat!!.trend)
        assertEquals(TrendStrength.NONE, flat.strength)
        assertEquals(TrendAge.NONE, flat.age)
        assertEquals(0, flat.ageBars)
        assertTrue(flat.reliable)
    }

    @Test
    fun `trend conditions match the trend read`() {
        val up = series(ramp(200, 100.0, 0.5))
        val i = up.size - 1
        assertTrue(Condition.TrendIs(TrendTag.UP).signal(up)[i])
        assertFalse(Condition.TrendIs(TrendTag.DOWN).signal(up)[i])
        assertFalse(Condition.TrendIs(TrendTag.RANGE).signal(up)[i])
        assertFalse("UNKNOWN must never behave like a reading", Condition.TrendIs(TrendTag.UNKNOWN).signal(up)[i])
        // A trend can't be "up" while ADX is below the bar.
        assertFalse(Condition.TrendIs(TrendTag.UP, minAdx = 500.0).signal(up)[i])

        val flat = series(zigzag(40))
        assertTrue(Condition.TrendIs(TrendTag.RANGE).signal(flat)[flat.size - 1])

        val wild = Condition.VolatilityIs(com.kashmoni.radar.core.strategy.VolTag.WILD)
        assertFalse(wild.signal(up).any { it })
    }

    // ------------------------------------------------------------------ trend shift

    @Test
    fun `trend shift fires on a reversal, not on trend continuation`() {
        val shift = Condition.TrendShift(Side.BULLISH, lookback = 20, flipWithin = 8, minAdx = 0.0)
        val reversal = series(ramp(80, 120.0, -0.5) + ramp(20, 82.0, 1.2))
        val fired = shift.signal(reversal)
        assertTrue("a sharp reversal must produce a shift signal", fired.any { it })

        // A steady climb with no flip is continuation, not a shift.
        val continuation = series(ramp(150, 100.0, 0.5))
        assertFalse("continuation is not a shift", shift.signal(continuation).any { it })

        // The ADX gate is real: an impossible ADX threshold kills the signal.
        assertFalse(Condition.TrendShift(Side.BULLISH, 20, 8, minAdx = 500.0).signal(reversal).any { it })

        // Mirror image for a down shift.
        val downShift = Condition.TrendShift(Side.BEARISH, 20, 8, minAdx = 0.0)
        val downReversal = series(ramp(80, 100.0, 0.5) + ramp(20, 138.0, -1.2))
        assertTrue(downShift.signal(downReversal).any { it })
    }

    // ------------------------------------------------------------------ compression

    @Test
    fun `compression tags a squeeze but not normal or wide markets`() {
        val wide = List(60) { Triple(100.6, 99.4, 100.0) }                                     // range 1.2
        val tight = List(30) { Triple(100.05, 99.95, 100.0) }                                  // flat and quiet
        val squeeze = bars(wide + tight)
        val c = Condition.CompressionIs()
        assertTrue("the squeeze bar must fire", c.signal(squeeze)[squeeze.size - 1])
        assertFalse("the wide part is not a squeeze", c.signal(squeeze)[30])

        val state = MarketReader.read(squeeze)
        assertEquals(VolTag.QUIET, state!!.volatility)
        assertTrue("compression must be tagged", state.compression)
        assertTrue("compression" in state.tags)

        val busy = MarketReader.read(bars(List(90) { Triple(100.6, 99.4, 100.0) }))
        assertFalse(busy!!.compression)
    }

    // ------------------------------------------------------------------ evidence gate

    private fun result(trades: Int, expectancy: Double) = Backtester.Result(
        trades = trades,
        wins = trades / 2,
        winRate = 50.0,
        profitFactor = 1.2,
        expectancyR = expectancy,
        totalR = expectancy * trades,
        maxDrawdownR = 3.0,
        bars = 1000,
        signalNow = true,
    )

    private fun candidate(trades: Int, expectancy: Double): Candidate? {
        val state = MarketReader.read(series(ramp(200, 100.0, 0.5)))!!
        for (s in Strategies.all.filter { it.available && it.entryTf.isNotEmpty() }) {
            val insts = Instruments.all.filter { it.market in s.markets && (s.symbols == null || it.symbol in s.symbols) }
            for (inst in insts) {
                for (dir in Direction.entries) {
                    Ranker.score(s, inst, dir, state, result(trades, expectancy))?.let { return it }
                }
            }
        }
        return null
    }

    @Test
    fun `thin or losing samples are never recommended`() {
        val thin = candidate(8, 0.5)
        assertNotNull(thin)
        assertEquals(Evidence.THIN, thin!!.evidence)
        assertFalse(thin.recommended)
        assertTrue(thin.whyNot.any { it.contains("needs ${Ranker.MIN_TRADES}+") })

        val losing = candidate(120, -0.05)
        assertEquals(Evidence.NEGATIVE, losing!!.evidence)
        assertFalse(losing.recommended)
        assertTrue(losing.whyNot.any { it.contains("not positive after costs") })

        val good = candidate(80, 0.35)
        assertEquals(Evidence.VALIDATED, good!!.evidence)
        assertTrue(good.recommended)

        // No backtest at all = no evidence, not a hidden win.
        val s = Strategies.all.first { it.available && it.entryTf.isNotEmpty() }
        val inst = Instruments.all.first()
        val none = Ranker.score(s, inst, Direction.entries.first(), MarketReader.read(series(ramp(200, 100.0, 0.5)))!!, null)
        assertEquals(Evidence.UNKNOWN, none!!.evidence)
        assertFalse(none.recommended)
    }

    @Test
    fun `unreadable trend is reported instead of hidden`() {
        val s = Strategies.all.first { it.available && it.entryTf.isNotEmpty() }
        val inst = Instruments.all.first()
        val state = MarketReader.read(series(ramp(200, 100.0, 0.5)))!!.copy(
            trend = TrendTag.UNKNOWN,
            missing = listOf("ADX"),
        )
        val c = Ranker.score(s, inst, Direction.entries.first(), state, result(80, 0.35))!!
        assertTrue(c.whyNot.any { it.contains("trend can't be read") })
        assertTrue(c.whyNot.any { it.contains("incomplete data") })
        assertFalse(c.state.reliable)

        // A hidden range read used to earn points from range-loving strategies; UNKNOWN must not.
        assertTrue("trend_unknown" in state.tags)
        assertTrue(Ranker.pretty("trend_unknown").isNotBlank())
    }

    @Test
    fun `cross conditions still work`() {
        // Cheap guard against breaking the existing condition surface while adding new ones.
        val s = series(ramp(60, 100.0, 1.0))
        assertTrue(Condition.PriceCross(130.0, Cross.ABOVE).signal(s).any { it })
    }
}
