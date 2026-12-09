package com.kashmoni.radar.core.plan

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.model.CandleSeries
import kotlin.math.abs

/**
 * Works out a trade before YOU place it (the app never places orders): stop, target, position size
 * from your risk %, and the "it already ran — don't chase" check.
 */
object TradePlan {

    data class Input(
        val symbol: String,
        val market: MarketClass,
        val buy: Boolean,
        val entry: Double,
        val stop: Double,
        val targetR: Double,
        val balance: Double,
        val riskPct: Double,
        /** Price when the alert/signal fired; null for a manual trade. */
        val signalPrice: Double? = null,
        /** How many R the price may run past the signal before it's a chase. */
        val chaseR: Double = 0.5,
        /** For crosses (EURJPY…): value of 1 unit of the quote currency in USD. Null = unknown. */
        val quoteToUsd: Double? = null,
    )

    data class Plan(
        val ok: Boolean,
        val error: String? = null,
        val stop: Double = 0.0,
        val target: Double = 0.0,
        val riskMoney: Double = 0.0,
        /** Coins, ounces, base-currency units or index units. */
        val units: Double = 0.0,
        val unitName: String = "",
        val lots: Double? = null,
        val notional: Double = 0.0,
        val movedR: Double? = null,
        val chasing: Boolean = false,
        val notes: List<String> = emptyList(),
    )

    /** Stop beyond the last [lookback] bars' extreme plus a small ATR buffer. */
    fun swingStop(s: CandleSeries, buy: Boolean, atr: Double, lookback: Int = 10, buffer: Double = 0.2): Double? {
        if (s.size < 2) return null
        val from = maxOf(0, s.size - lookback)
        return if (buy) (from until s.size).minOf { s.lows[it] } - buffer * atr
        else (from until s.size).maxOf { s.highs[it] } + buffer * atr
    }

    fun atrStop(entry: Double, atr: Double, mult: Double, buy: Boolean): Double = if (buy) entry - mult * atr else entry + mult * atr

    fun compute(i: Input): Plan {
        if (!i.buy && !i.market.shortAllowed) return Plan(false, "Spot crypto can only be bought. Use the perpetual (.P) to sell short.")
        if (!(i.entry > 0)) return Plan(false, "No entry price yet.")
        if (!(i.stop > 0)) return Plan(false, "Set a stop loss.")
        if (i.buy && i.stop >= i.entry) return Plan(false, "For a buy the stop must be below the entry.")
        if (!i.buy && i.stop <= i.entry) return Plan(false, "For a sell the stop must be above the entry.")
        val dist = abs(i.entry - i.stop)
        if (dist / i.entry < 0.00005) return Plan(false, "Stop is too close to the entry to size a trade.")
        val target = if (i.buy) i.entry + i.targetR * dist else i.entry - i.targetR * dist
        if (target <= 0) return Plan(false, "Target would be below zero — use a closer stop or a smaller R.")
        if (!(i.balance > 0)) return Plan(false, "Enter your account balance.")
        val risk = i.balance * i.riskPct / 100.0
        val notes = ArrayList<String>()

        // Money lost per unit if the stop is hit, in USD.
        var unitName: String
        var lotSize: Double? = null
        val lossPerUnitUsd: Double
        when (i.market) {
            MarketClass.FOREX -> {
                val base = i.symbol.take(3)
                val quote = i.symbol.drop(3).take(3)
                unitName = "$base units"
                lotSize = 100_000.0
                lossPerUnitUsd = when {
                    quote == "USD" -> dist
                    base == "USD" -> dist / i.entry
                    i.quoteToUsd != null -> dist * i.quoteToUsd
                    else -> {
                        notes += "Couldn't get the $quote→USD rate; size is approximate."
                        dist / i.entry
                    }
                }
            }
            MarketClass.METALS -> {
                unitName = "oz"
                lotSize = if (i.symbol.startsWith("XAG")) 5_000.0 else 100.0
                lossPerUnitUsd = dist
            }
            MarketClass.INDICES -> {
                // CFD on an index: 1 lot = 1 x the index per point on most MT5 brokers (Deriv included).
                unitName = "contracts"
                lotSize = 1.0
                val ccy = Instruments.resolve(i.symbol)?.quoteCcy ?: "USD"
                lossPerUnitUsd = if (ccy == "USD") dist else if (i.quoteToUsd != null) dist * i.quoteToUsd else {
                    notes += "This index is quoted in $ccy; size assumes 1 $ccy = 1 USD, so treat it as approximate."
                    dist
                }
                notes += "Index CFDs: check your broker's contract size and minimum lot for ${i.symbol}."
            }
            MarketClass.SYNTHETICS -> {
                unitName = "units"
                lotSize = 1.0
                lossPerUnitUsd = dist
                notes += "Deriv synthetics: 1 lot = 1 unit on MT5; check the minimum lot for this index."
            }
            MarketClass.CRYPTO_SPOT, MarketClass.CRYPTO_FUT -> {
                unitName = i.symbol.removeSuffix(".P").removeSuffix("USDT").removeSuffix("USDC")
                lossPerUnitUsd = dist
            }
        }
        val units = risk / lossPerUnitUsd
        val notional = units * i.entry
        val lots = lotSize?.let { units / it }
        if (i.market == MarketClass.CRYPTO_SPOT && units * i.entry > i.balance) {
            notes += "This needs more than your balance — the stop is very tight. Widen it or risk less."
        }
        if (i.market == MarketClass.CRYPTO_FUT) {
            notes += "Leverage only changes the margin you post, not this risk. Keep the size, not more."
        }
        if (lots != null && lots < 0.01 && i.market != MarketClass.SYNTHETICS) {
            notes += "Below 0.01 lot — most brokers can't open a trade this small. Your risk is too small for this stop."
        }

        var moved: Double? = null
        var chasing = false
        val sig = i.signalPrice
        if (sig != null && sig > 0) {
            val sigDist = abs(sig - i.stop)
            if (sigDist > 0) {
                moved = (if (i.buy) i.entry - sig else sig - i.entry) / sigDist
                if (moved > i.chaseR) {
                    chasing = true
                    notes.add(0, "Price already ran %.1fR toward the target since the signal. Skip it — don't chase.".format(java.util.Locale.US, moved))
                }
            }
        }
        return Plan(
            ok = true, stop = i.stop, target = target, riskMoney = risk, units = units, unitName = unitName,
            lots = lots, notional = notional,
            movedR = moved, chasing = chasing, notes = notes,
        )
    }
}
