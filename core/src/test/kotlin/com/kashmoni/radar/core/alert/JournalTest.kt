package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.strategy.ScanEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M6 — SPEC §18 journaling: an alert becomes a record of what you did, not just what the app saw.
 *
 * These tests guard the honesty rules: unanswered alerts are counted, a win rate is never invented
 * out of a one-trade sample, and the journal says "too few trades" instead of a confident number.
 */
class JournalTest {

    private fun event(
        id: String,
        symbol: String = "XAUUSD",
        grade: Grade? = Grade.A,
        taken: Boolean? = null,
        r: Double? = null,
        firedAt: Long = 1_700_000_000,
        closedAt: Long = 0,
    ) = FireEvent(
        id = id,
        alertId = "a-$id",
        alertName = "Gold breakout",
        symbol = symbol,
        timeframeMin = 15,
        barTime = firedAt - 900,
        firedAt = firedAt,
        price = 2000.0,
        details = listOf("[15m] close > EMA200"),
        grade = grade,
        taken = taken,
        outcomeR = r,
        closedAt = closedAt,
    )

    @Test
    fun `empty journal is empty, not zero percent`() {
        val s = Journal.stats(emptyList())
        assertEquals(0, s.fired)
        assertNull(s.winRate)
        assertNull(s.expectancyR)
        assertNull(s.takeRate)
        assertTrue(s.summary().contains("No alerts fired"))
    }

    @Test
    fun `unanswered alerts are counted and never silently dropped`() {
        val events = listOf(
            event("1", taken = true, r = 2.0),
            event("2", taken = true, r = -1.0),
            event("3", taken = false),
            event("4"),
        )
        val s = Journal.stats(events)
        assertEquals(4, s.fired)
        assertEquals(2, s.taken)
        assertEquals(1, s.skipped)
        assertEquals(1, s.undecided)
        assertEquals(2, s.closed)
        assertEquals(1, s.wins)
        assertEquals(1, s.losses)
        assertEquals(1.0, s.totalR, 1e-9)
        assertEquals(0.5, s.winRate!!, 1e-9)
        assertEquals(0.5, s.expectancyR!!, 1e-9)
        assertEquals(2.0 / 3.0, s.takeRate!!, 1e-9)
    }

    @Test
    fun `a taken trade with no result yet counts as open, not as a win`() {
        val s = Journal.stats(listOf(event("1", taken = true, r = null)))
        assertEquals(1, s.taken)
        assertEquals(1, s.open)
        assertEquals(0, s.closed)
        assertNull(s.winRate)
        assertEquals(0.0, s.totalR, 1e-9)
    }

    @Test
    fun `results inside the breakeven band are neither wins nor losses`() {
        val s = Journal.stats(listOf(event("1", taken = true, r = 0.02), event("2", taken = true, r = -0.03)))
        assertEquals(2, s.breakeven)
        assertEquals(0, s.wins)
        assertEquals(0, s.losses)
        assertEquals(2, s.closed)
        assertEquals(0.0, s.winRate!!, 1e-9)
        assertEquals(-0.005, s.expectancyR!!, 1e-9)
    }

    @Test
    fun `thin samples are labelled thin and best and worst are kept`() {
        val few = Journal.stats(listOf(event("1", taken = true, r = 3.0), event("2", taken = true, r = -1.0)))
        assertTrue(few.thin)
        assertEquals(3.0, few.bestR, 1e-9)
        assertEquals(-1.0, few.worstR, 1e-9)
        assertTrue(few.summary().contains("too few trades"))

        val many = (1..JournalStats.MIN_CLOSED).map { event("$it", taken = true, r = 1.0) }
        val s = Journal.stats(many)
        assertFalse(s.thin)
        assertEquals(1.0, s.expectancyR!!, 1e-9)
        assertFalse(s.summary().contains("too few trades"))
    }

