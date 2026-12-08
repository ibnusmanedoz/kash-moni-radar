package com.kashmoni.radar.core.alert

import kotlinx.serialization.Serializable

/**
 * What a strategy watch has to see before it speaks up (SPEC §17.2).
 *
 * A watch is not a chart condition. It asks the very same engine the Decide screen uses whether a
 * strategy has climbed over the evidence bar ([com.kashmoni.radar.core.strategy.Ranker.MIN_TRADES]
 * trades and a positive expectancy after costs) — and, optionally, whether the market is set up for
 * it right now. That is the honest answer to "this market has nothing yet": instead of watching a
 * price, you watch for evidence to appear.
 */
@Serializable
enum class WatchLevel(val label: String, val short: String) {
    /** Enough evidence AND the market is set up for it now — the same bar Decide calls a pick. */
    FIT_NOW("Fits the market right now", "fits now"),

    /** Enough evidence, whatever the market is doing — earlier, and noisier. */
    VALIDATED("Has enough evidence", "validated");

    val detail: String
        get() = when (this) {
            FIT_NOW -> "Speaks only when a strategy has enough evidence and this market is set up for it — the same thing the Decide screen offers as a pick. Rarest, most useful."
            VALIDATED -> "Speaks as soon as a strategy has enough trades and a positive expectancy on this market, even when the moment isn't right. Earlier, but noisier."
        }
}

/**
 * "Tell me when a set-up appears on this market." Attached to [AlertRule.watch] instead of
 * [AlertRule.conditions]: the background engine then re-runs the strategies of that market on every
 * close of the rule's timeframe instead of testing chart conditions.
 *
 * Cost note (SPEC §17.2): one check loads that market's strategy candles once, so keep watches to
 * the handful of markets you actually trade.
 */
@Serializable
data class StrategyWatch(
    /** One strategy id, or null = any strategy that applies to this market. */
    val strategyId: String? = null,
    val level: WatchLevel = WatchLevel.FIT_NOW,
    /** Bars of history the evidence check uses. */
    val bars: Int = 1000,
) {
    val anyStrategy: Boolean get() = strategyId == null
}
