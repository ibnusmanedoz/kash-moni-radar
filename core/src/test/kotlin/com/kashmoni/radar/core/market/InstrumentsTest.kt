package com.kashmoni.radar.core.market

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Catalog lookups. v2.3.1 — the metals are quoted as USDT perpetuals on Bybit, where the exchange's
 * own symbol has no ".P" suffix, so a trader typing XAUUSDT (or the candles endpoint asked for it)
 * must land on the same instrument as XAUUSDT.P. Crypto pairs must not change meaning: a plain
 * BTCUSDT is still spot.
 */
class InstrumentsTest {

    @Test
    fun metalsAnswerToBothSpellings() {
        for (exchange in listOf("XAUUSDT", "XAGUSDT", "XAUTUSDT")) {
            val byExchange = Instruments.resolve(exchange)
            assertNotNull("$exchange must resolve", byExchange)
            assertEquals("$exchange.P", byExchange!!.symbol)
            assertEquals("$exchange comes from the exchange feed", FeedId.BYBIT, byExchange.feed)
            assertEquals(exchange, byExchange.feedSymbol)
            assertEquals(MarketClass.METALS, byExchange.market)
            assertEquals(Instruments.resolve("$exchange.P"), byExchange)
        }
    }

    @Test
    fun plainCryptoPairIsStillSpot() {
        val spot = Instruments.resolve("BTCUSDT")
        assertNotNull(spot)
        assertEquals("BTCUSDT", spot!!.symbol)
        assertEquals(FeedId.BINANCE_SPOT, spot.feed)

        val perp = Instruments.resolve("BTCUSDT.P")
        assertNotNull(perp)
        assertEquals(FeedId.BINANCE_FUTURES, perp!!.feed)
    }

    @Test
    fun aPairNobodyListedIsStillReadAsSpot() {
        val made = Instruments.resolve("ZZZUSDT")
        assertNotNull(made)
        assertEquals(FeedId.BINANCE_SPOT, made!!.feed)
    }

    @Test
    fun derivCodesAreUntouched() {
        assertEquals("EURUSD", Instruments.resolve("eurusd")?.symbol)
        assertEquals("frxEURUSD", Instruments.resolve("EURUSD")?.feedSymbol)
    }

    /** v2.5.0 — the 3-minute chart: the enum, its minutes back-lookup and the picker lists. */
    @Test
    fun threeMinuteTimeframeIsFirstClass() {
        assertEquals(3, Timeframe.M3.minutes)
        assertEquals("3m", Timeframe.M3.label)
        assertEquals(180L, Timeframe.M3.seconds)
        assertEquals(Timeframe.M3, Timeframe.of(3))
        // The picker offers every entry in order, smallest first, and M3 sits right after M1.
        assertEquals(Timeframe.entries.sortedBy { it.minutes }, Timeframe.entries.toList())
        assertEquals(Timeframe.M1, Timeframe.entries[0])
        assertEquals(Timeframe.M3, Timeframe.entries[1])
        assertTrue("entry timeframes must offer 3m", com.kashmoni.radar.core.strategy.Strategies.ENTRY_TFS.contains(Timeframe.M3))
        // Pairs the app actually offers obey "trend bigger, at most 60×, and a whole number of entries".
        for (t in com.kashmoni.radar.core.strategy.Strategies.TREND_TFS) {
            val ok = com.kashmoni.radar.core.strategy.Strategies.entryTfsFor(t)
            assertTrue("$t must have at least one entry chart", ok.isNotEmpty())
            for (e in ok) {
                assertTrue("$e must be smaller than $t", e.minutes < t.minutes)
                assertTrue("$t / $e must be ≤ 60", t.minutes / e.minutes <= 60)
                assertEquals("$t must be a whole number of $e bars", 0, t.minutes % e.minutes)
            }
        }
        // 3m is a legal entry under the two trend charts a day-trader actually pairs it with.
        assertTrue(com.kashmoni.radar.core.strategy.Strategies.entryTfsFor(Timeframe.H1).contains(Timeframe.M3))
        assertTrue(com.kashmoni.radar.core.strategy.Strategies.entryTfsFor(Timeframe.M15).contains(Timeframe.M3))
    }

    /**
     * v2.5.1 — the Deriv spike family is complete: Boom and Crash at every published size (150 / 300
     * / 500 / 600 / 900 / 1000). Deriv's newer Crash Boom Flip indices are NOT on the data feed
     * (verified against the live `active_symbols` list and `ticks_history`), so they must not appear
     * here as if they were watchable — Boom/Crash at the same tick size is what Radar can alert on.
     */
    @Test
    fun everyBoomAndCrashSizeIsWatchable() {
        val sizes = listOf("150", "300", "500", "600", "900", "1000")
        val symbols = Instruments.all.map { it.symbol }.toSet()
        for (size in sizes) {
            for (family in listOf("BOOM", "CRASH")) {
                val hit = symbols.any { it.startsWith(family) && it.contains(size) }
                assertTrue("$family $size is missing from the catalogue", hit)
            }
        }
        assertTrue(Instruments.resolve("BOOM150N") != null)
        assertTrue(Instruments.resolve("CRASH150N") != null)
        assertTrue("Flip indices are not on the feed and must not be listed", symbols.none { it.contains("FLIP") })
    }
}
