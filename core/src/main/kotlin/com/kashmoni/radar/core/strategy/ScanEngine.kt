package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.StrategyWatch
import com.kashmoni.radar.core.alert.WatchLevel
import com.kashmoni.radar.core.market.FeedId
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.CandleSeries

/**
 * The candles one symbol's analysis needs, keyed by timeframe in minutes, plus Bitcoin's 4h trend
 * for the crypto guards. The app fills this; [ScanEngine] only reads it, so everything here is
 * testable on a plain JVM with fixtures (SPEC §17).
 */
data class SeriesBag(
    val byTf: Map<Int, CandleSeries>,
    val btc4h: CandleSeries? = null,
    /** Last closed price of the symbol — used for the alert text, not for the maths. */
    val lastClose: Double? = null,
    /** When the bag was filled (epoch seconds). */
    val at: Long = 0,
) {
    operator fun get(minutes: Int): CandleSeries? = byTf[minutes]

    /** The strategy's entry chart with the higher-timeframe candles its rules read attached. */
    fun entryFor(s: StrategyDef): CandleSeries? {
        val tf = s.entryTf.first().minutes
        val entry = byTf[tf] ?: return null
        val wanted = (s.long + s.short).flatMap { it.higherTimeframes() }.filter { it > tf }.toSet()
        return entry.withHigher(wanted.mapNotNull { m -> byTf[m]?.let { m to it } }.toMap())
    }
}

/**
 * One market's answer inside a scan. Every headline number carries its sample size, because a scan
 * of many markets always produces a flattering winner (SPEC §17.1, anti-hype rule).
 */
data class ScanRow(
    val symbol: String,
    val label: String,
    val market: MarketClass,
    /** The better side on this market, per the ranking. */
    val direction: Direction,
    val bars: Int,
    val trades: Int,
    val wins: Int,
    val winRate: Double,
    val expectancyR: Double,
    val totalR: Double,
    /** null when there was no losing trade — an undefined ratio, never shown as ∞ or 99. */
    val profitFactor: Double?,
    val maxDrawdownR: Double,
    val evidence: Evidence,
    val score: Int,
    val signalOnLastBar: Boolean,
    /** Enough evidence AND the market is set up for it now. */
    val fitsNow: Boolean,
) {
    /** "Looks profitable": at least one closed trade and a positive expectancy after costs. */
    val positive: Boolean get() = trades > 0 && expectancyR > 0

    fun profitFactorText(): String = profitFactor?.let { "%.2f".format(it) } ?: "—*"
}

/**
 * The whole sweep: one strategy across many markets (SPEC §17.1).
 *
 * Honesty is built into the type: [ranked] never puts a thin sample above a solid one, and
 * [verdict] always says how many markets were tested and how many would look good by chance alone.
 */
data class ScanResult(
    val strategy: StrategyDef,
    val bars: Int,
    /** Every market that returned usable data. */
    val rows: List<ScanRow>,
    /** Markets left out, with the reason — never silently dropped. */
    val skipped: List<String>,
    val at: Long = 0,
) {
    val tested: Int get() = rows.size

    val profitable: Int get() = rows.count { it.positive }

    val validated: Int get() = rows.count { it.evidence == Evidence.VALIDATED }

    val fitNow: Int get() = rows.count { it.fitsNow }

    /** How many rows would look profitable if the edge were a coin flip. */
    val luckExpected: Double get() = rows.size / 2.0

    /**
     * Fits-now markets first, then validated samples by expectancy — and only then everything else,
     * ordered by sample size. A thin sample is never presented as a ranking: 4 trades at 1.8R is
     * noise, so it can't out-rank a 50-trade market just because its average is bigger.
     */
    val ranked: List<ScanRow>
        get() = rows.sortedWith(
            Comparator { a, b ->
                val g = group(a) - group(b)
                when {
                    g != 0 -> g
                    group(a) <= 1 -> -a.expectancyR.compareTo(b.expectancyR)
                    else -> -a.trades.compareTo(b.trades)
                }
            },
        )

    /** 0 = fits now, 1 = enough evidence, 2 = not proven. */
    private fun group(r: ScanRow): Int = when {
        r.fitsNow -> 0
        r.evidence == Evidence.VALIDATED -> 1
        else -> 2
    }

    /**
     * One honest sentence about the sweep. It deliberately never says "found the best market":
     * with N markets, something always looks good.
     */
    fun verdict(): String {
        if (rows.isEmpty()) {
            return "No market returned usable data for ${strategy.name} — nothing to compare."
        }
        val n = rows.size
        val luck = if (n % 2 == 0) "${n / 2}" else "%.1f".format(luckExpected)
        val shade = when {
            profitable < luckExpected - 0.5 ->
                "Fewer markets are positive than chance alone would give, so this is noise."
            profitable <= luckExpected + 0.5 ->
                "That is about what chance alone would give — no evidence of a real edge yet."
            profitable < n * 0.75 ->
                "More than chance alone, but not much more — weak at best."
            else ->
                "Well above chance. The top row is still the luckiest market of the sweep: treat it as a candidate, not a conclusion."
        }
        return "Tested $n markets · $profitable show a positive expectancy · $validated have enough " +
            "evidence (≥${Ranker.MIN_TRADES} trades). A coin flip would put about $luck of $n there. $shade"
    }
}

