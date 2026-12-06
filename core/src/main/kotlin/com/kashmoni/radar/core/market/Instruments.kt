package com.kashmoni.radar.core.market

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

    private fun spot(sym: String, label: String) =
        Instrument(sym, label, MarketClass.CRYPTO_SPOT, FeedId.BINANCE_SPOT, sym)

    private fun perp(base: String, label: String) =
        Instrument("$base.P", label, MarketClass.CRYPTO_FUT, FeedId.BINANCE_FUTURES, base)

    private fun fx(sym: String, label: String) =
        Instrument(sym, label, MarketClass.FOREX, FeedId.DERIV, "frx$sym")

    private fun metal(sym: String, label: String) =
        Instrument(sym, label, MarketClass.METALS, FeedId.DERIV, "frx$sym")

    private fun synth(sym: String, label: String) =
        Instrument(sym, label, MarketClass.SYNTHETICS, FeedId.DERIV, sym)

    val all: List<Instrument> = listOf(
        spot("BTCUSDT", "Bitcoin"),
        spot("ETHUSDT", "Ethereum"),
        spot("SOLUSDT", "Solana"),
        spot("BNBUSDT", "BNB"),
        spot("XRPUSDT", "XRP"),
        spot("DOGEUSDT", "Dogecoin"),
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
        metal("XAUUSD", "Gold"),
        metal("XAGUSD", "Silver"),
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
        synth("stpRNG", "Step Index"),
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
            if (binancePair.matches(base)) return perp(base, "$base perpetual")
        } else if (binancePair.matches(upper)) {
            return spot(upper, upper)
        }
        return null
    }

    fun byMarket(): Map<MarketClass, List<Instrument>> = all.groupBy { it.market }
}
