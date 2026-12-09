package com.kashmoni.radar.core.plan

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Points
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Backtester
import com.kashmoni.radar.core.strategy.Direction
import com.kashmoni.radar.core.strategy.Strategies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M7 — the levels an alert carries must be the levels the backtest used. If those two ever drift
 * apart the app is quoting a plan it never tested, which is the one thing this project must not do.
 */
class LevelsTest {

    private val t0 = 1_760_000_000L

    /** open = previous close, 0.2 beyond the body — same tape the strategy tests use. */
    private fun tape(closes: List<Double>, tfMin: Int = 5): CandleSeries {
        val bars = closes.mapIndexed { i, c ->
            val o = if (i == 0) c else closes[i - 1]
            Candle(t0 + i * tfMin * 60L, o, maxOf(o, c) + 0.2, minOf(o, c) - 0.2, c)
        }
        return CandleSeries("TEST", tfMin, bars)
    }

    private val eurusd = Instruments.resolve("EURUSD")!!
    private val xauusd = Instruments.resolve("XAUUSD")!!

    @Test
    fun levels_matchTheBacktestBarForBar() {
        // Rising tape; the entry condition is true from bar 21 on, exactly like StrategyTest.
        val s = tape((0..29).map { 100.0 + it })
        val conditions = listOf(Condition.PriceCross(120.5, Cross.ABOVE))
        val strategy = Strategies.all.first().copy(
            id = "probe",
            long = conditions,
            stopAtr = 1.5,
            targetR = 1.9,
            maxBars = 48,
        )
        val cost = Backtester.costPct(MarketClass.CRYPTO_SPOT)
        val bt = Backtester.run(s, conditions, Direction.LONG, 1.5, 1.9, 48, cost)
        assertEquals(1, bt.trades)

        // The trade's entry bar is the first bar the backtest could have entered on.
        val trade = Backtester.trades(s, conditions, Direction.LONG, 1.5, 1.9, 48, cost).single()
        val levels = Levels.fromStrategy(strategy, buy = true, series = s, market = MarketClass.CRYPTO_SPOT, index = trade.entryBar)
        assertNotNull(levels)

        // Entry, stop and target are the strategy's rules: close, ∓1.5×ATR, ±1.9R.
        val l = levels!!
        val atr = Levels.atrAt(s, trade.entryBar)!!
        assertEquals(1.4, atr, 1e-9)
        assertEquals(s.closes[trade.entryBar], l.entry, 1e-9)
        assertEquals(l.entry - 1.5 * atr, l.stop, 1e-9)
        assertEquals(l.entry + 1.9 * 1.5 * atr, l.target, 1e-9)
        assertEquals(1.9, l.rr, 1e-9)
        assertEquals(1.5 * atr, l.risk, 1e-9)

        // And settling from the chart lands on the very same bar and R as the backtest did.
        val settled = Levels.settle(l, s, trade.entryBar)
        assertEquals(trade.exitBar, trade.entryBar + settled.bars)
        assertEquals(trade.r, settled.r, 1e-9)
        assertEquals(SettleReason.TARGET, settled.reason)
    }

    @Test
    fun aStopIsSettledAtMinusOneRBeforeTheTargetIsConsidered() {
        // A bar that touches both: the conservative reading says the stop went first.
        val bars = listOf(
            Candle(t0, 100.0, 100.2, 99.8, 100.0),
            Candle(t0 + 300, 100.0, 100.2, 99.8, 100.0),
            Candle(t0 + 600, 100.0, 100.2, 99.8, 100.0),
        )
        val s = CandleSeries("TEST", 5, bars)
        val levels = LevelSet(
            buy = true, signalEntry = 100.0, entry = 100.0, stop = 99.0, target = 102.0,
            atr = 0.67, stopAtr = 1.5, targetR = 2.0, costPct = 0.0, maxBars = 48,
        )
        val awful = CandleSeries("TEST", 5, bars + Candle(t0 + 900, 100.0, 103.0, 98.0, 100.0))
        val res = Levels.settle(levels, awful, 2)
        assertEquals(SettleReason.STOP, res.reason)
        assertEquals(-1.0, res.r, 1e-9)
        assertEquals(99.0, res.exitPrice, 1e-9)
    }

    @Test
    fun anUnfinishedTradeStaysOpenAndShowsWhereItIs() {
        val s = tape(listOf(100.0, 101.0, 102.0, 103.0))
        val levels = LevelSet(
            buy = true, signalEntry = 101.0, entry = 101.0, stop = 99.0, target = 107.0,
            atr = 1.33, stopAtr = 1.5, targetR = 3.0, costPct = 0.0, maxBars = 48,
        )
        val res = Levels.settle(levels, s, 1)
        assertEquals(SettleReason.OPEN, res.reason)
        assertEquals(2, res.bars)
        assertEquals((103.0 - 101.0) / 2.0, res.r, 1e-9)
    }

