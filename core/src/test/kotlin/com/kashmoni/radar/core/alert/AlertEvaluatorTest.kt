package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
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

class AlertEvaluatorTest {

    private val tf = 5
    private val t0 = 1_760_000_000L

    /** Bars with the given closes; open = previous close, high/low ±0.5 around the body. */
    private fun series(vararg closes: Double): CandleSeries {
        val bars = closes.mapIndexed { i, c ->
            val o = if (i == 0) c else closes[i - 1]
            Candle(t0 + i * tf * 60L, o, maxOf(o, c) + 0.5, minOf(o, c) - 0.5, c)
        }
        return CandleSeries("TEST", tf, bars)
    }

    /** "now" = just after the last bar closed, so every bar counts as closed. */
    private fun nowAfter(s: CandleSeries) = s.candles.last().timeSec + tf * 60L + 1

    /** "now" = inside the last bar, so the last bar is still forming. */
    private fun nowDuring(s: CandleSeries) = s.candles.last().timeSec + 60L

    private fun rule(vararg c: Condition, trigger: Trigger = Trigger.ON_CLOSE, match: Match = Match.ALL, repeat: Boolean = true) =
        AlertRule("a1", "test", "TEST", tf, c.toList(), match = match, trigger = trigger, repeat = repeat)

    @Test
    fun priceCrossAbove_firesOnlyOnTheCrossingBar() {
        val r = rule(Condition.PriceCross(100.0, Cross.ABOVE))
        val crossing = series(98.0, 99.0, 101.0)
        assertNotNull(AlertEvaluator.evaluate(r, crossing, nowAfter(crossing)))
        val already = series(98.0, 101.0, 102.0)
        assertNull("no cross on the last bar", AlertEvaluator.evaluate(r, already, nowAfter(already)))
    }

    @Test
    fun onClose_ignoresTheFormingBar() {
        val r = rule(Condition.PriceCross(100.0, Cross.ABOVE))
        val s = series(98.0, 99.0, 101.0)
        // last bar (101) is still forming → evaluated bar is 99, no cross yet
        assertNull(AlertEvaluator.evaluate(r, s, nowDuring(s)))
        // intra-candle sees the forming bar immediately
        val intrabar = rule(Condition.PriceCross(100.0, Cross.ABOVE), trigger = Trigger.INTRABAR)
        assertNotNull(AlertEvaluator.evaluate(intrabar, s, nowDuring(s)))
    }

    @Test
    fun neverFiresTwiceOnTheSameBar() {
        var r = rule(Condition.PriceCompare(100.0, Compare.GREATER))
        val s = series(98.0, 101.0, 102.0)
        val now = nowAfter(s)
        val out = AlertEvaluator.evaluate(r, s, now)
        assertNotNull(out)
        r = AlertEvaluator.afterFire(r, out!!, now)
        assertNull(AlertEvaluator.evaluate(r, s, now + 30))
        assertEquals(1, r.fireCount)
    }

    @Test
    fun oneShotAlert_switchesItselfOff() {
        var r = rule(Condition.PriceCompare(100.0, Compare.GREATER), repeat = false)
        val s = series(98.0, 101.0)
        val out = AlertEvaluator.evaluate(r, s, nowAfter(s))!!
        r = AlertEvaluator.afterFire(r, out, nowAfter(s))
        assertFalse(r.enabled)
        val later = series(98.0, 101.0, 103.0)
        assertNull(AlertEvaluator.evaluate(r, later, nowAfter(later)))
    }

    @Test
    fun cooldown_blocksRefiringUntilItExpires() {
        val s1 = series(98.0, 101.0)
        val now1 = nowAfter(s1)
        val base = rule(Condition.PriceCompare(100.0, Compare.GREATER)).copy(cooldownMin = 30)
        val fired = AlertEvaluator.afterFire(base, AlertEvaluator.evaluate(base, s1, now1)!!, now1)
        val s2 = series(98.0, 101.0, 102.0)
        assertNull(AlertEvaluator.evaluate(fired, s2, now1 + 10 * 60))
        assertNotNull(AlertEvaluator.evaluate(fired, s2, now1 + 31 * 60))
    }

    @Test
    fun matchAll_vs_matchAny() {
        val s = series(98.0, 101.0)
        val yes = Condition.PriceCompare(100.0, Compare.GREATER)
        val no = Condition.PriceCompare(200.0, Compare.GREATER)
        assertNull(AlertEvaluator.evaluate(rule(yes, no, match = Match.ALL), s, nowAfter(s)))
        val any = AlertEvaluator.evaluate(rule(yes, no, match = Match.ANY), s, nowAfter(s))
        assertNotNull(any)
        assertEquals(listOf(yes.describe()), any!!.firedDetails)
    }

    @Test
    fun rsiCrossBelow30_onAFallingTape() {
        // 20 flat-ish bars then a hard sell-off: RSI must cross below 30 at some bar
        val closes = DoubleArray(20) { 100.0 + (if (it % 2 == 0) 0.3 else -0.3) } + doubleArrayOf(99.0, 97.5, 96.0, 94.0, 92.0)
        val cond = Condition.RsiCross(30.0, Cross.BELOW)
        val s = series(*closes)
        val hits = (1 until s.size).filter { cond.test(s, it) }
        assertEquals("exactly one cross below 30", 1, hits.size)
    }

    @Test
    fun conditionsAreFalse_notCrashing_onShortData() {
        val s = series(100.0, 101.0)
        val all = listOf(
            Condition.RsiCross(), Condition.RsiCompare(), Condition.StochCross(), Condition.StochCompare(),
            Condition.MacdSignalCross(), Condition.MacdZeroCross(), Condition.MaCross(), Condition.PriceMaCross(),
            Condition.BollingerCross(), Condition.AdxCompare(), Condition.DiCross(),
        )
        for (c in all) assertFalse(c.describe(), c.test(s, 1))
    }

    @Test
    fun rules_roundTripThroughJson() {
        val r = AlertRule(
            id = "x", name = "Gold pullback", symbol = "XAUUSD", timeframeMin = 15,
            conditions = listOf(
                Condition.StochCross(Cross.ABOVE, zone = 20.0),
                Condition.PriceMaCross(20, Cross.ABOVE, MaKind.EMA),
                Condition.BollingerCross(Band.LOWER, Cross.BELOW),
            ),
            match = Match.ALL, trigger = Trigger.INTRABAR, repeat = false, cooldownMin = 15,
        )
        val json = RadarJson.encodeToString(listOf(r))
        assertTrue(json.contains("\"type\":\"stoch_cross\""))
        val back = RadarJson.decodeFromString<List<AlertRule>>(json)
        assertEquals(listOf(r), back)
    }

    @Test
    fun instruments_resolveCatalogAndCustomBinancePairs() {
        assertEquals("frxXAUUSD", Instruments.resolve("XAUUSD")!!.feedSymbol)
        assertEquals(MarketClass.CRYPTO_FUT, Instruments.resolve("BTCUSDT.P")!!.market)
        assertEquals(MarketClass.CRYPTO_SPOT, Instruments.resolve("pepeusdt")!!.market)
        assertNull(Instruments.resolve("NOT A SYMBOL"))
    }
}