/**
 * "Is anything worth recommending on this market right now?" — the question behind both the Decide
 * screen's held-back note and a [StrategyWatch].
 */
data class Availability(
    val symbol: String,
    /** How many (strategy, direction) pairs were evaluated. */
    val tested: Int,
    /** Evidence gate passed (≥[Ranker.MIN_TRADES] trades, positive expectancy), best score first. */
    val validated: List<Candidate>,
    /** Validated AND set up for this market right now. */
    val fitNow: List<Candidate>,
    /** Best-scoring candidate whatever its evidence — what "nothing yet" is missing. */
    val best: Candidate?,
    val price: Double?,
    val at: Long = 0,
) {
    val anything: Boolean get() = validated.isNotEmpty()

    /** Reasons the market has nothing, in plain words. */
    fun whyNothing(): List<String> {
        if (anything) return emptyList()
        val out = ArrayList<String>()
        val thin = tested
        if (thin == 0) out += "no strategy could be read on this market"
        else out += "$thin strategy readings, none past the evidence bar"
        best?.let { c ->
            val t = c.backtest?.trades ?: 0
            out += when {
                t < Ranker.MIN_TRADES -> "closest was ${c.strategy.name}: only $t trades in the test"
                (c.backtest?.expectancyR ?: 0.0) <= 0.0 ->
                    "${c.strategy.name} traded enough but not at a profit here (%.2fR per trade)".format(c.backtest!!.expectancyR)
                else -> "${c.strategy.name} has the evidence but this isn't the moment"
            }
        }
        return out
    }

    /** The candidate that satisfies [watch] — null when the watch should stay quiet. */
    fun qualifies(watch: StrategyWatch): Candidate? {
        val pool = when (watch.level) {
            WatchLevel.FIT_NOW -> fitNow
            WatchLevel.VALIDATED -> validated
        }
        val id = watch.strategyId ?: return pool.firstOrNull()
        return pool.firstOrNull { it.strategy.id == id }
    }
}

/**
 * SPEC §17 — read every legal strategy on a market, and sweep ONE strategy across many markets.
 *
 * Pure and synchronous: the caller supplies the candles. That keeps the whole thing unit-testable
 * and makes the request budget the app's business (one load per market, skipped on error).
 */
object ScanEngine {

    /** Bars the evidence backtest uses by default. */
    const val DEFAULT_BARS = 1000

    /** Bars used for trend series (need far fewer than the entry series). */
    const val TREND_BARS = 300

    /** Default cap on markets in one sweep, so a scan can't turn into hundreds of requests. */
    const val MARKET_CAP = 40

    /** The user may move the cap between these two (Settings › Scan). */
    const val MARKET_CAP_MIN = 10
    const val MARKET_CAP_MAX = 100

    /** Clamps a stored/settings cap into the allowed range. */
    fun cap(value: Int): Int = value.coerceIn(MARKET_CAP_MIN, MARKET_CAP_MAX)

