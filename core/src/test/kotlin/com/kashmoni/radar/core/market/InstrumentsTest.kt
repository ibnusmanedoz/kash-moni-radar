package com.kashmoni.radar.core.market

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
