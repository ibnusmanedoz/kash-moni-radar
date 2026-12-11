package com.kashmoni.radar.core.server

import com.kashmoni.radar.core.model.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v2.3 — the chart-bars wire format: timeframe labels and the bar round trip. */
class CandleWireTest {

    @Test
    fun `timeframe parsing accepts what a human would type`() {
        assertEquals(15, CandleWire.tfMinutes("M15"))
        assertEquals(15, CandleWire.tfMinutes("m15"))
        assertEquals(15, CandleWire.tfMinutes("15m"))
        assertEquals(15, CandleWire.tfMinutes("15"))
        assertEquals(60, CandleWire.tfMinutes("H1"))
        assertEquals(240, CandleWire.tfMinutes("h4"))
        assertEquals(240, CandleWire.tfMinutes("4H"))
        assertEquals(1440, CandleWire.tfMinutes("D1"))
        assertEquals(1440, CandleWire.tfMinutes("1d"))
    }

    @Test
    fun `nonsense timeframes are rejected, not guessed`() {
        assertNull(CandleWire.tfMinutes(""))
        assertNull(CandleWire.tfMinutes("fortnight"))
        assertNull(CandleWire.tfMinutes("0"))
        assertNull(CandleWire.tfMinutes("M99"))
        assertNull(CandleWire.tfMinutes("H30"))
        assertNull(CandleWire.tfMinutes("D9"))
        assertNull(CandleWire.tfMinutes("-15"))
    }

    @Test
    fun `labels round trip`() {
        listOf(15, 30, 60, 240, 1440).forEach {
            assertEquals(it, CandleWire.tfMinutes(CandleWire.label(it)))
        }
        assertEquals("M15", CandleWire.label(15))
        assertEquals("H4", CandleWire.label(240))
        assertEquals("D1", CandleWire.label(1440))
        assertEquals("90m", CandleWire.label(90))
    }

    @Test
    fun `a bar survives the wire`() {
        val c = Candle(1_700_000_000L, 2000.0, 2010.5, 1990.25, 2005.75, 1234.5)
        val d = CandleWire.toDto(c)
        assertEquals(c.timeSec, d.t)
        assertEquals(c.high, d.h, 0.0)
        assertEquals(c.low, d.l, 0.0)
        assertEquals(c.volume, d.v, 0.0)
        assertEquals(c, CandleWire.toCandle(d))
    }
}
