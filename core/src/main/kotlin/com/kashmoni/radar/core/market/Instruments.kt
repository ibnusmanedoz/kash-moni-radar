package com.kashmoni.radar.core.market

import kotlin.math.pow

/** Market classes from SPEC §4. They decide which feed a symbol uses and which directions are legal. */
enum class MarketClass(val label: String, val shortAllowed: Boolean) {
    CRYPTO_SPOT("Crypto spot", shortAllowed = false),
    CRYPTO_FUT("Crypto futures", shortAllowed = true),
    FOREX("Forex", shortAllowed = true),
    METALS("Metals", shortAllowed = true),
    SYNTHETICS("Deriv synthetics", shortAllowed = true),
    INDICES("Stock indices", shortAllowed = true),
}

/** Where the candles come from. All public market data — no keys, no accounts. */
enum class FeedId { BINANCE_SPOT, BINANCE_FUTURES, BYBIT, DERIV }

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
    /** Stock indices only: the currency the index is quoted in (GER40 = EUR, UK100 = GBP...). */
    val quoteCcy: String? = null,
)

/** Supported timeframes, in minutes. Every one of them is served by both Binance and Deriv. */
enum class Timeframe(val minutes: Int, val label: String) {
    M1(1, "1m"), M3(3, "3m"), M5(5, "5m"), M15(15, "15m"), M30(30, "30m"),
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

    /**
     * v2.2 — a metal quoted as a USDT perpetual on Bybit (XAUUSDT, XAGUSDT, XAUTUSDT). Same
     * instrument as [metal] to the trader, but it comes from the exchange feed and trades around the
     * clock, weekends included — no Deriv connection needed.
     */
    private fun metalPerp(base: String, label: String, digits: Int = 2) =
        Instrument("$base.P", label, MarketClass.METALS, FeedId.BYBIT, base, digits)

    private fun synth(sym: String, label: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.SYNTHETICS, FeedId.DERIV, sym, digits)

    private fun index(sym: String, label: String, derivCode: String, ccy: String, digits: Int = 2) =
        Instrument(sym, label, MarketClass.INDICES, FeedId.DERIV, derivCode, digits, quoteCcy = ccy)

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

