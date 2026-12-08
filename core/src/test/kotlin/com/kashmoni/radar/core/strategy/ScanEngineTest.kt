package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.StrategyWatch
import com.kashmoni.radar.core.alert.WatchLevel
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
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
 * Stage 5 — SPEC §17: the markets scanner (§17.1) and the strategy watch (§17.2).
 *
 * The point of these tests is honesty, not cleverness: a sweep of many markets always produces a
 * flattering winner, so the ordering must never float a thin sample to the top, the verdict must
 * count the markets tested, and "a set-up is available here" must mean the same thing it means on
 * the Decide screen.
 */
class ScanEngineTest {

    private val xau get() = Instruments.resolve("XAUUSD")!!
    private val eur get() = Instruments.resolve("EURUSD")!!

    // ---------------------------------------------------------------- fixtures

    /** A smooth wave — enough turns to trigger crosses, with a fillable ATR. */
    private fun wave(n: Int, tfMin: Int = 15, t0: Long = 1_767_000_000L, amp: Double = 8.0, period: Double = 24.0): CandleSeries =
        CandleSeries(
            "TEST",
            tfMin,
            (0 until n).map { i ->
                val c = 2000.0 + amp * kotlin.math.sin(i * 2 * Math.PI / period)
                val o = 2000.0 + amp * kotlin.math.sin((i - 1).coerceAtLeast(0) * 2 * Math.PI / period)
                Candle(
                    timeSec = t0 + i * tfMin * 60L,
                    open = o,
                    high = maxOf(o, c) + 0.6,
                    low = minOf(o, c) - 0.6,
                    close = c,
                    volume = 100.0,
                )
            },
        )

    private fun row(
        symbol: String,
        trades: Int,
        expectancyR: Double,
        score: Int,
        evidence: Evidence,
        fitsNow: Boolean = false,
    ) = ScanRow(
        symbol = symbol,
        label = symbol,
        market = MarketClass.METALS,
        direction = Direction.LONG,
        bars = 1000,
        trades = trades,
        wins = (trades / 2),
        winRate = if (trades == 0) 0.0 else 0.5,
        expectancyR = expectancyR,
        totalR = expectancyR * trades,
        profitFactor = if (trades == 0) null else 1.4,
        maxDrawdownR = 3.0,
        evidence = evidence,
        score = score,
        signalOnLastBar = false,
        fitsNow = fitsNow,
    )

    private fun candidate(
        id: String,
        score: Int,
        evidence: Evidence,
        trades: Int,
        expectancyR: Double,
    ): Candidate {
        val s = Strategies.byId(id)!!
        val state = MarketState(TrendTag.UP, VolTag.NORMAL, Session.LONDON, BiasTag.UP, null, 28.0, 1.0)
        val bt = Backtester.Result(
            trades = trades,
            wins = trades / 2,
            winRate = if (trades == 0) 0.0 else 0.5,
            profitFactor = 1.4,
            expectancyR = expectancyR,
            totalR = expectancyR * trades,
            maxDrawdownR = 3.0,
            bars = 1000,
            signalNow = false,
            costPct = 0.2,
        )
        return Candidate(s, Direction.LONG, score, emptyList(), emptyList(), bt, state, evidence)
    }

    // ---------------------------------------------------------------- scope (§17.1)

    @Test fun `scope filters by market class, drops duplicates and respects the cap`() {
        val all = ScanEngine.scope(Instruments.all)
        assertTrue("catalog should cover several markets", all.size > 5)
        assertTrue("cap must hold", all.size <= ScanEngine.MARKET_CAP)
        assertEquals(all.size, all.distinctBy { it.symbol }.size)

        val fx = ScanEngine.scope(Instruments.all, MarketClass.FOREX)
        assertTrue(fx.isNotEmpty())
        assertTrue(fx.all { it.market == MarketClass.FOREX })

        val syn = ScanEngine.scope(Instruments.all, MarketClass.SYNTHETICS)
        assertTrue(syn.all { it.market == MarketClass.SYNTHETICS })
        assertTrue("a class filter and no filter must not disagree", fx.size < all.size)
    }

    @Test fun `scan needs only the strategy's own timeframes`() {
        val s = Strategies.byId("breakout-adx")!!
        assertEquals(setOf(15), ScanEngine.entryTimeframes(listOf(s)))
        assertEquals(setOf(60), ScanEngine.trendTimeframes(listOf(s)))
    }

    // ---------------------------------------------------------------- one market (§17.1)

    @Test fun `a market without the entry timeframe is reported, not guessed`() {
        val s = Strategies.byId("breakout-adx")!!           // M15 entries
        assertNull("no M15 candles → no row", ScanEngine.row(s, xau, SeriesBag(mapOf(5 to wave(300, 5))), 300))

        val short = ScanEngine.row(s, xau, SeriesBag(mapOf(15 to wave(50))), 50)
        assertNull("50 bars is not a sample", short)

        assertNotNull(ScanEngine.row(s, xau, SeriesBag(mapOf(15 to wave(1000))), 1000))
    }

