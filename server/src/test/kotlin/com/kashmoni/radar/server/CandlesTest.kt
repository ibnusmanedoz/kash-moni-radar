package com.kashmoni.radar.server

import com.kashmoni.radar.core.model.Candle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.3 — the chart tab's bars: caching, cooldown and the request rules. No network. */
private fun bar(i: Int) =
    Candle(1_700_000_000L + i * 14_400L, 100.0 + i, 101.0 + i, 99.0 + i, 100.5 + i, 10.0)

class CandlesTest {


    private class Fixture {
        var clock = 1_000L
        var calls = 0
        var fail: Exception? = null
        val service = CandleService(
            fetch = { _, _, limit ->
                calls++
                fail?.let { throw it }
                (0 until limit).map { bar(it) }
            },
            now = { clock },
        )
    }

    @Test
    fun `second request inside the ttl is served from cache`() = runBlocking {
        val f = Fixture()
        val first = f.service.get("XAUUSDT", "H4", 200)
        val second = f.service.get("XAUUSDT", "H4", 200)
        assertEquals(1, f.calls)
        assertFalse(first.cached)
        assertTrue(second.cached)
        assertEquals(200, second.bars.size)
        assertEquals("H4", second.tf)
        assertEquals(240, second.tfMin)
        // v2.3.1 — the reply names the catalogue symbol, and XAUUSDT is the Bybit metal perp XAUUSDT.P.
        assertEquals("XAUUSDT.P", second.symbol)
    }

    /** v2.3.1 — a trader typing the exchange's spelling gets the very same market, one download. */
    @Test
    fun `the exchange spelling and the catalogue spelling are one market`() = runBlocking {
        val f = Fixture()
        val typed = f.service.get("xauusdt", "H4", 200)
        val catalogue = f.service.get("XAUUSDT.P", "H4", 200)
        assertEquals("XAUUSDT.P", typed.symbol)
        assertEquals(1, f.calls)
        assertTrue(catalogue.cached)
        assertEquals("XAUUSDT.P", catalogue.symbol)
    }

    @Test
    fun `cache expires and refetches`() = runBlocking {
        val f = Fixture()
        f.service.get("XAUUSDT", "H4", 100)
        f.clock += 301
        val again = f.service.get("XAUUSDT", "H4", 100)
        assertEquals(2, f.calls)
        assertFalse(again.cached)
    }

    @Test
    fun `a different timeframe or size is its own cache line`() = runBlocking {
        val f = Fixture()
        f.service.get("XAUUSDT", "H4", 100)
        f.service.get("XAUUSDT", "H1", 100)
        f.service.get("XAUUSDT", "H4", 200)
        assertEquals(3, f.calls)
    }

    @Test
    fun `short timeframes are cached for less time than long ones`() = runBlocking {
        val f = Fixture()
        f.service.get("XAUUSDT", "M15", 100)
        f.service.get("XAUUSDT", "D1", 100)
        f.clock += 60
        f.service.get("XAUUSDT", "M15", 100)
        f.service.get("XAUUSDT", "D1", 100)
        // the 15-minute chart reloaded, the daily one did not
        assertEquals(3, f.calls)
    }

    @Test
    fun `size is clamped to something sane`() = runBlocking {
        val f = Fixture()
        assertEquals(CandleService.MAX_BARS, f.service.get("BTCUSDT", "H4", 99_999).bars.size)
        assertEquals(CandleService.MIN_BARS, f.service.get("BTCUSDT", "H4", 1).bars.size)
        assertEquals(CandleService.DEFAULT_BARS, f.service.get("BTCUSDT", "H4", null).bars.size)
    }

    @Test
    fun `bad requests say what is wrong`() = runBlocking {
        val f = Fixture()
        val sym = runCatching { f.service.get("", "H4", null) }.exceptionOrNull()
        assertTrue(sym is CandleError)
        val unknown = runCatching { f.service.get("NOPE123", "H4", null) }.exceptionOrNull()
        assertTrue(unknown is CandleError)
        val tf = runCatching { f.service.get("BTCUSDT", "fortnight", null) }.exceptionOrNull()
        assertTrue(tf is CandleError)
        assertEquals(0, f.calls)
    }

    @Test
    fun `a failing feed cools off instead of being hammered`() = runBlocking {
        val f = Fixture()
        f.fail = IllegalStateException("502 from exchange")
        runCatching { f.service.get("XAUUSDT", "H4", 100) }
        val second = runCatching { f.service.get("XAUUSDT", "H4", 100) }.exceptionOrNull()
        assertTrue(second is CandleError)      // answered from the cooldown, not the exchange
        assertEquals(1, f.calls)
        f.clock += 11
        f.fail = null
        assertFalse(f.service.get("XAUUSDT", "H4", 100).cached)
        assertEquals(2, f.calls)
    }

    @Test
    fun `candles survive the trip over the wire`() = runBlocking {
        val f = Fixture()
        val reply = f.service.get("XAUUSDT", "H4", 50)
        val back = reply.bars.map { com.kashmoni.radar.core.server.CandleWire.toCandle(it) }
        assertEquals(bar(0).timeSec, back.first().timeSec)
        assertEquals(50, back.size)
        assertEquals(bar(0).open, back.first().open, 0.0)
    }
}