        // ---- v1.11.0 additions (declared after the originals so existing scans keep their order)
        spot("ADAUSDT", "Cardano", 4),
        spot("AVAXUSDT", "Avalanche"),
        spot("LINKUSDT", "Chainlink", 3),
        spot("LTCUSDT", "Litecoin"),
        spot("TONUSDT", "Toncoin", 3),
        spot("SUIUSDT", "Sui", 4),
        spot("TRXUSDT", "Tron", 5),
        spot("DOTUSDT", "Polkadot", 3),
        perp("BNBUSDT", "BNB perpetual"),
        perp("XRPUSDT", "XRP perpetual", 4),
        perp("DOGEUSDT", "Dogecoin perpetual", 5),
        perp("ADAUSDT", "Cardano perpetual", 4),
        perp("AVAXUSDT", "Avalanche perpetual"),
        perp("LINKUSDT", "Chainlink perpetual", 3),
        perp("SUIUSDT", "Sui perpetual", 4),
        fx("EURGBP", "Euro / Pound"),
        fx("EURAUD", "Euro / Aussie"),
        fx("EURCAD", "Euro / Loonie"),
        fx("EURCHF", "Euro / Franc"),
        fx("EURNZD", "Euro / Kiwi"),
        fx("GBPAUD", "Pound / Aussie"),
        fx("GBPCAD", "Pound / Loonie"),
        fx("GBPCHF", "Pound / Franc"),
        fx("GBPNZD", "Pound / Kiwi"),
        fx("AUDJPY", "Aussie / Yen"),
        fx("AUDCAD", "Aussie / Loonie"),
        fx("AUDCHF", "Aussie / Franc"),
        fx("AUDNZD", "Aussie / Kiwi"),
        fx("CADJPY", "Loonie / Yen"),
        fx("CHFJPY", "Franc / Yen"),
        fx("NZDJPY", "Kiwi / Yen"),
        metal("XPTUSD", "Platinum", 2),
        metal("XPDUSD", "Palladium", 2),
        index("US30", "Wall Street 30 (Dow)", "OTC_DJI", "USD"),
        index("US100", "US Tech 100 (Nasdaq)", "OTC_NDX", "USD"),
        index("US500", "US 500 (S&P)", "OTC_SPC", "USD"),
        index("GER40", "Germany 40 (DAX)", "OTC_GDAXI", "EUR"),
        index("UK100", "UK 100 (FTSE)", "OTC_FTSE", "GBP"),
        index("FRA40", "France 40 (CAC)", "OTC_FCHI", "EUR"),
        index("EU50", "Euro 50", "OTC_SX5E", "EUR"),
        index("JP225", "Japan 225 (Nikkei)", "OTC_N225", "JPY"),
        index("AUS200", "Australia 200", "OTC_AS51", "AUD"),
        index("HK50", "Hong Kong 50", "OTC_HSI", "HKD"),
        synth("1HZ15V", "Volatility 15 (1s)"),
        synth("1HZ30V", "Volatility 30 (1s)"),
        synth("1HZ90V", "Volatility 90 (1s)"),
        synth("1HZ150V", "Volatility 150 (1s)"),
        synth("1HZ250V", "Volatility 250 (1s)"),
        synth("JD10", "Jump 10"),
        synth("JD25", "Jump 25"),
        synth("JD50", "Jump 50"),
        synth("JD75", "Jump 75"),
        synth("JD100", "Jump 100"),
        // v2.5.1: the 150-tick pair completes the spike family (150 / 300 / 500 / 600 / 900 / 1000).
        // Deriv's new Crash Boom Flip indices are MT5/cTrader-only — they are not on the data feed —
        // so these are the closest thing Radar can actually watch. See tools/deriv_probe.py.
        synth("BOOM150N", "Boom 150"),
        synth("CRASH150N", "Crash 150"),
        synth("BOOM300N", "Boom 300"),
        synth("CRASH300N", "Crash 300"),
        synth("BOOM600", "Boom 600"),
        synth("CRASH600", "Crash 600"),
        synth("BOOM900", "Boom 900"),
        synth("CRASH900", "Crash 900"),
        synth("stpRNG2", "Step Index 200", 1),
        synth("stpRNG3", "Step Index 300", 1),
        synth("stpRNG4", "Step Index 400", 1),
        synth("stpRNG5", "Step Index 500", 1),

