"""M7: instruments now carry the number of decimals they are quoted to, plus a Points helper."""
import sys, io
sys.path.insert(0, "tools")
from patch import patch

P = "core/src/main/kotlin/com/kashmoni/radar/core/market/Instruments.kt"

patch(P, """data class Instrument(
    val symbol: String,
    val label: String,
    val market: MarketClass,
    val feed: FeedId,
    val feedSymbol: String,
)""", """data class Instrument(
    val symbol: String,
    val label: String,
    val market: MarketClass,
    val feed: FeedId,
    val feedSymbol: String,
    /**
     * How many decimals this symbol is quoted to (EURUSD 5, USDJPY 3, XAUUSD 2, BTCUSDT 2).
     * 0 = unknown: the size is then inferred from the price. It exists so an alert's levels can
     * be told apart from the noise around them (M7).
     */
    val digits: Int = 0,
)""")

patch(P, """    private fun spot(sym: String, label: String) =
        Instrument(sym, label, MarketClass.CRYPTO_SPOT, FeedId.BINANCE_SPOT, sym)

    private fun perp(base: String, label: String) =
        Instrument("$base.P", label, MarketClass.CRYPTO_FUT, FeedId.BINANCE_FUTURES, base)

    private fun fx(sym: String, label: String) =
        Instrument(sym, label, MarketClass.FOREX, FeedId.DERIV, "frx$sym")

    private fun metal(sym: String, label: String) =
        Instrument(sym, label, MarketClass.METALS, FeedId.DERIV, "frx$sym")

    private fun synth(sym: String, label: String) =
        Instrument(sym, label, MarketClass.SYNTHETICS, FeedId.DERIV, sym)""",
"""    private fun spot(sym: String, label: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.CRYPTO_SPOT, FeedId.BINANCE_SPOT, sym, digits)

    private fun perp(base: String, label: String, digits: Int = 2) =
        Instrument("$base.P", label, MarketClass.CRYPTO_FUT, FeedId.BINANCE_FUTURES, base, digits)

    private fun fx(sym: String, label: String) =
        Instrument(sym, label, MarketClass.FOREX, FeedId.DERIV, "frx$sym", if (sym.endsWith("JPY")) 3 else 5)

    private fun metal(sym: String, label: String, digits: Int) =
        Instrument(sym, label, MarketClass.METALS, FeedId.DERIV, "frx$sym", digits)

    private fun synth(sym: String, label: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.SYNTHETICS, FeedId.DERIV, sym, digits)""")

# per-symbol decimals that a blanket default would get wrong
patch(P, """        spot("XRPUSDT", "XRP"),
        spot("DOGEUSDT", "Dogecoin"),""",
"""        spot("XRPUSDT", "XRP", 4),
        spot("DOGEUSDT", "Dogecoin", 5),""")

patch(P, """        metal("XAUUSD", "Gold"),
        metal("XAGUSD", "Silver"),""",
"""        metal("XAUUSD", "Gold", 2),
        metal("XAGUSD", "Silver", 3),""")

patch(P, """        synth("stpRNG", "Step Index"),""",
"""        synth("stpRNG", "Step Index", 1),""")

patch(P, """        if (upper.endsWith(".P")) {
            val base = upper.removeSuffix(".P")
            if (binancePair.matches(base)) return perp(base, "$base perpetual")
        } else if (binancePair.matches(upper)) {
            return spot(upper, upper)
        }""",
"""        if (upper.endsWith(".P")) {
            val base = upper.removeSuffix(".P")
            if (binancePair.matches(base)) return perp(base, "$base perpetual", 0)
        } else if (binancePair.matches(upper)) {
            return spot(upper, upper, 0)
        }""")

# Points helper, appended to the same file (kept next to Instrument so the two can never drift)
patch(P, """    fun byMarket(): Map<MarketClass, List<Instrument>> = all.groupBy { it.market }
}""",
"""    fun byMarket(): Map<MarketClass, List<Instrument>> = all.groupBy { it.market }
}

/**
 * Prices, points and pips (M7) — the units an alert's levels are quoted in.
 *
 * "One point" is the symbol's smallest quoted step: 0.01 on gold, 0.00001 on EURUSD. FX is the one
 * market traders still talk in pips (10 points), so the app does the same there and nowhere else.
 * A user-typed Binance pair has no digits of its own, so its size is inferred from the price.
 */
object Points {

    /** Decimals to show for this symbol. [price] is only used when the instrument is unknown. */
    fun digits(inst: Instrument?, price: Double? = null): Int {
        if (inst != null && inst.digits > 0) return inst.digits
        val p = kotlin.math.abs(price ?: 0.0)
        return when {
            p >= 10.0 -> 2
            p >= 1.0 -> 4
            p >= 0.1 -> 5
            p == 0.0 -> 2
            else -> 6
        }
    }

    /** The smallest quoted step, i.e. one point. */
    fun pointSize(inst: Instrument?, price: Double? = null): Double =
        10.0.pow(-digits(inst, price).toDouble())

    /** FX only: a pip is ten points, and it is what a trader there quotes a stop in. */
    fun isPips(inst: Instrument?): Boolean = inst?.market == MarketClass.FOREX

    /** A price distance in the unit of the market: points, or pips for FX. */
    fun value(inst: Instrument?, distance: Double, price: Double? = null): Double =
        if (isPips(inst)) distance / (pointSize(inst, price) * 10.0) else distance / pointSize(inst, price)

    fun unit(inst: Instrument?): String = if (isPips(inst)) "pips" else "pts"

    /** "12.4 pips" / "534 pts": a distance the way a trader reads it. */
    fun distance(inst: Instrument?, distance: Double, price: Double? = null): String {
        val v = value(inst, distance, price)
        val s = if (kotlin.math.abs(v) >= 10.0) "%.0f".format(v) else "%.1f".format(v)
        return "$s ${unit(inst)}"
    }

    /** A price at the symbol's own number of decimals ([ref] = the price it belongs to). */
    fun price(inst: Instrument?, value: Double, ref: Double = 0.0): String =
        "%.${digits(inst, if (ref > 0.0) ref else value)}f".format(value)
}""")
print("instruments patched")