    /** Strategies that can legally be offered for this instrument, in any direction. */
    fun legalFor(instrument: Instrument): List<StrategyDef> =
        Strategies.active.filter { s -> Direction.entries.any { d -> Ranker.isLegal(s, instrument, d, null) } }

    /** The entry timeframes a scan of [strategies] on one symbol must fetch at full history. */
    fun entryTimeframes(strategies: List<StrategyDef>): Set<Int> =
        strategies.map { it.entryTf.first().minutes }.toSet()

    /** The trend timeframes the same strategies need (a shorter history is enough). */
    fun trendTimeframes(strategies: List<StrategyDef>): Set<Int> =
        strategies.map { it.trendTf.minutes }.toSet() +
            strategies.flatMap { s -> (s.long + s.short).flatMap { it.higherTimeframes() } }.toSet()

    /** v1.18 — trend candles needed so a backtest of [bars] entry candles has the trend for all of them. */
    fun trendBarsFor(strategies: List<StrategyDef>, trendTf: Int, bars: Int): Int {
        val entry = strategies.filter { s -> s.trendTf.minutes == trendTf || (s.long + s.short).any { trendTf in it.higherTimeframes() } }
            .map { it.entryTf.first().minutes }.minOrNull() ?: return TREND_BARS
        return maxOf(TREND_BARS, bars * entry / trendTf + 120).coerceAtMost(5000)
    }

    /**
     * One symbol, many strategies: read the market state, backtest every legal direction through the
     * same [Condition] code the alerts use, and rank — exactly what the Decide screen shows.
     * Strategies whose entry series is missing are skipped, not guessed at.
     */
    fun evaluate(
        instrument: Instrument,
        bag: SeriesBag,
        strategies: List<StrategyDef> = legalFor(instrument),
        bars: Int = DEFAULT_BARS,
    ): List<Candidate> {
        val out = ArrayList<Candidate>()
        for (s in strategies) {
            if (!Direction.entries.any { d -> Ranker.isLegal(s, instrument, d, null) }) continue
            val entry = bag.entryFor(s) ?: continue
            if (entry.size < 60) continue
            val trend = bag[s.trendTf.minutes]
            val state = MarketReader.read(entry, trend, bag.btc4h) ?: continue
            for (d in Direction.entries) {
                if (!Ranker.isLegal(s, instrument, d, state)) continue
                val bt = Backtester.run(entry, s.conditions(d), d, s.stopAtr, s.targetR, s.maxBars, Backtester.costPct(instrument))
                Ranker.score(s, instrument, d, state, bt)?.let { out += it }
            }
        }
        return Ranker.rank(out)
    }

    /** Everything a strategy watch needs to answer "is anything available here?" */
    fun availability(
        instrument: Instrument,
        bag: SeriesBag,
        strategies: List<StrategyDef>,
        bars: Int = DEFAULT_BARS,
    ): Availability {
        val candidates = evaluate(instrument, bag, strategies, bars)
        val validated = candidates.filter { it.evidence == Evidence.VALIDATED }.sortedByDescending { it.score }
        val fit = validated.filter { it.score >= Ranker.NO_EDGE_BELOW }
        return Availability(
            symbol = instrument.symbol,
            tested = candidates.size,
            validated = validated,
            fitNow = fit,
            best = candidates.firstOrNull(),
            price = bag.lastClose ?: candidates.firstOrNull()?.let { bag[it.strategy.entryTf.first().minutes]?.last()?.close },
            at = bag.at,
        )
    }

