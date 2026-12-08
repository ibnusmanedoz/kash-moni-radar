"""M6 + S5 core patch: journaling fields on FireEvent, scan scope/cap in ScanEngine, settings."""
import sys
from patch import patch

# ---------------------------------------------------------------- FireEvent: journaling (M6)
patch(
    "core/src/main/kotlin/com/kashmoni/radar/core/alert/AlertRule.kt",
    """    val details: List<String>,
    val grade: Grade? = null,
    val gradeNotes: List<String> = emptyList(),
)""",
    """    val details: List<String>,
    val grade: Grade? = null,
    val gradeNotes: List<String> = emptyList(),
    /**
     * M6 journaling — did YOU take this trade? null = not answered yet (the entry is still waiting
     * on the Journal screen), true = took it, false = saw it and skipped it.
     */
    val taken: Boolean? = null,
    /** What the trade you took made or lost, in R (risk multiples). null = still open, not recorded. */
    val outcomeR: Double? = null,
    /** Your own note: why you took it, what you saw, what you'd do differently. */
    val note: String = "",
    /** When you recorded the result (epoch seconds). */
    val closedAt: Long = 0,
)""",
)

# ---------------------------------------------------------------- AppSettings: scan scope inputs (S5)
patch(
    "core/src/main/kotlin/com/kashmoni/radar/core/alert/AlertRule.kt",
    """    /** Trade-plan calculator: account balance and risk per trade. */
    val balance: Double = 0.0,
    val riskPct: Double = 1.0,
)""",
    """    /** Trade-plan calculator: account balance and risk per trade. */
    val balance: Double = 0.0,
    val riskPct: Double = 1.0,
    /**
     * S5 — most markets one Scan sweep may run over. [ScanEngine.MARKET_CAP] is only the default:
     * a cold sweep is one request per market, so this is the user's dial, not the app's opinion.
     */
    val marketCap: Int = com.kashmoni.radar.core.strategy.ScanEngine.MARKET_CAP,
    /** S5 — the symbols you picked for the Scan screen's manual list (app keys, e.g. XAUUSD). */
    val scanManualSymbols: List<String> = emptyList(),
)""",
)

# ---------------------------------------------------------------- ScanEngine: scope, session, cap (S5)
patch(
    "core/src/main/kotlin/com/kashmoni/radar/core/strategy/ScanEngine.kt",
    "import com.kashmoni.radar.core.market.MarketClass\n",
    "import com.kashmoni.radar.core.market.MarketClass\nimport com.kashmoni.radar.core.market.Session\n",
)

patch(
    "core/src/main/kotlin/com/kashmoni/radar/core/strategy/ScanEngine.kt",
    """    /** Cap on markets in one sweep, so a scan can't turn into hundreds of requests. */
    const val MARKET_CAP = 40""",
    """    /** Default cap on markets in one sweep, so a scan can't turn into hundreds of requests. */
    const val MARKET_CAP = 40

    /** The user may move the cap between these two (Settings › Scan). */
    const val MARKET_CAP_MIN = 10
    const val MARKET_CAP_MAX = 100

    /** Clamps a stored/settings cap into the allowed range. */
    fun cap(value: Int): Int = value.coerceIn(MARKET_CAP_MIN, MARKET_CAP_MAX)""",
)

patch(
    "core/src/main/kotlin/com/kashmoni/radar/core/strategy/ScanEngine.kt",
    """    /** The markets one sweep runs over: one market class, or everything, capped by [MARKET_CAP]. */
    fun scope(instruments: List<Instrument>, market: MarketClass? = null): List<Instrument> =
        instruments.filter { market == null || it.market == market }.distinctBy { it.symbol }.take(MARKET_CAP)
}""",
    """    /** The markets one sweep runs over: one market class, or everything, capped by [cap]. */
    fun scope(instruments: List<Instrument>, market: MarketClass? = null, cap: Int = MARKET_CAP): List<Instrument> =
        instruments.filter { market == null || it.market == market }.distinctBy { it.symbol }.take(cap(cap))

    /**
     * S5 — does this market class actually trade during [session]? Forex and metals only trade in
     * London and New York; crypto and the synthetics run around the clock, so they are always in.
     * (The JPY/AUD/NZD crosses do trade in Tokyo, but the app has no Tokyo-session strategies, so
     * it says so plainly instead of pretending the session has fresh liquidity.)
     */
    fun tradesIn(market: MarketClass, session: Session): Boolean = when (market) {
        MarketClass.FOREX, MarketClass.METALS -> session == Session.LONDON || session == Session.NY
        MarketClass.CRYPTO_SPOT, MarketClass.CRYPTO_FUT, MarketClass.SYNTHETICS -> true
    }

    /** S5 — only the markets that are actually open in [session], capped by [cap]. */
    fun sessionScope(instruments: List<Instrument>, session: Session, cap: Int = MARKET_CAP): List<Instrument> =
        instruments.filter { tradesIn(it.market, session) }.distinctBy { it.symbol }.take(cap(cap))

    /**
     * S5 — the watchlist: only the symbols the user actually follows ([symbols] comes from the
     * enabled alerts and strategy watches). Unknown symbols are ignored rather than guessed at.
     */
    fun watchlistScope(instruments: List<Instrument>, symbols: Collection<String>, cap: Int = MARKET_CAP): List<Instrument> {
        val wanted = symbols.toSet()
        return instruments.filter { it.symbol in wanted }.distinctBy { it.symbol }.take(cap(cap))
    }

    /** S5 — a manual list, in the order the instruments are declared (so a sweep is repeatable). */
    fun manualScope(instruments: List<Instrument>, symbols: Collection<String>, cap: Int = MARKET_CAP): List<Instrument> =
        watchlistScope(instruments, symbols, cap)
}""",
)

print("core patched")