    @Test
    fun `grade breakdown separates A from C and skips empty buckets`() {
        val events = listOf(
            event("1", grade = Grade.A, taken = true, r = 2.0),
            event("2", grade = Grade.A, taken = true, r = -1.0),
            event("3", grade = Grade.C, taken = true, r = -2.0),
            event("4", grade = null, taken = false),
        )
        val byGrade = Journal.byGrade(events)
        assertEquals(listOf("A", "C", "ungraded"), byGrade.map { it.label })
        val a = byGrade.first()
        assertEquals(2, a.stats.fired)
        assertEquals(1.0, a.stats.totalR, 1e-9)
        assertEquals(0.5, a.stats.winRate!!, 1e-9)
        assertEquals(1, byGrade.last().stats.skipped)
    }

    @Test
    fun `symbol breakdown puts the busiest market first`() {
        val events = listOf(
            event("1", symbol = "XAUUSD", taken = true, r = 1.0),
            event("2", symbol = "EURUSD", taken = true, r = 1.0),
            event("3", symbol = "EURUSD", taken = true, r = -1.0),
        )
        val bySymbol = Journal.bySymbol(events)
        assertEquals(listOf("EURUSD", "XAUUSD"), bySymbol.map { it.symbol })
        assertEquals(0.0, bySymbol.first().stats.totalR, 1e-9)
    }

    @Test
    fun `streak counts closed taken trades newest first`() {
        val events = listOf(
            event("1", taken = true, r = 1.0, closedAt = 100),
            event("2", taken = true, r = 2.0, closedAt = 200),
            event("3", taken = true, r = -1.0, closedAt = 50),
            event("4", taken = false, closedAt = 300),
        )
        assertEquals(2, Journal.streak(events))
        assertEquals(-1, Journal.streak(listOf(event("9", taken = true, r = -2.0, closedAt = 10))))
        assertEquals(0, Journal.streak(emptyList()))
    }

    @Test
    fun `pending lists unanswered alerts and still-open trades, oldest first`() {
        val events = listOf(
            event("1", taken = true, r = 1.0, firedAt = 10),
            event("2", firedAt = 30),
            event("3", taken = true, r = null, firedAt = 20),
        )
        assertEquals(listOf("3", "2"), Journal.pending(events).map { it.id })
    }
}

/**
 * S5 — the Scan screen's three inputs: which markets (watchlist / session / manual list) and how
 * many (the user's cap). The sweep must be repeatable and must never quietly exceed the cap.
 */
class ScanScopeTest {

    @Test
    fun `class scope keeps one class and honours the cap`() {
        // cap 2 is clamped up to MARKET_CAP_MIN, so the result is every metal up to that floor
        val metals = ScanEngine.scope(Instruments.all, MarketClass.METALS, cap = 2)
        val metalCount = Instruments.all.count { it.market == MarketClass.METALS }
        assertEquals(minOf(metalCount, ScanEngine.cap(2)), metals.size)
        assertTrue(metals.all { it.market == MarketClass.METALS })
        val forex = ScanEngine.scope(Instruments.all, MarketClass.FOREX)
        assertTrue(forex.isNotEmpty())
        assertTrue(forex.all { it.market == MarketClass.FOREX })
    }

    @Test
    fun `cap is clamped into the allowed range`() {
        assertEquals(ScanEngine.MARKET_CAP_MIN, ScanEngine.cap(0))
        assertEquals(ScanEngine.MARKET_CAP_MAX, ScanEngine.cap(5000))
        assertEquals(55, ScanEngine.cap(55))
        val all = ScanEngine.scope(Instruments.all, null, cap = 1000)
        assertEquals(minOf(ScanEngine.MARKET_CAP_MAX, Instruments.all.size), all.size)
    }

    @Test
    fun `asian session holds only the around-the-clock markets`() {
        val asian = ScanEngine.sessionScope(Instruments.all, Session.ASIAN)
        assertTrue(asian.isNotEmpty())
        assertTrue(
            asian.all {
                it.market == MarketClass.CRYPTO_SPOT || it.market == MarketClass.CRYPTO_FUT ||
                    it.market == MarketClass.SYNTHETICS || it.feed == FeedId.BYBIT
            },
        )
        assertTrue(ScanEngine.tradesIn(MarketClass.FOREX, Session.ASIAN).not())
        assertTrue(ScanEngine.tradesIn(MarketClass.SYNTHETICS, Session.ASIAN))
        // v2.2 — a Bybit metal perp trades around the clock; the spot metal behind it does not.
        assertTrue(ScanEngine.tradesIn(Instruments.resolve("XAUUSDT.P")!!, Session.ASIAN))
        assertTrue(ScanEngine.tradesIn(MarketClass.METALS, Session.ASIAN).not())
    }

