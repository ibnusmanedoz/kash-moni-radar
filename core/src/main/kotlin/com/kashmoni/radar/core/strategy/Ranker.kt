package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.MarketClass

/** One ranked (strategy, direction) pair as shown on the Decide screen. */
data class Candidate(
    val strategy: StrategyDef,
    val direction: Direction,
    /** 0–100. */
    val score: Int,
    val whyNow: List<String>,
    val whyNot: List<String>,
    val backtest: Backtester.Result?,
    val state: MarketState,
    /** How much evidence stands behind the backtest — see [Evidence]. */
    val evidence: Evidence = Evidence.UNKNOWN,
) {
    /** Only VALIDATED setups are offered as recommendations (SPEC §8). */
    val recommended: Boolean get() = evidence == Evidence.VALIDATED
}

/**
 * Whether the per-symbol backtest is strong enough to recommend the setup at all (SPEC §8). Ranking
 * alone is not a recommendation: a strategy can top a small sample by luck, so it has to clear a
 * trade-count and a positive-expectancy bar before the app puts it in front of you.
 */
enum class Evidence(val label: String) {
    /** ≥ [Ranker.MIN_TRADES] trades and positive expectancy after costs. */
    VALIDATED("validated"),

    /** Too few trades to say anything. */
    THIN("too few trades"),

    /** Enough trades, but the edge is not positive after costs. */
    NEGATIVE("negative expectancy"),

    /** No backtest available (offline / no data). */
    UNKNOWN("no backtest"),
}

/**
 * SPEC §8 ranking. Weights (normalised over the parts that are available):
 * market 0.20 · likes 0.30 · avoids-clear 0.25 · backtest edge 0.35 · timeframe match 0.10.
 * Plus the meta-rules: direction legality, session guard (hide), BTC-down guard (−0.25 for spot longs).
 */
object Ranker {

    const val NO_EDGE_BELOW = 45

    /** Trades needed on this symbol before a setup may be recommended at all (SPEC §8). */
    const val MIN_TRADES = 20

    private const val W_MARKET = 0.20
    private const val W_LIKES = 0.30
    private const val W_AVOIDS = 0.25
    private const val W_BACKTEST = 0.35
    private const val W_TF = 0.10

    /** Can this strategy be offered for this symbol and direction at all? */
    fun isLegal(s: StrategyDef, instrument: Instrument, direction: Direction, state: MarketState?): Boolean {
        if (!s.available) return false
        if (instrument.market !in s.markets) return false
        if (s.symbols != null && instrument.symbol !in s.symbols) return false
        if (direction == Direction.SHORT && !instrument.market.shortAllowed) return false
        if (state != null && state.session in s.hiddenIn) return false
        return true
    }

    /** Backtest expectancy (in R) mapped to 0..1; too few trades can't earn a high mark. */
    fun edgeScore(bt: Backtester.Result): Double {
        val base = ((bt.expectancyR + 0.5) / 1.0).coerceIn(0.0, 1.0)
        return when {
            bt.trades == 0 -> 0.2
            bt.trades < 5 -> minOf(base, 0.4)
            else -> base
        }
    }