    @Test
    fun theTimeOutClosesAtMarket() {
        val closes = (0..9).map { 100.0 + it * 0.1 }
        val s = tape(closes)
        val levels = LevelSet(
            buy = true, signalEntry = 100.0, entry = 100.0, stop = 90.0, target = 130.0,
            atr = 6.7, stopAtr = 1.5, targetR = 3.0, costPct = 0.0, maxBars = 4,
        )
        val res = Levels.settle(levels, s, 0)
        assertEquals(SettleReason.TIMEOUT, res.reason)
        assertEquals(4, res.bars)
    }

    @Test
    fun yourOwnFillIsMeasuredAgainstTheSignalBar() {
        val signal = LevelSet(
            buy = true, signalEntry = 100.0, entry = 100.0, stop = 98.0, target = 104.0,
            atr = 1.33, stopAtr = 1.5, targetR = 2.0, costPct = 0.0, maxBars = 48,
        )
        // Filled 1.0 above the signal: risk is now 3.0 wide, and the fill is 0.333R worse.
        val mine = Levels.atYourFill(signal, 101.0)
        assertEquals(101.0, mine.entry, 1e-9)
        assertEquals(3.0, mine.risk, 1e-9)
        assertEquals(1.0 / 3.0, mine.slippageR, 1e-9)
        assertEquals(LevelSource.YOURS, mine.source)
        // Structural: the stop and target never move, so R:R shrinks — that is the cost of being late.
        assertEquals(98.0, mine.stop, 1e-9)
        assertEquals(104.0, mine.target, 1e-9)
        assertEquals(1.0, mine.rr, 1e-9)
        assertTrue(Levels.slippageText(mine, eurusd)!!.contains("worse"))

        // Re-anchored: the same risk distance as the backtest assumed, stop 2.0 under the new fill.
        val re = Levels.atYourFill(signal, 101.0, atrAtFill = 1.0, reanchor = true)
        assertEquals(LevelSource.REANCHORED, re.source)
        assertEquals(1.5, re.risk, 1e-9)
        assertEquals(99.5, re.stop, 1e-9)
        assertEquals(104.0, re.target, 1e-9)
    }

    @Test
    fun aShortFillIsMeasuredTheRightWayRound() {
        val signal = LevelSet(
            buy = false, signalEntry = 100.0, entry = 100.0, stop = 102.0, target = 96.0,
            atr = 1.33, stopAtr = 1.5, targetR = 2.0, costPct = 0.0, maxBars = 48,
        )
        // Short filled lower: late and worse, and the stop sits above the fill.
        val mine = signal.atYourFill(99.0)
        assertEquals(1.0 / 3.0, mine.slippageR, 1e-9)
        assertEquals(3.0, mine.risk, 1e-9)
        assertEquals(-1.0, mine.rFor(102.0), 1e-9)
    }

    @Test
    fun costsComeOffEveryResult() {
        val levels = LevelSet(
            buy = true, signalEntry = 100.0, entry = 100.0, stop = 99.0, target = 102.0,
            atr = 0.67, stopAtr = 1.5, targetR = 2.0, costPct = 0.20, maxBars = 48,
        )
        // 0.20% of 100 = 0.20 price units = 0.20R on a 1.00 risk.
        assertEquals(0.2, levels.costR, 1e-9)
        assertEquals(-1.2, levels.rFor(99.0), 1e-9)
        assertEquals(1.8, levels.rFor(102.0), 1e-9)
        // Your own exit, typed in: R comes straight out of the prices you gave.
        assertEquals(0.6, levels.rFor(100.8), 1e-9)
    }

    @Test
    fun levelsAreNullWhenAtrIsNotDefinedYet() {
        val s = tape(listOf(100.0, 101.0))
        val strategy = Strategies.all.first()
        assertNull(Levels.fromStrategy(strategy, buy = true, series = s, market = MarketClass.FOREX))
    }

