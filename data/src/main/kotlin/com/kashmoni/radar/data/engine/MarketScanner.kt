package com.kashmoni.radar.data.engine

import com.kashmoni.radar.core.alert.AlertEvaluator
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.strategy.Availability
import com.kashmoni.radar.core.strategy.Candidate
import com.kashmoni.radar.core.strategy.ScanEngine
import com.kashmoni.radar.core.strategy.ScanResult
import com.kashmoni.radar.core.strategy.ScanRow
import com.kashmoni.radar.core.strategy.SeriesBag
import com.kashmoni.radar.core.strategy.StrategyDef
import com.kashmoni.radar.data.feed.MarketData

/**
 * The I/O half of SPEC §17. Fetches the candles one symbol's analysis needs and hands them to the
 * pure [ScanEngine] — so the Decide screen, the markets scanner and a strategy watch all read a
 * market exactly the same way.
 *
 * Request budget (the reason this class exists):
 *  - one load per symbol, never one per strategy;
 *  - each timeframe fetched once per load, even if several strategies ask for it;
 *  - the forming candle is dropped ([AlertEvaluator.closedBars]) so nothing is judged mid-bar;
 *  - anything that fails lands in [problems] / the scan's skip list instead of being guessed at.
 */
class MarketScanner(private val market: MarketData) {

    /** Chart-reading feed cost: allow a 60s-old candle rather than pester the feed. */
    private val cacheSec = 60L

    /** One symbol, every legal strategy — what the Decide screen shows. */
    suspend fun candidates(
        instrument: Instrument,
        strategies: List<StrategyDef> = ScanEngine.legalFor(instrument),
        bars: Int = ScanEngine.DEFAULT_BARS,
        problems: MutableList<String>? = null,
        progress: ((String) -> Unit)? = null,
    ): List<Candidate> {
        val bag = load(instrument, strategies, bars, problems, progress)
        return ScanEngine.evaluate(instrument, bag, strategies, bars)
    }

    /** "Is anything available on this market right now?" — also watched by [AlertEngine]. */
    suspend fun availability(
        instrument: Instrument,
        strategies: List<StrategyDef> = ScanEngine.legalFor(instrument),
        bars: Int = ScanEngine.DEFAULT_BARS,
        problems: MutableList<String>? = null,
        progress: ((String) -> Unit)? = null,
    ): Availability {
        val bag = load(instrument, strategies, bars, problems, progress)
        return ScanEngine.availability(instrument, bag, strategies, bars)
    }

    /**
     * Candles for [strategies] on one symbol: their own entry timeframes at full history, their
     * trend timeframes on a shorter one, and Bitcoin's 4h trend when the market needs it.
     */
    suspend fun load(
        instrument: Instrument,
        strategies: List<StrategyDef>,
        bars: Int = ScanEngine.DEFAULT_BARS,
        problems: MutableList<String>? = null,
        progress: ((String) -> Unit)? = null,
        extraTf: Int? = null,
    ): SeriesBag {
        val now = System.currentTimeMillis() / 1000
        val byTf = LinkedHashMap<Int, CandleSeries>()

        fun put(tf: Int, series: CandleSeries, wanted: Int) {
            val closed = AlertEvaluator.closedBars(series, now)
            if (closed.size >= 60) byTf[tf] = closed
            else problems?.add(
                "${instrument.symbol}: only ${closed.size} ${Timeframe.of(tf).label} candles " +
                    "(need 60 of $wanted)",
            )
        }

        for (tf in ScanEngine.entryTimeframes(strategies)) {
            progress?.invoke("${instrument.label} · ${Timeframe.of(tf).label}")
            fetch(instrument, tf, bars, problems)?.let { put(tf, it, bars) }
        }
        for (tf in ScanEngine.trendTimeframes(strategies) + listOfNotNull(extraTf)) {
            if (byTf.containsKey(tf)) continue
            val n = ScanEngine.trendBarsFor(strategies, tf, bars)
            fetch(instrument, tf, n, problems)?.let { put(tf, it, n) }
        }

        val isCrypto = instrument.market == MarketClass.CRYPTO_SPOT || instrument.market == MarketClass.CRYPTO_FUT
        val btc = if (isCrypto && instrument.feedSymbol != "BTCUSDT") {
            Instruments.resolve("BTCUSDT")?.let { b ->
                fetch(b, 240, ScanEngine.TREND_BARS, null)?.let { AlertEvaluator.closedBars(it, now) }
            }
        } else null

        val price = byTf.values.maxByOrNull { it.candles.lastOrNull()?.timeSec ?: 0L }
            ?.candles?.lastOrNull()?.close
        return SeriesBag(byTf, btc, price, now)
    }

    /**
     * One strategy × many markets (SPEC §17.1). Sequential and skippable: a market that fails is
     * recorded with its reason and never appears as a row of zeros.
     */
    suspend fun scan(
        strategy: StrategyDef,
        instruments: List<Instrument>,
        bars: Int = ScanEngine.DEFAULT_BARS,
        cap: Int = ScanEngine.MARKET_CAP,
        progress: ((String) -> Unit)? = null,
        stopped: () -> Boolean = { false },
    ): ScanResult {
        val list = instruments.take(ScanEngine.cap(cap))
        val rows = ArrayList<ScanRow>()
        val skipped = ArrayList<String>()
        var done = 0
        for (inst in list) {
            if (stopped()) {
                skipped += "stopped after $done of ${list.size} markets"
                break
            }
            done++
            progress?.invoke("$done/${list.size} · ${inst.label}")
            val problems = ArrayList<String>()
            val bag = try {
                load(inst, listOf(strategy), bars, problems)
            } catch (e: Exception) {
                problems += "${inst.symbol}: ${e.message ?: e.javaClass.simpleName}"
                SeriesBag(emptyMap())
            }
            val row = ScanEngine.row(strategy, inst, bag, bars)
            if (row != null) rows += row
            else skipped += problems.firstOrNull()
                ?: "${inst.symbol}: no usable ${strategy.entryTf.first().label} history"
        }
        return ScanResult(strategy, bars, rows, skipped, System.currentTimeMillis() / 1000)
    }

    private suspend fun fetch(
        instrument: Instrument,
        tf: Int,
        limit: Int,
        problems: MutableList<String>?,
    ): CandleSeries? = try {
        market.candles(instrument, tf, limit = limit, maxAgeSec = cacheSec)
    } catch (e: Exception) {
        problems?.add("${instrument.symbol} ${Timeframe.of(tf).label}: ${e.message ?: e.javaClass.simpleName}")
        null
    }
}
