package com.kashmoni.radar.core.strategy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.10.1 — the Markets-list trend glyph. The point of these tests is that the bar is readable and
 * monotone, and that the app's own 20/25 thresholds land where the guide says they do.
 */
class TrendMeterTest {

    private val eps = 1e-9

    @Test
    fun `no reading fills nothing`() {
        assertEquals(0.0, TrendMeter.fill(null), eps)
        assertEquals(0.0, TrendMeter.fill(Double.NaN), eps)
        assertEquals(0.0, TrendMeter.fill(0.0), eps)
        assertEquals(0.0, TrendMeter.fill(-4.0), eps)
        assertEquals(0, TrendMeter.bars(null))
    }

    @Test
    fun `the app thresholds sit at the documented heights`() {
        assertEquals(0.45, TrendMeter.fill(MarketReader.ADX_TREND), eps)   // 20 -> 45%
        assertEquals(0.65, TrendMeter.fill(MarketReader.ADX_STRONG), eps)  // 25 -> 65%
        assertEquals(1.00, TrendMeter.fill(TrendMeter.ADX_FULL), eps)      // 45 -> full
    }

    @Test
    fun `a half reading is not a fifth of the track`() {
        // The old linear idea (adx/100) would put ADX 22 at 22% of the bar. It is a real trend.
        assertTrue("ADX 22 should be past half", TrendMeter.fill(22.0) > 0.5)
        assertTrue("ADX 14 should stay low", TrendMeter.fill(14.0) < 0.35)
    }

    @Test
    fun `fill is monotone and never leaves the track`() {
        var last = -1.0
        var a = 0.0
        while (a <= 70.0) {
            val f = TrendMeter.fill(a)
            assertTrue("fill($a) went backwards", f >= last - eps)
            assertTrue("fill($a) out of range", f in 0.0..1.0)
            last = f
            a += 0.25
        }
        assertEquals(1.0, TrendMeter.fill(70.0), eps)
        assertEquals(1.0, TrendMeter.fill(200.0), eps)
    }

    @Test
    fun `bar count tracks the reading`() {
        assertEquals(0, TrendMeter.bars(2.0))    // dead flat
        assertEquals(1, TrendMeter.bars(8.0))
        assertEquals(1, TrendMeter.bars(14.0))   // ranging
        assertEquals(2, TrendMeter.bars(22.0))   // weak trend
        assertEquals(3, TrendMeter.bars(31.0))
        assertEquals(4, TrendMeter.bars(44.0))   // strong
        assertEquals(4, TrendMeter.bars(80.0))
    }

    @Test
    fun `bar count never disagrees with which side of the threshold the reading is on`() {
        // Below ADX 20 = under two bars, at or above ADX 25 = at least three. This is the one
        // promise the glyph makes about the app's own idea of a trend.
        assertTrue(TrendMeter.bars(19.9) <= 2)
        assertTrue(TrendMeter.bars(MarketReader.ADX_TREND) <= 2)
        assertTrue(TrendMeter.bars(MarketReader.ADX_STRONG) >= 3)
    }
}
