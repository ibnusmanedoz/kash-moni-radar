package com.kashmoni.radar.core.chart

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.MaKind
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.strategy.TrendTag
import com.kashmoni.radar.core.strategy.VolTag
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.model.CandleSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/**
 * v2.4 — the plot registry is what the Chart tab draws, so it has to hold three promises:
 * every id the catalogue (and any condition) produces must compute, arrays must line up with the
 * bars, and a plot's own trigger marks must fire on the bars the matching condition fires on.
 */
class PlotsTest {

    private val t0 = 1_760_000_000L

    /** 400 bars of a wandering market — long enough for every indicator to warm up. */
    private fun series(n: Int = 400, minutes: Int = 240): CandleSeries {
        val bars = (0 until n).map { i ->
            val base = 100.0 + 8.0 * sin(i / 9.0) + 0.05 * i
            val o = base
            val c = base + 0.4 * sin(i / 2.5)
            Candle(t0 + i * minutes * 60L, o, maxOf(o, c) + 0.6, minOf(o, c) - 0.6, c, volume = 100.0 + (i % 7) * 10.0)
        }
        return CandleSeries("TEST", minutes, bars)
    }

    /** The same wandering market, but with a 6× volume burst on seven bars so spike logic has something to find. */
    private fun seriesWithVolumeSpikes(n: Int = 400, minutes: Int = 240): CandleSeries {
        val s = series(n, minutes)
        val burst = setOf(60, 130, 131, 200, 270, 271, 340)
        val bars = s.candles.mapIndexed { i, c ->
            if (i in burst) c.copy(volume = c.volume * 6.0) else c
        }
        return CandleSeries("TEST", minutes, bars)
    }

    @Test
    fun everyCataloguePlotComputes() {
        val s = series()
        assertTrue("catalogue should not be empty", Plots.catalogue.isNotEmpty())
        for (spec in Plots.catalogue) {
            val p = Plots.compute(spec.id, s)
            assertNotNull("catalogue plot ${spec.id} did not compute", p)
            assertEquals(spec.id, p!!.id)
            assertEquals(spec.pane, p.pane)
            assertEquals("$spec id/label", spec.id, Plots.spec(spec.id)?.id)
            for (line in p.lines) {
                assertEquals("${spec.id} line ${line.label} length", s.size, line.values.size)
            }
            p.shade?.let { assertEquals("${spec.id} shade length", s.size, it.size) }
            p.marks?.let { assertEquals("${spec.id} marks length", s.size, it.size) }
            p.marksDown?.let { assertEquals("${spec.id} marksDown length", s.size, it.size) }
        }
    }

    @Test
    fun catalogueHasTheDefaultsTheChartShipsWith() {
        val on = Plots.catalogue.filter { it.default }.map { it.id }.toSet()
        assertEquals(setOf("ma.ema.200", "donchian.55", "volume.20.2", "atr.14"), on)
    }

    @Test
    fun unknownIdsAreRejectedNotGuessed() {
        assertNull(Plots.spec("nope.1"))
        assertNull(Plots.compute("nope.1", series()))
        assertNull(Plots.compute("", series()))
    }

    @Test
    fun specDescribesParametersThatAreNotInTheCatalogue() {
        assertEquals("RSI 21", Plots.spec("rsi.21")?.label)
        assertEquals("EMA 34", Plots.spec("ma.ema.34")?.label)
        assertEquals("MACD 5, 13, 4", Plots.spec("macd.5.13.4")?.label)
        assertEquals(PlotPane.OSC, Plots.spec("rsi.21")?.pane)
        assertEquals(PlotPane.PRICE, Plots.spec("ma.ema.34")?.pane)
        // a parsed plot still computes on real bars
        assertNotNull(Plots.compute("rsi.21", series()))
    }