    @Test
    fun planWordsAreInTheMarketsOwnUnits() {
        val fx = LevelSet(
            buy = true, signalEntry = 1.08420, entry = 1.08420, stop = 1.08160, target = 1.08940,
            atr = 0.00173, stopAtr = 1.5, targetR = 2.0, costPct = 0.10, maxBars = 48,
        )
        assertEquals(26.0, Points.value(eurusd, fx.risk, fx.entry), 1e-9)
        assertEquals("26.0 pips", Points.distance(eurusd, fx.risk, fx.entry))
        val line = Levels.planLine(fx, eurusd)
        assertTrue(line, line.contains("SL 1.08160"))
        assertTrue(line, line.contains("TP 1.08940"))
        assertTrue(line, line.contains("26.0 pips"))
        assertTrue(line, line.contains("costs 0.10%"))

        val gold = LevelSet(
            buy = true, signalEntry = 2650.00, entry = 2650.00, stop = 2646.80, target = 2656.40,
            atr = 2.13, stopAtr = 1.5, targetR = 2.0, costPct = 0.05, maxBars = 48,
        )
        assertEquals("320 pts", Points.distance(xauusd, gold.risk, gold.entry))
        assertEquals("2650.00", Points.price(xauusd, gold.entry))
    }

    @Test
    fun aUserTypedBinancePairGetsItsSizeFromThePrice() {
        val doze = Instruments.resolve("XYZUSDT")!!
        assertEquals(0, doze.digits)
        assertEquals(2, Points.digits(doze, 68000.12))
        assertEquals(4, Points.digits(doze, 2.4183))
        assertEquals(5, Points.digits(doze, 0.18342))
        // The catalog's own symbols are quoted to what their exchange uses.
        assertEquals(2, Points.digits(Instruments.resolve("BTCUSDT"), 68000.0))
        assertEquals(4, Points.digits(Instruments.resolve("XRPUSDT"), 2.4))
        assertEquals(5, Points.digits(eurusd, 1.0842))
        assertEquals(3, Points.digits(Instruments.resolve("USDJPY"), 155.42))
    }

    @Test
    fun settleTextSaysWhatHappened() {
        val levels = LevelSet(
            buy = true, signalEntry = 100.0, entry = 100.0, stop = 99.0, target = 102.0,
            atr = 0.67, stopAtr = 1.5, targetR = 2.0, costPct = 0.0, maxBars = 48,
        )
        val res = SettleResult(SettleReason.STOP, 99.0, -1.0, 3, t0)
        assertTrue(Levels.settleText(res, levels, eurusd).startsWith("Stopped out at 99.00000"))
    }

    // ---------- fills that can't be right ----------

    private fun longSet() = LevelSet(
        buy = true, signalEntry = 2650.0, entry = 2650.0, stop = 2646.0, target = 2658.0,
        atr = 2.0, stopAtr = 2.0, targetR = 2.0,
    )

    private fun shortSet() = LevelSet(
        buy = false, signalEntry = 2650.0, entry = 2650.0, stop = 2654.0, target = 2642.0,
        atr = 2.0, stopAtr = 2.0, targetR = 2.0,
    )

    @Test
    fun fillProblem_acceptsANormalFill() {
        assertNull(Levels.fillProblem(longSet(), 2650.6))
        assertNull(Levels.fillProblem(shortSet(), 2649.4))
    }

    @Test
    fun fillProblem_refusesAFillPastTheStop() {
        assertNotNull(Levels.fillProblem(longSet(), 2645.0))   // long, below its stop
        assertNotNull(Levels.fillProblem(longSet(), 2646.0))   // exactly on it
        assertNotNull(Levels.fillProblem(shortSet(), 2655.0))  // short, above its stop
    }

    @Test
    fun fillProblem_refusesAFillPastTheTarget() {
        assertNotNull(Levels.fillProblem(longSet(), 2659.0))
        assertNotNull(Levels.fillProblem(shortSet(), 2641.0))
    }

    @Test
    fun fillProblem_catchesADecimalPointTypo() {
        assertNotNull(Levels.fillProblem(longSet(), 26500.0))
        assertNotNull(Levels.fillProblem(longSet(), 265.0))
        assertNotNull(Levels.fillProblem(longSet(), 0.0))
    }

    @Test
    fun fillProblem_reanchoredOnlyChecksForTypos() {
        assertNull(Levels.fillProblem(longSet(), 2645.0, reanchor = true))
        assertNotNull(Levels.fillProblem(longSet(), 26450.0, reanchor = true))
    }

    @Test
    fun settle_neverScoresAnEntryPastItsStopAsAWin() {
        val bad = longSet().atYourFill(2645.0)                 // fill below the long's stop
        val series = tape(listOf(2645.0, 2644.0, 2643.0, 2650.0, 2660.0))
        val res = Levels.settle(bad, series, 0)
        assertEquals(SettleReason.OPEN, res.reason)
        assertEquals(0.0, res.r, 1e-9)
    }
}
