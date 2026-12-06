package com.kashmoni.radar.data

import com.kashmoni.radar.core.model.Candle
import kotlin.math.round

/**
 * Where bars come from. Real implementations (Binance spot/futures, a forex + metals provider,
 * Deriv synthetics) arrive in M3; they all satisfy this one interface so the alert engine and the
 * backtester never care which market a symbol belongs to.
 *
 * No implementation ever needs an API key or a trading permission — public market data only.
 */
interface CandleFeed {
    val id: String

    /** Newest-last bars for [symbol], up to [limit] of them, on [timeframeMinutes]. */
    suspend fun fetch(symbol: String, timeframeMinutes: Int, limit: Int): List<Candle>
}

/** A feed that is declared but not wired up yet. */
class UnavailableFeed(override val id: String, private val reason: String) : CandleFeed {
    override suspend fun fetch(symbol: String, timeframeMinutes: Int, limit: Int): List<Candle> =
        throw UnsupportedOperationException("Feed '$id' is not wired up yet: $reason")
}

/**
 * The deterministic sample tape used to prove the indicator pipeline end to end before any
 * network code exists. Same LCG + same seed as tools/gen_reference_values.py, so the numbers the
 * app prints match the reference values asserted by core's Mt5ParityTest.
 */
object SampleTape {

    private const val SEED = 20261206L
    private const val BARS = 40
    private const val MOD = 2147483648.0

    fun candles(timeframeMinutes: Int = 5): List<Candle> {
        var state = SEED
        var price = 100.0
        val out = ArrayList<Candle>(BARS)
        repeat(BARS) { i ->
            state = (1103515245L * state + 12345L) % MOD.toLong()
            price = round4(price * (1.0 + (state / MOD - 0.5) * 0.02))
            val open = price
            state = (1103515245L * state + 12345L) % MOD.toLong()
            val high = round4(price + 0.15 + state / MOD * 0.4)
            state = (1103515245L * state + 12345L) % MOD.toLong()
            val low = round4(price - 0.15 - state / MOD * 0.4)
            out += Candle(
                timeSec = 1_760_000_000L + i * timeframeMinutes * 60L,
                open = open,
                high = high,
                low = low,
                close = price,
                volume = 1_000.0 + i * 17.0,
            )
        }
        return out
    }

    private fun round4(v: Double): Double = round(v * 10_000.0) / 10_000.0
}