    @Test fun `a row never claims evidence its sample does not support`() {
        for (strategies in listOf(Strategies.all, listOf(Strategies.byId("breakout-adx")!!, Strategies.byId("pullback-ema")!!))) {
            for (s in strategies) {
                val bag = SeriesBag(mapOf(s.entryTf.first().minutes to wave(1000, s.entryTf.first().minutes)))
                val r = ScanEngine.row(s, xau, bag, 1000) ?: continue
                assertTrue("trades >= 0", r.trades >= 0)
                assertTrue("win rate in range", r.winRate in 0.0..1.0)
                assertTrue("wins <= trades", r.wins <= r.trades)
                when (r.evidence) {
                    Evidence.VALIDATED -> {
                        assertTrue("validated needs ${Ranker.MIN_TRADES} trades", r.trades >= Ranker.MIN_TRADES)
                        assertTrue("validated needs positive expectancy", r.expectancyR > 0)
                    }
                    Evidence.NEGATIVE -> {
                        assertTrue(r.trades >= Ranker.MIN_TRADES)
                        assertTrue("negative means not positive", r.expectancyR <= 0)
                    }
                    Evidence.THIN -> assertTrue("thin means a small sample", r.trades < Ranker.MIN_TRADES)
                    Evidence.UNKNOWN -> {}
                }
                if (r.fitsNow) {
                    assertEquals("fits-now must be validated", Evidence.VALIDATED, r.evidence)
                    assertTrue("fits-now must clear the ranker's edge bar", r.score >= Ranker.NO_EDGE_BELOW)
                }
            }
        }
    }

    // ---------------------------------------------------------------- ordering (anti-hype)

    @Test fun `ranking puts a fits-now market first and thin samples last`() {
        val res = ScanResult(
            strategy = Strategies.byId("breakout-adx")!!,
            bars = 1000,
            rows = listOf(
                row("BTCUSDT", trades = 4, expectancyR = 1.80, score = 80, evidence = Evidence.THIN),
                row("EURUSD", trades = 60, expectancyR = 0.22, score = 62, evidence = Evidence.VALIDATED),
                row("XAUUSD", trades = 40, expectancyR = 0.10, score = 70, evidence = Evidence.VALIDATED, fitsNow = true),
                row("USDJPY", trades = 50, expectancyR = -0.10, score = 30, evidence = Evidence.NEGATIVE),
                row("XAGUSD", trades = 25, expectancyR = 0.05, score = 52, evidence = Evidence.VALIDATED),
            ),
            skipped = emptyList(),
        )
        assertEquals(
            "fits-now first, then proven samples by expectancy, then unproven ones by sample size",
            listOf("XAUUSD", "EURUSD", "XAGUSD", "USDJPY", "BTCUSDT"),
            res.ranked.map { it.symbol },
        )
        assertEquals(1, res.fitNow)
        assertEquals(3, res.validated)
        // Counts every row that *looks* profitable, thin samples included — that is the number the
        // verdict compares against chance, so it must not be quietly filtered down.
        assertEquals(4, res.profitable)
    }

    @Test fun `verdict names the sample size and what luck alone would give`() {
        val s = Strategies.byId("breakout-adx")!!
        val strong = ScanResult(
            s, 1000,
            (1..10).map { row("M$it", trades = 40, expectancyR = if (it <= 8) 0.2 else -0.1, score = 60, evidence = if (it <= 8) Evidence.VALIDATED else Evidence.NEGATIVE) },
            emptyList(),
        )
        val v = strong.verdict()
        assertTrue(v, v.contains("Tested 10 markets"))
        assertTrue(v, v.contains("8 show a positive expectancy"))
        assertTrue("must name the coin-flip count", v.contains("about 5 of 10"))
        assertTrue("must not over-claim", v.contains("candidate, not a conclusion"))

        val coinFlip = ScanResult(
            s, 1000,
            (1..10).map { row("M$it", trades = 40, expectancyR = if (it <= 5) 0.2 else -0.1, score = 60, evidence = if (it <= 5) Evidence.VALIDATED else Evidence.NEGATIVE) },
            emptyList(),
        )
        assertTrue(coinFlip.verdict(), coinFlip.verdict().contains("no evidence of a real edge"))

        val nothing = ScanResult(s, 1000, emptyList(), listOf("XAUUSD: no candles"))
        assertTrue(nothing.verdict(), nothing.verdict().contains("nothing to compare"))
        assertEquals(0.0, nothing.luckExpected, 0.0)
    }

    @Test fun `a profit factor with no losing trades is not shown as a number`() {
        val noLoss = row("XAUUSD", trades = 5, expectancyR = 2.0, score = 60, evidence = Evidence.THIN)
        assertEquals("—*", noLoss.copy(profitFactor = null).profitFactorText())
        assertEquals("1.40", noLoss.profitFactorText())
    }