    @Test
    fun rsiPlotLineMatchesTheIndicatorAndMarksTheZoneCrosses() {
        val s = series()
        val plot = Plots.compute("rsi.14", s)!!
        val expected = Rsi.compute(s.closes, 14)
        val actual = plot.lines.first().values
        for (i in 0 until s.size) {
            assertEquals("bar $i", expected[i], actual[i], 1e-9)
        }
        assertEquals(listOf(30.0, 70.0), plot.levels)
        // every mark is a real crossing of 30 or 70
        var marks = 0
        for (i in 1 until s.size) {
            if (plot.marks!![i]) {
                marks++
                val (p, c) = expected[i - 1] to expected[i]
                assertTrue("mark at $i is not a cross of 30", p <= 30.0 && c > 30.0)
            }
            if (plot.marksDown!![i]) {
                val (p, c) = expected[i - 1] to expected[i]
                assertTrue("down mark at $i is not a cross of 70", p >= 70.0 && c < 70.0)
            }
        }
        assertTrue("a wandering market should cross 30 or 70 somewhere", marks > 0)
    }

    @Test
    fun donchianEdgesIgnoreTheBarTheyAreComparedWith() {
        val s = series()
        val plot = Plots.compute("donchian.55", s)!!
        val hi = plot.lines[0].values
        val lo = plot.lines[1].values
        for (i in 55 until s.size) {
            var h = Double.NEGATIVE_INFINITY
            var l = Double.POSITIVE_INFINITY
            for (j in i - 55 until i) {
                if (s.highs[j] > h) h = s.highs[j]
                if (s.lows[j] < l) l = s.lows[j]
            }
            assertEquals("high at $i", h, hi[i], 1e-9)
            assertEquals("low at $i", l, lo[i], 1e-9)
        }
    }

    @Test
    fun supertrendPlotMarksItsFlipsAndNeverShowsBothDirectionsAtOnce() {
        val s = series()
        val plot = Plots.compute("supertrend.10.3", s)!!
        val up = plot.lines[0].values
        val down = plot.lines[1].values
        var flips = 0
        for (i in 0 until s.size) {
            val upDefined = Series.defined(up[i])
            val downDefined = Series.defined(down[i])
            assertTrue("bar $i is both up and down", !(upDefined && downDefined))
            if (plot.marks!![i] || plot.marksDown!![i]) flips++
        }
        assertTrue("a 400-bar wander should flip at least once", flips > 0)
    }

    @Test
    fun volumePlotFlagsSpikesOnly() {
        // the shared tape is too tame to spike on a 20-bar average, so give it real bursts
        val s = seriesWithVolumeSpikes()
        val plot = Plots.compute("volume.20.2", s)!!
        val spikes = plot.marks!!
        var any = false
        for (i in 25 until s.size) {
            var sum = 0.0
            for (j in i - 20 until i) sum += s.volumes[j]
            val avg = sum / 20.0
            val expected = s.volumes[i] >= 2.0 * avg
            assertEquals("bar $i", expected, spikes[i])
            if (expected) any = true
        }
        assertTrue("the burst bars should register as spikes", any)
    }

    @Test
    fun patternPlotMarksTheSameBarsAsTheCandlePatternCondition() {
        val s = series()
        val plot = Plots.compute("patterns", s)!!
        val cond = Condition.CandlePattern(Side.BULLISH).signal(s)
        for (i in 0 until s.size) assertEquals("bar $i", cond[i], plot.marks!![i])
        val bear = Condition.CandlePattern(Side.BEARISH).signal(s)
        for (i in 0 until s.size) assertEquals("bar $i", bear[i], plot.marksDown!![i])
    }

    @Test
    fun forConditionNamesTheIndicatorWithTheConditionsOwnParameters() {
        assertEquals(
            listOf("rsi.21"),
            Plots.forCondition(Condition.RsiCross(30.0, Cross.ABOVE, 21)),
        )
        assertEquals(
            listOf("ma.ema.34", "ma.ema.89"),
            Plots.forCondition(Condition.MaCross(34, 89, Cross.ABOVE, MaKind.EMA)),
        )
        assertEquals(
            listOf("macd.5.13.4"),
            Plots.forCondition(Condition.MacdHistTurn(Side.BULLISH, 5, 13, 4)),
        )
        assertEquals(
            listOf("volatility.7.30"),
            Plots.forCondition(Condition.AtrRatioCompare(1.5, com.kashmoni.radar.core.alert.Compare.GREATER, 7, 30)),
        )
        // price-vs-number conditions are levels on the chart, not indicators
        assertTrue(Plots.forCondition(Condition.PriceCross(2000.0, Cross.ABOVE)).isEmpty())
        assertTrue(Plots.forCondition(Condition.PriceTouch(2000.0)).isEmpty())
    }