    /**
     * One market's row for a scan of [strategy]. Null when the market has no usable data for it
     * (the caller reports that market as skipped instead of showing a zero).
     */
    fun row(
        strategy: StrategyDef,
        instrument: Instrument,
        bag: SeriesBag,
        bars: Int = DEFAULT_BARS,
    ): ScanRow? {
        val tf = strategy.entryTf.first()
        val entry = bag.entryFor(strategy) ?: return null
        if (entry.size < 60) return null
        val state = MarketReader.read(entry, bag[strategy.trendTf.minutes], bag.btc4h) ?: return null
        if (!Direction.entries.any { Ranker.isLegal(strategy, instrument, it, state) }) return null

        var best: Candidate? = null
        for (d in Direction.entries) {
            if (!Ranker.isLegal(strategy, instrument, d, state)) continue
            val bt = Backtester.run(entry, strategy.conditions(d), d, strategy.stopAtr, strategy.targetR, strategy.maxBars, Backtester.costPct(instrument))
            val c = Ranker.score(strategy, instrument, d, state, bt) ?: continue
            if (best == null || c.score > best!!.score) best = c
        }
        val c = best ?: return null
        val bt = c.backtest ?: return null
        return ScanRow(
            symbol = instrument.symbol,
            label = instrument.label,
            market = instrument.market,
            direction = c.direction,
            bars = bt.bars,
            trades = bt.trades,
            wins = bt.wins,
            winRate = bt.winRate,
            expectancyR = bt.expectancyR,
            totalR = bt.totalR,
            profitFactor = if (bt.profitFactor >= 99.0) null else bt.profitFactor,
            maxDrawdownR = bt.maxDrawdownR,
            evidence = c.evidence,
            score = c.score,
            signalOnLastBar = bt.signalNow,
            fitsNow = c.recommended && c.score >= Ranker.NO_EDGE_BELOW,
        )
    }

    /** Wraps the rows a sweep produced into a [ScanResult]. */
    fun result(
        strategy: StrategyDef,
        rows: List<ScanRow>,
        skipped: List<String> = emptyList(),
        bars: Int = DEFAULT_BARS,
        at: Long = 0,
    ): ScanResult = ScanResult(strategy, bars, rows, skipped, at)

    /** The markets one sweep runs over: one market class, or everything, capped by [cap]. */
    fun scope(instruments: List<Instrument>, market: MarketClass? = null, cap: Int = MARKET_CAP): List<Instrument> =
        fairTake(instruments.filter { market == null || it.market == market }.distinctBy { it.symbol }, cap(cap))

    /**
     * Take [cap] markets in turn from each market class (crypto, forex, metals, ...), keeping the
     * declared order inside each class. A plain take(cap) let the biggest class crowd the others
     * out: with 20+ crypto pairs first in the list, a 40-market London scan never reached gold.
     */
    fun fairTake(instruments: List<Instrument>, cap: Int): List<Instrument> {
        if (instruments.size <= cap) return instruments
        val queues = instruments.groupBy { it.market }.values.map { ArrayDeque(it) }
        val picked = HashSet<String>()
        while (picked.size < cap && queues.any { it.isNotEmpty() }) {
            for (q in queues) {
                if (picked.size >= cap) break
                q.removeFirstOrNull()?.let { picked += it.symbol }
            }
        }
        return instruments.filter { it.symbol in picked }   // back in declared order
    }

    /**
     * S5 — does this market class actually trade during [session]? Forex and metals only trade in
     * London and New York; crypto and the synthetics run around the clock, so they are always in.
     * (The JPY/AUD/NZD crosses do trade in Tokyo, but the app has no Tokyo-session strategies, so
     * it says so plainly instead of pretending the session has fresh liquidity.)
     */
    fun tradesIn(market: MarketClass, session: Session): Boolean = when (market) {
        MarketClass.FOREX, MarketClass.METALS, MarketClass.INDICES -> session == Session.LONDON || session == Session.NY
        MarketClass.CRYPTO_SPOT, MarketClass.CRYPTO_FUT, MarketClass.SYNTHETICS -> true
    }

    /**
     * v2.2 — the same question for one instrument. A Bybit metal perp (gold/silver) is open around
     * the clock, weekends included, unlike the spot metal behind it.
     */
    fun tradesIn(inst: Instrument, session: Session): Boolean =
        if (inst.feed == FeedId.BYBIT) true else tradesIn(inst.market, session)

    /** S5 — only the markets that are actually open in [session], capped by [cap]. */
    fun sessionScope(instruments: List<Instrument>, session: Session, cap: Int = MARKET_CAP): List<Instrument> =
        fairTake(instruments.filter { tradesIn(it, session) }.distinctBy { it.symbol }, cap(cap))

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
}