    @Test fun `an undefined profit factor from a real run is blanked out`() {
        // A straight line up: every trade wins, so grossLoss == 0 and the backtester returns 99.0.
        val up = CandleSeries(
            "TEST", 15,
            (0 until 300).map { i ->
                val c = 2000.0 + i * 2.0
                Candle(1_767_000_000L + i * 900L, c - 2.0, c + 0.5, c - 2.5, c, 100.0)
            },
        )
        val s = Strategies.byId("breakout-adx")!!
        val bag = SeriesBag(mapOf(15 to up))
        val r = ScanEngine.row(s, xau, bag, 300)
        if (r != null && r.trades > 0) {
            assertNull("99.0 is the backtester's 'no losses' placeholder", r.profitFactor)
            assertEquals("—*", r.profitFactorText())
        }
    }

    // ---------------------------------------------------------------- availability (§17.2)

    @Test fun `evidence and timing are different questions`() {
        val strong = candidate("breakout-adx", score = 70, evidence = Evidence.VALIDATED, trades = 40, expectancyR = 0.2)
        val weak = candidate("pullback-ema", score = 40, evidence = Evidence.VALIDATED, trades = 30, expectancyR = 0.05)
        val av = Availability(
            symbol = "XAUUSD",
            tested = 20,
            validated = listOf(strong, weak),
            fitNow = listOf(strong),
            best = strong,
            price = 2000.0,
        )

        assertTrue(av.anything)
        assertEquals(strong, av.qualifies(StrategyWatch(null, WatchLevel.FIT_NOW)))
        assertEquals(strong, av.qualifies(StrategyWatch("breakout-adx", WatchLevel.FIT_NOW)))

        // Enough evidence, but this is not the moment → the strict watch stays quiet...
        assertNull(av.qualifies(StrategyWatch("pullback-ema", WatchLevel.FIT_NOW)))
        // ...while the looser one does not.
        assertEquals(weak, av.qualifies(StrategyWatch("pullback-ema", WatchLevel.VALIDATED)))

        // A strategy that isn't in the pool at all never fires, whichever level is asked for.
        assertNull(av.qualifies(StrategyWatch("news-straddle", WatchLevel.VALIDATED)))
        assertNull(av.qualifies(StrategyWatch("news-straddle", WatchLevel.FIT_NOW)))
    }

    @Test fun `an empty market says why it is empty`() {
        val av = Availability(
            symbol = "XAUUSD",
            tested = 18,
            validated = emptyList(),
            fitNow = emptyList(),
            best = candidate("breakout-adx", score = 50, evidence = Evidence.THIN, trades = 9, expectancyR = 0.4),
            price = 2000.0,
        )
        assertFalse(av.anything)
        assertNull(av.qualifies(StrategyWatch(null, WatchLevel.FIT_NOW)))
        assertNull(av.qualifies(StrategyWatch(null, WatchLevel.VALIDATED)))
        val why = av.whyNothing()
        assertTrue(why.isNotEmpty())
        assertTrue("must name the sample size", why.any { it.contains("9 trades") })

        val offline = Availability("XAUUSD", 0, emptyList(), emptyList(), null, null)
        assertNull(offline.qualifies(StrategyWatch("breakout-adx", WatchLevel.FIT_NOW)))
        assertNull(offline.best)
        assertTrue(offline.whyNothing().isNotEmpty())
    }

    @Test fun `evaluate only reads strategies whose own candles are present`() {
        val bag = SeriesBag(mapOf(15 to wave(1000, 15)))
        val cands = ScanEngine.evaluate(xau, bag, Strategies.all, 1000)
        assertTrue("an M15 tape should produce readings", cands.isNotEmpty())
        assertTrue(
            "no reading may come from a timeframe we never loaded",
            cands.all { it.strategy.entryTf.first().minutes == 15 },
        )
        assertTrue("reads must be legal for the market", cands.all { it.strategy.markets.contains(xau.market) })
    }

    @Test fun `a scan is net of trading costs`() {
        val tape = wave(1000, 15)
        val s = Strategies.byId("breakout-adx")!!
        val gross = Backtester.run(tape, s.conditions(Direction.LONG), Direction.LONG, s.stopAtr, s.targetR, s.maxBars)
        val net = ScanEngine.row(s, xau, SeriesBag(mapOf(15 to tape)), 1000) ?: return
        if (gross.trades > 0) {
            assertEquals("costs must not change which trades happened", gross.trades, net.trades)
            assertTrue(
                "the row must pay the market's spread/fees: gross %.3fR vs net %.3fR".format(gross.expectancyR, net.expectancyR),
                net.expectancyR < gross.expectancyR,
            )
        }
    }

    @Test fun `strategy-specific markets are respected`() {
        val bag = SeriesBag(mapOf(15 to wave(1000, 15), 5 to wave(1000, 5)))
        val onGold = ScanEngine.evaluate(xau, bag, Strategies.all, 1000)
        assertTrue(onGold.isNotEmpty())
        assertTrue(onGold.all { it.strategy.markets.contains(xau.market) })
        assertTrue("R-Range Scalp is synthetics only", onGold.none { it.strategy.id == "r-range-scalp" })
        assertTrue("Gold/Silver Trend is metals only", onGold.any { it.strategy.id == "metals-trend" })
    }
}