        // ---- v2.2 (Dec 2026): the "trend basket". These are the markets the 4h Donchian edge was
        // measured on — 4h Donchian 55 + EMA200, 1.5xATR stop, 5R target, ~27-day time-out. The
        // gold/silver entries are Bybit USDT perps, so they trade around the clock (weekends too)
        // and do not depend on the Deriv feed.
        metalPerp("XAUUSDT", "Gold (Bybit perp)"),
        metalPerp("XAGUSDT", "Silver (Bybit perp)", 3),
        metalPerp("XAUTUSDT", "Tether Gold (Bybit perp)"),
        perp("DOTUSDT", "Polkadot perpetual", 3),
        perp("LTCUSDT", "Litecoin perpetual"),
        perp("ATOMUSDT", "Cosmos perpetual", 3),
        perp("NEARUSDT", "NEAR perpetual", 4),
        perp("AAVEUSDT", "Aave perpetual"),
        perp("ENAUSDT", "Ethena perpetual", 4),
        perp("ALGOUSDT", "Algorand perpetual", 4),
        perp("UMAUSDT", "UMA perpetual", 3),
        perp("STRKUSDT", "Starknet perpetual", 4),
        perp("HYPEUSDT", "Hyperliquid perpetual", 3),
        perp("ZECUSDT", "Zcash perpetual"),
        perp("1000PEPEUSDT", "PEPE (1000) perpetual", 5),
        perp("WOOUSDT", "WOO perpetual", 5),
    )

    /**
     * v2.2 — the trend basket in one list: 23 crypto perpetuals + 3 Bybit metal perps (26 markets).
     * The watchlist dialog fills itself with these in one tap; nothing is scanned or alerted on
     * until the user turns it on.
     */
    val trendBasket: List<String> = listOf(
        "BTCUSDT.P", "ETHUSDT.P", "SOLUSDT.P", "BNBUSDT.P", "XRPUSDT.P", "ADAUSDT.P",
        "DOGEUSDT.P", "LINKUSDT.P", "AVAXUSDT.P", "DOTUSDT.P", "LTCUSDT.P", "ATOMUSDT.P",
        "NEARUSDT.P", "SUIUSDT.P", "AAVEUSDT.P", "ENAUSDT.P", "ALGOUSDT.P", "UMAUSDT.P",
        "STRKUSDT.P", "HYPEUSDT.P", "ZECUSDT.P", "1000PEPEUSDT.P", "WOOUSDT.P",
        "XAUUSDT.P", "XAGUSDT.P", "XAUTUSDT.P",
    )

    /**
     * Deriv's own list of live symbols, fetched by the app at start ([setDerivActive]). A Deriv
     * market that isn't on it (a code Deriv doesn't serve, or retired one) is hidden from lists and
     * scans instead of showing an empty chart. null = not fetched yet / offline: show everything.
     */
    @Volatile
    private var derivActive: Set<String>? = null

    fun setDerivActive(symbols: Set<String>?) {
        derivActive = symbols?.takeIf { it.isNotEmpty() }
    }

    fun isListed(i: Instrument): Boolean {
        val active = derivActive ?: return true
        return i.feed != FeedId.DERIV || i.feedSymbol in active
    }

    /** What lists and scans should offer: [all] minus the Deriv codes Deriv says aren't live. */
    fun listed(): List<Instrument> = all.filter { isListed(it) }

    private val bySymbol = all.associateBy { it.symbol }
    private val binancePair = Regex("^[A-Z0-9]{2,15}(USDT|USDC|FDUSD|BTC|ETH)$")

    /**
     * v2.3.1 — the exchange's own symbol also answers for the metals: they are quoted as USDT
     * perpetuals on Bybit (feed symbol XAUUSDT, XAGUSDT, XAUTUSDT) while the catalogue keeps the
     * ".P" suffix so the market class stays clear. Typing either spelling works, e.g. in the candles
     * endpoint or a hand-typed watchlist row. Only Bybit-feed instruments are aliased, so a plain
     * crypto pair still means spot, exactly as it always has.
     */
    private val byExchangeSymbol: Map<String, Instrument> =
        all.filter { it.feed == FeedId.BYBIT }.associate { it.feedSymbol.uppercase() to it }

    /**
     * Catalog lookup, plus any other Binance pair typed by the user:
     * "PEPEUSDT" → spot, "PEPEUSDT.P" → perpetual futures.
     */
    fun resolve(symbol: String): Instrument? {
        val s = symbol.trim()
        bySymbol[s]?.let { return it }
        val upper = s.uppercase()
        bySymbol[upper]?.let { return it }
        byExchangeSymbol[upper]?.let { return it }
        if (upper.endsWith(".P")) {
            val base = upper.removeSuffix(".P")
            if (binancePair.matches(base)) return perp(base, "$base perpetual", 0)
        } else if (binancePair.matches(upper)) {
            return spot(upper, upper, 0)
        }
        return null
    }

    fun byMarket(): Map<MarketClass, List<Instrument>> = listed().groupBy { it.market }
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
        if (inst?.market == MarketClass.INDICES) 1.0          // index traders count whole index points
        else 10.0.pow(-digits(inst, price).toDouble())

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
