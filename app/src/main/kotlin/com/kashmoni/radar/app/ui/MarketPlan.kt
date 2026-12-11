package com.kashmoni.radar.app.ui

import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.core.market.Instrument
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.server.CandleWire
import com.kashmoni.radar.core.strategy.Candidate
import com.kashmoni.radar.core.strategy.MarketReader
import com.kashmoni.radar.core.strategy.MarketState
import com.kashmoni.radar.core.strategy.ScanEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v2.3 — the two things every market screen needs: the analysis behind "Decide" and the bars behind
 * "Chart". Both live here so the Chart tab, the Decide tab and the scanner are literally reading the
 * same candles and the same strategy rankings — a chart that disagreed with the card above it would
 * be worse than no chart.
 */

internal sealed interface DecideState {
    data object Idle : DecideState
    data class Loading(val step: String) : DecideState
    data class Done(
        val instrument: Instrument,
        val header: MarketState?,
        val headerTf: Timeframe,
        val ranked: List<Candidate>,
        val problems: List<String>,
        val at: Long,
    ) : DecideState
    data class Failed(val message: String) : DecideState
}

/**
 * One market, every legal strategy. The candles come from the shared
 * [com.kashmoni.radar.data.engine.MarketScanner] and the reading from
 * [ScanEngine] — the same code the markets scanner and the strategy watches use, so all three
 * charge the same trading costs and can never disagree about what "has evidence" means.
 */
internal suspend fun analyse(instrument: Instrument, progress: (String) -> Unit): DecideState {
    val legal = ScanEngine.legalFor(instrument)
    if (legal.isEmpty()) return DecideState.Failed("No strategy applies to ${instrument.symbol}.")

    val problems = ArrayList<String>()
    val bars = Radar.settings.value.backtestBars.coerceIn(500, 5000)
    val loaded = try {
        progress("Loading ${instrument.symbol} candles ($bars per timeframe)…")
        Radar.scanner.load(instrument, legal, bars, problems, progress)
    } catch (e: Exception) {
        return DecideState.Failed(e.message ?: e.javaClass.simpleName)
    }

    progress("Backtesting ${legal.size} strategies on ${instrument.symbol}…")
    val candidates = withContext(Dispatchers.Default) {
        ScanEngine.evaluate(instrument, loaded, legal, bars)
    }

    // Header: the market at 15m if we have it, otherwise the shortest entry timeframe we loaded.
    val headerTf = if (loaded[Timeframe.M15.minutes] != null) Timeframe.M15
    else Timeframe.of(loaded.byTf.keys.minOrNull() ?: Timeframe.M15.minutes)
    val header = loaded[headerTf.minutes]?.let { e ->
        MarketReader.read(e, loaded[Timeframe.H1.minutes] ?: loaded[Timeframe.H4.minutes], loaded.btc4h)
    }
    if (candidates.isEmpty() && problems.isNotEmpty()) return DecideState.Failed(problems.joinToString("\n"))
    return DecideState.Done(instrument, header, headerTf, candidates, problems, loaded.at)
}

/** v2.3 — bars for one market and timeframe, and where they came from. */
internal data class ChartBars(
    val symbol: String,
    val tfMin: Int,
    val series: CandleSeries,
    /** true = the Radar server served them (cached there), false = straight from the exchange. */
    val fromServer: Boolean,
    /** Server/exchange time the bars were fetched (Unix seconds). */
    val at: Long,
) {
    val candles get() = series.candles
}

/**
 * v2.3 — the chart's candles: the Radar server first (one cached download per market and timeframe,
 * shared with the scanner and the server alerts), the exchange feeds directly when the server is not
 * set up or not answering. Bars are closed and oldest-first; the caller decides what to draw.
 */
internal suspend fun chartBars(instrument: Instrument, tfMin: Int, bars: Int = 500): ChartBars {
    val label = CandleWire.label(tfMin)
    val fromServer = Radar.serverCandles(instrument.symbol, tfMin, bars)
    if (fromServer != null && fromServer.bars.size >= 50) {
        val candles = fromServer.bars.map { CandleWire.toCandle(it) }
        return ChartBars(instrument.symbol, tfMin, CandleSeries(instrument.symbol, tfMin, candles), true, fromServer.at)
    }
    val series = Radar.market.candles(instrument, tfMin, limit = bars).closedOnly()
    return ChartBars(instrument.symbol, tfMin, series, false, System.currentTimeMillis() / 1000)
}