    @Test
    fun `london and new york include forex and metals`() {
        for (session in listOf(Session.LONDON, Session.NY)) {
            val scope = ScanEngine.sessionScope(Instruments.all, session)
            assertTrue(ScanEngine.tradesIn(MarketClass.FOREX, session))
            assertTrue(ScanEngine.tradesIn(MarketClass.METALS, session))
            assertTrue(scope.any { it.market == MarketClass.FOREX })
            assertTrue(scope.any { it.market == MarketClass.METALS })
        }
        assertTrue(ScanEngine.tradesIn(MarketClass.SYNTHETICS, Session.LATE))
        assertTrue(ScanEngine.tradesIn(MarketClass.CRYPTO_FUT, Session.LATE))
    }

    @Test
    fun `watchlist scope keeps only the symbols you follow and ignores the rest`() {
        val scope = ScanEngine.watchlistScope(Instruments.all, listOf("XAUUSD", "NOT_A_MARKET", "EURUSD"))
        assertEquals(setOf("XAUUSD", "EURUSD"), scope.map { it.symbol }.toSet())
        assertTrue(ScanEngine.watchlistScope(Instruments.all, emptyList()).isEmpty())
    }

    @Test
    fun `manual list follows the declared instrument order so a sweep repeats`() {
        val a = ScanEngine.manualScope(Instruments.all, listOf("EURUSD", "XAUUSD"))
        val b = ScanEngine.manualScope(Instruments.all, listOf("XAUUSD", "EURUSD"))
        assertEquals(a.map { it.symbol }.toSet(), b.map { it.symbol }.toSet())
        assertEquals(a.map { it.symbol }, b.map { it.symbol })
        assertNotNull(a.firstOrNull())
    }
}

/** v1.11.0 — the bigger catalogue: every class still gets a fair share of a capped scan. */
class MarketCatalogueTest {

    @Test
    fun `symbols are unique`() {
        val dupes = Instruments.all.groupBy { it.symbol }.filter { it.value.size > 1 }.keys
        assertTrue("duplicate symbols: $dupes", dupes.isEmpty())
    }

    @Test
    fun `stock indices are listed, legal for strategies and count whole points`() {
        val us30 = Instruments.resolve("US30")
        assertNotNull(us30)
        assertEquals(MarketClass.INDICES, us30!!.market)
        assertEquals("OTC_DJI", us30.feedSymbol)
        assertTrue(ScanEngine.legalFor(us30).isNotEmpty())
        assertEquals("40 pts", com.kashmoni.radar.core.market.Points.distance(us30, 40.0, 42000.0))
        assertTrue(ScanEngine.tradesIn(MarketClass.INDICES, Session.NY))
        assertTrue(ScanEngine.tradesIn(MarketClass.INDICES, Session.ASIAN).not())
    }

    @Test
    fun `a capped scan reaches every market class`() {
        val all = ScanEngine.scope(Instruments.all, null, cap = 20)
        assertEquals(20, all.size)
        for (cls in MarketClass.entries) assertTrue("missing $cls", all.any { it.market == cls })
        val london = ScanEngine.sessionScope(Instruments.all, Session.LONDON, cap = 10)
        assertTrue(london.any { it.market == MarketClass.METALS })
        assertTrue(london.any { it.market == MarketClass.INDICES })
    }

    @Test
    fun `deriv markets deriv does not serve are hidden, the rest stay`() {
        try {
            Instruments.setDerivActive(setOf("frxEURUSD", "R_100"))
            val listed = Instruments.listed().map { it.symbol }.toSet()
            assertTrue("EURUSD" in listed && "R_100" in listed)
            assertTrue("BTCUSDT" in listed)          // Binance markets are never filtered
            assertTrue("GBPUSD" !in listed && "US30" !in listed)
            Instruments.setDerivActive(null)
            assertEquals(Instruments.all.size, Instruments.listed().size)
        } finally {
            Instruments.setDerivActive(null)
        }
    }
}