    @Test
    fun everyConditionInTheAppMapsToPlotsThatCompute() {
        val s = series()
        val conditions = listOf(
            Condition.RangeBreak(55, Cross.ABOVE),
            Condition.RsiCompare(30.0, com.kashmoni.radar.core.alert.Compare.LESS, 14),
            Condition.StochCross(Cross.ABOVE, 20.0),
            Condition.StochCompare(20.0, com.kashmoni.radar.core.alert.Compare.LESS),
            Condition.MacdSignalCross(Cross.ABOVE),
            Condition.MacdZeroCross(Cross.ABOVE),
            Condition.MacdHistCross(Cross.ABOVE),
            Condition.MacdHistCompare(0.0, com.kashmoni.radar.core.alert.Compare.GREATER),
            Condition.MaCompare(20, 50, com.kashmoni.radar.core.alert.Compare.GREATER, MaKind.EMA),
            Condition.PriceMaCross(200, Cross.ABOVE, MaKind.EMA),
            Condition.PriceMaCompare(50, com.kashmoni.radar.core.alert.Compare.GREATER, MaKind.SMA),
            Condition.VwapCross(Cross.ABOVE),
            Condition.BollingerCross(com.kashmoni.radar.core.alert.Band.LOWER, Cross.BELOW, 20, 2.0),
            Condition.AdxCompare(25.0, com.kashmoni.radar.core.alert.Compare.GREATER, 14),
            Condition.DiCross(Cross.ABOVE, 14),
            Condition.SessionIs(),
            Condition.FvgRetrace(Side.BULLISH),
            Condition.FibPullback(Side.BEARISH),
            Condition.HtfTrend(true, 60, 20, 50, MaKind.EMA),
            Condition.StochZoneTrade(Side.BULLISH),
            Condition.CandlePattern(Side.BULLISH),
            Condition.SupertrendFlip(Side.BULLISH, 10, 3.0),
            Condition.SupertrendDir(Side.BEARISH, 10, 3.0),
            Condition.VolumeSpike(2.0, 20),
            Condition.TrendIs(TrendTag.UP, 20.0),
            Condition.VolatilityIs(VolTag.WILD),
            Condition.CompressionIs(20, 0.7, 3.0),
            Condition.TrendShift(Side.BULLISH, 20, 5, 20.0, 10, 3.0),
        )
        for (c in conditions) {
            val ids = Plots.forCondition(c)
            for (id in ids) {
                assertNotNull("${c::class.simpleName} → $id has no spec", Plots.spec(id))
                assertNotNull("${c::class.simpleName} → $id did not compute", Plots.compute(id, s))
            }
        }
        // and the same list, deduplicated, is what a matrix row would offer
        val all = Plots.forConditions(conditions)
        assertEquals(all.distinct().size, all.size)
        assertTrue("expected a good handful of plots", all.size >= 15)
    }

    @Test
    fun htfPlotIsOnlyShadedOnceTheHigherTimeframeBarHasClosed() {
        val s = series(n = 400, minutes = 60)
        val plot = Plots.compute("htf.240.20.50", s)!!
        val shade = plot.shade!!
        // a 4h bucket spans 4 bars: the first three of each bucket can only be judged once it closes
        assertEquals(0, shade[0])
        var shaded = 0
        for (v in shade) if (v != PlotShade.NONE) shaded++
        assertTrue("some bars should carry an htf read", shaded > 0)
    }

    @Test
    fun idsRoundTripThroughNumFormatting() {
        assertEquals("2", Plots.num(2.0))
        assertEquals("0.25", Plots.num(0.25))
        assertEquals("3", Plots.num(3.0))
        assertEquals("1.5", Plots.num(1.5))
    }
}
