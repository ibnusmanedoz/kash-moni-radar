package com.kashmoni.radar.core.market

import kotlin.math.pow

/** Market classes from SPEC §4. They decide which feed a symbol uses and which directions are legal. */
enum class MarketClass(val label: String, val shortAllowed: Boolean) {
    CRYPTO_SPOT("Crypto spot", shortAllowed = false),
    CRYPTO_FUT("Crypto futures", shortAllowed = true),
    FOREX("Forex", shortAllowed = true),
    METALS("Metals", shortAllowed = true),
    SYNTHETICS("Deriv synthetics", shortAllowed = true),
}

/** Where the candles come from. All public market data — no keys, no accounts. */
enum class FeedId { BINANCE_SPOT, BINANCE_FUTURES, DERIV }

/**
 * A tradable symbol as the user knows it (MT5-style name) plus where to fetch it.
 * [symbol] is the app's unique key; [feedSymbol] is what the feed API expects.
 */
data class Instrument(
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
)

/** Supported timeframes, in minutes. Every one of them is served by both Binance and Deriv. */
enum class Timeframe(val minutes: Int, val label: String) {
    M1(1, "1m"), M5(5, "5m"), M15(15, "15m"), M30(30, "30m"),
    H1(60, "1h"), H4(240, "4h"), D1(1440, "1d");

    val seconds: Long get() = minutes * 60L

    companion object {
        fun of(minutes: Int): Timeframe = entries.firstOrNull { it.minutes == minutes } ?: M15
    }
}

object Instruments {

    private fun spot(sym: String, label: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.CRYPTO_SPOT, FeedId.BINANCE_SPOT, sym, digits)

    private fun perp(base: String, label: String, digits: Int = 2) =
        Instrument("$base.P", label, MarketClass.CRYPTO_FUT, FeedId.BINANCE_FUTURES, base, digits)

    private fun fx(sym: String, label: String) =
        Instrument(sym, label, MarketClass.FOREX, FeedId.DERIV, "frx$sym", if (sym.endsWith("JPY")) 3 else 5)

    private fun metal(sym: String, label: String, digits: Int) =
        Instrument(sym, label, MarketClass.METALS, FeedId.DERIV, "frx$sym", digits)

    private fun synth(sym: String, label: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.SYNTHETICS, FeedId.DERIV, sym, digits)

    val all: List<Instrument> = listOf(
        spot("BTCUSDT", "Bitcoin"),
        spot("ETHUSDT", "Ethereum"),
        spot("SOLUSDT", "Solana"),
        spot("BNBUSDT", "BNB"),
        spot("XRPUSDT", "XRP", 4),
        spot("DOGEUSDT", "Dogecoin", 5),
        perp("BTCUSDT", "Bitcoin perpetual"),
        perp("ETHUSDT", "Ethereum perpetual"),
        perp("SOLUSDT", "Solana perpetual"),
        fx("EURUSD", "Euro / US dollar"),
        fx("GBPUSD", "Pound / US dollar"),
        fx("USDJPY", "US dollar / Yen"),
        fx("AUDUSD", "Aussie / US dollar"),
        fx("USDCAD", "US dollar / Loonie"),
        fx("USDCHF", "US dollar / Franc"),
        fx("NZDUSD", "Kiwi / US dollar"),
        fx("EURJPY", "Euro / Yen"),
        fx("GBPJPY", "Pound / Yen"),
        metal("XAUUSD", "Gold", 2),
        metal("XAGUSD", "Silver", 3),
        synth("R_10", "Volatility 10"),
        synth("R_25", "Volatility 25"),
        synth("R_50", "Volatility 50"),
        synth("R_75", "Volatility 75"),
        synth("R_100", "Volatility 100"),
        synth("1HZ10V", "Volatility 10 (1s)"),
        synth("1HZ25V", "Volatility 25 (1s)"),
        synth("1HZ50V", "Volatility 50 (1s)"),
        synth("1HZ75V", "Volatility 75 (1s)"),
        synth("1HZ100V", "Volatility 100 (1s)"),
        synth("BOOM500", "Boom 500"),
        synth("BOOM1000", "Boom 1000"),
        synth("CRASH500", "Crash 500"),
        synth("CRASH1000", "Crash 1000"),
        synth("stpRNG", "Step Index", 1),
    )

    private val bySymbol = all.associateBy { it.symbol }
    private val binancePair = Regex("^[A-Z0-9]{2,15}(USDT|USDC|FDUSD|BTC|ETH)$")

    /**
     * Catalog lookup, plus any other Binance pair typed by the user:
     * "PEPEUSDT" → spot, "PEPEUSDT.P" → perpetual futures.
     */
    fun resolve(symbol: String): Instrument? {
        val s = symbol.trim()
        bySymbol[s]?.let { return it }
        val upper = s.uppercase()
        bySymbol[upper]?.let { return it }
        if (upper.endsWith(".P")) {
            val base = upper.removeSuffix(".P")
            if (binancePair.matches(base)) return perp(base, "$base perpetual", 0)
        } else if (binancePair.matches(upper)) {
            return spot(upper, upper, 0)
        }
        return null
    }

    fun byMarket(): Map<MarketClass, List<Instrument>> = all.groupBy { it.market }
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
        // Pips are small numbers and are always worth a decimal; points are read as whole numbers.
        val s = if (isPips(inst)) "%.1f".format(v)
        else if (kotlin.math.abs(v) >= 10.0) "%.0f".format(v) else "%.1f".format(v)
        return "$s ${unit(inst)}"
    }

    /** A price at the symbol's own number of decimals ([ref] = the price it belongs to). */
    fun price(inst: Instrument?, value: Double, ref: Double = 0.0): String =
        "%.${digits(inst, if (ref > 0.0) ref else value)}f".format(value)
}