    fun score(
        s: StrategyDef,
        instrument: Instrument,
        direction: Direction,
        state: MarketState,
        backtest: Backtester.Result?,
    ): Candidate? {
        if (!isLegal(s, instrument, direction, state)) return null
        val tags = state.tags
        val likes = s.likesFor(direction)
        val avoids = s.avoidsFor(direction)
        val likeHits = likes.filter { it in tags }
        val avoidHits = avoids.filter { it in tags }

        var sum = W_MARKET * 1.0 + W_TF * 1.0
        var weights = W_MARKET + W_TF
        sum += W_LIKES * (likeHits.size.toDouble() / maxOf(1, likes.size)); weights += W_LIKES
        sum += W_AVOIDS * (1.0 - avoidHits.size.toDouble() / maxOf(1, avoids.size)); weights += W_AVOIDS
        if (backtest != null) {
            sum += W_BACKTEST * edgeScore(backtest)
            weights += W_BACKTEST
        }
        var value = sum / weights

        val whyNot = ArrayList<String>()
        avoidHits.forEach { whyNot += "avoids ${pretty(it)}" }
        if (instrument.market == MarketClass.CRYPTO_SPOT && direction == Direction.LONG && "btc_down" in tags) {
            value -= 0.25
            whyNot += "BTC 4h down — spot longs risky"
        }
        if (backtest != null && backtest.trades >= 5 && backtest.expectancyR > 0 && backtest.recentTrades >= 3 && backtest.recentExpectancyR <= 0) {
            value -= 0.10
            whyNot += "fading lately: %.2fR per trade in the recent third".format(backtest.recentExpectancyR)
        }
        if (backtest == null) whyNot += "no backtest (offline)"
        else if (backtest.trades in 1..4) whyNot += "only ${backtest.trades} trades in the test"
        else if (backtest.trades == 0) whyNot += "no trades in the test"
        else if (backtest.expectancyR <= 0) whyNot += "expectancy %.2fR on this symbol".format(backtest.expectancyR)

        // Ranking is not a recommendation: a thin or negative sample must not become advice (SPEC §8).
        val evidence = when {
            backtest == null -> Evidence.UNKNOWN
            backtest.trades < MIN_TRADES -> Evidence.THIN
            backtest.expectancyR <= 0 -> Evidence.NEGATIVE
            else -> Evidence.VALIDATED
        }
        when (evidence) {
            Evidence.THIN -> whyNot += "only ${backtest!!.trades} trades — needs $MIN_TRADES+ to recommend"
            Evidence.NEGATIVE -> whyNot += "not positive after costs — not recommended"
            Evidence.UNKNOWN -> if (whyNot.none { it.startsWith("no backtest") }) whyNot += "no evidence — not recommended"
            Evidence.VALIDATED -> Unit
        }
        if (state.trend == TrendTag.UNKNOWN) whyNot += "trend can't be read — data problem"
        if (!state.reliable) whyNot += "incomplete data (${state.missing.joinToString(", ")})"

        val whyNow = likeHits.map { pretty(it) }.toMutableList()
        if (backtest != null && backtest.trades >= 5 && backtest.expectancyR > 0) {
            whyNow += "+%.2fR per trade in test (after costs)".format(backtest.expectancyR)
            if (backtest.recentTrades >= 3 && backtest.recentExpectancyR > 0) whyNow += "still working lately"
        }
        if (backtest?.signalNow == true) whyNow.add(0, "SIGNAL ON LAST BAR")

        return Candidate(
            strategy = s,
            direction = direction,
            score = (value.coerceIn(0.0, 1.0) * 100).toInt(),
            whyNow = whyNow,
            whyNot = whyNot,
            backtest = backtest,
            state = state,
            evidence = evidence,
        )
    }

    fun rank(candidates: List<Candidate>): List<Candidate> =
        candidates.sortedWith(compareByDescending<Candidate> { it.score }.thenByDescending { it.backtest?.expectancyR ?: -9.0 })

    fun pretty(tag: String): String = when (tag) {
        "trending_up" -> "trending up"
        "trending_down" -> "trending down"
        "trend_unknown" -> "trend unreadable"
        "ranging" -> "no trend"
        "strong_trend" -> "strong trend"
        "weak_trend" -> "weak trend"
        "early_trend" -> "early trend"
        "mature_trend" -> "mature trend"
        "compression" -> "squeeze (pre-breakout)"
        "erratic" -> "erratic volatility"
        "quiet" -> "quiet volatility"
        "normal" -> "normal volatility"
        "wild" -> "wild volatility"
        "htf_up" -> "higher TF up"
        "htf_down" -> "higher TF down"
        "htf_neutral" -> "higher TF flat"
        "btc_up" -> "BTC up"
        "btc_down" -> "BTC down"
        "btc_flat" -> "BTC flat"
        "ny" -> "New York"
        "london" -> "London"
        "asian" -> "Asian session"
        "late" -> "late session"
        else -> tag
    }
}
