package com.kashmoni.radar.core.strategy

import com.kashmoni.radar.core.alert.Band
import com.kashmoni.radar.core.alert.Compare
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.ZoneType
import com.kashmoni.radar.core.alert.TrendZoneEntry
import com.kashmoni.radar.core.alert.TargetMode
import com.kashmoni.radar.core.alert.TrendMode
import com.kashmoni.radar.core.alert.EntryTrigger
import com.kashmoni.radar.core.alert.Cross
import com.kashmoni.radar.core.alert.MaKind
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.market.Timeframe

enum class Direction(val label: String) { LONG("Long"), SHORT("Short") }

/**
 * One of the 14 base strategies of SPEC §7 / spec/strategies.json, expressed as concrete entry
 * conditions so the SAME rules drive the backtest, the "signal now" check and the alert it pre-fills.
 *
 * Exits for the backtest: stop = [stopAtr] × ATR(14) from entry, target = [targetR] × that risk,
 * and a time-out after [maxBars] bars (closed at market).
 */
data class StrategyDef(
    val id: String,
    val name: String,
    val summary: String,
    val markets: Set<MarketClass>,
    val entryTf: List<Timeframe>,
    val trendTf: Timeframe,
    val likes: Set<String>,
    val avoids: Set<String>,
    val long: List<Condition>,
    val short: List<Condition>,
    val stopAtr: Double = 1.5,
    val targetR: Double = 2.0,
    val maxBars: Int = 48,
    /** Only these symbols (e.g. R_10/R_25 for the R-range scalp). Null = every symbol of [markets]. */
    val symbols: Set<String>? = null,
    /** Hidden while one of these sessions is running (SPEC session guard). */
    val hiddenIn: Set<Session> = emptySet(),
    /** False when the rules need data the app doesn't have. */
    val available: Boolean = true,
    val note: String? = null,
    /** Set when exits come from chart structure, not ATR multiples: shown instead of "stop N×ATR". */
    val exitText: String? = null,
    /**
     * v1.17 — replaced by the Trend + Zone + Entry family. Hidden from Strategies, Decide and Scan,
     * but still found by id so alerts and watches made with it keep working.
     */
    val retired: Boolean = false,
) {
    /** One line describing the exits, as every screen should show them. */
    val exitSummary: String
        get() = exitText ?: "stop ${"%.1f".format(stopAtr)}× ATR(14), target ${"%.1f".format(targetR)}R, time-out after $maxBars bars"

    fun conditions(direction: Direction): List<Condition> = if (direction == Direction.LONG) long else short

    /** Tags that make sense for this direction: a long never "likes" trending_down. */
    fun likesFor(direction: Direction): Set<String> = likes.filterNot {
        if (direction == Direction.LONG) it == "trending_down" || it == "htf_down"
        else it == "trending_up" || it == "htf_up"
    }.toSet()

    /** A trend strategy that likes "trending_down" for shorts must avoid it for longs (and vice versa). */
    fun avoidsFor(direction: Direction): Set<String> {
        val counter = if (direction == Direction.LONG) setOf("trending_down", "htf_down") else setOf("trending_up", "htf_up")
        return avoids + counter.filter { it in likes }
    }
}

object Strategies {

    private val ALL_MARKETS = MarketClass.entries.toSet()
    private val TREND = setOf("trending_up", "trending_down")
    private val HTF = setOf("htf_up", "htf_down")
    /** Real markets with long daily histories. Synthetics are random by design, so no slow trend there. */
    private val HTF_MARKETS = setOf(MarketClass.CRYPTO_SPOT, MarketClass.CRYPTO_FUT, MarketClass.FOREX, MarketClass.METALS, MarketClass.INDICES)

    private fun ema20over50(c: Compare) = Condition.MaCompare(20, 50, c)

    private val classic: List<StrategyDef> = listOf(
        StrategyDef(
            id = "pullback-ema", name = "Pullback EMA",
            summary = "Trend continuation after a pullback: EMA20 above EMA50, Stochastic turns up from oversold.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5, Timeframe.M15), trendTf = Timeframe.H1,
            likes = TREND + HTF + setOf("normal", "london", "ny"), avoids = setOf("ranging", "wild"),
            long = listOf(ema20over50(Compare.GREATER), Condition.StochCross(Cross.ABOVE, zone = 20.0)),
            short = listOf(ema20over50(Compare.LESS), Condition.StochCross(Cross.BELOW, zone = 20.0)),
        ),
        StrategyDef(
            id = "breakout-adx", name = "Breakout + ADX",
            summary = "Close breaks the 20-bar high/low while ADX shows a strong trend.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M15), trendTf = Timeframe.H1,
            likes = TREND + setOf("normal", "wild", "london", "ny"), avoids = setOf("ranging", "quiet", "asian"),
            long = listOf(Condition.RangeBreak(20, Cross.ABOVE), Condition.AdxCompare(25.0, Compare.GREATER)),
            short = listOf(Condition.RangeBreak(20, Cross.BELOW), Condition.AdxCompare(25.0, Compare.GREATER)),
        ),
        StrategyDef(
            id = "range-mean-revert", name = "Range Mean Revert",
            summary = "In a range (ADX < 20), buy the close back inside the lower Bollinger band, sell the upper.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5, Timeframe.M15), trendTf = Timeframe.H1,
            likes = setOf("ranging", "quiet", "normal", "asian", "late"), avoids = TREND + setOf("wild"),
            long = listOf(Condition.BollingerCross(Band.LOWER, Cross.ABOVE), Condition.AdxCompare(20.0, Compare.LESS)),
            short = listOf(Condition.BollingerCross(Band.UPPER, Cross.BELOW), Condition.AdxCompare(20.0, Compare.LESS)),
            stopAtr = 1.0, targetR = 1.5,
        ),
        StrategyDef(
            id = "stoch-trend-scalp", name = "Stochastic Trend Scalp",
            summary = "Fast scalp with the trend: EMA20 > EMA50, ADX > 20, %K crosses %D.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5, Timeframe.M1), trendTf = Timeframe.M15,
            likes = TREND + setOf("normal", "london", "ny"), avoids = setOf("ranging", "wild", "asian"),
            long = listOf(ema20over50(Compare.GREATER), Condition.AdxCompare(20.0, Compare.GREATER), Condition.StochCross(Cross.ABOVE)),
            short = listOf(ema20over50(Compare.LESS), Condition.AdxCompare(20.0, Compare.GREATER), Condition.StochCross(Cross.BELOW)),
            stopAtr = 1.0, targetR = 1.5, maxBars = 30,
        ),
        StrategyDef(
            id = "london-breakout", name = "London Open Breakout",
            summary = "During London, a 5m close beyond the last hour's range.",
            markets = setOf(MarketClass.FOREX, MarketClass.METALS, MarketClass.SYNTHETICS, MarketClass.CRYPTO_FUT, MarketClass.INDICES),
            entryTf = listOf(Timeframe.M5), trendTf = Timeframe.H1,
            likes = setOf("normal", "wild", "london"), avoids = setOf("quiet", "asian", "late"),
            long = listOf(Condition.SessionIs(listOf(Session.LONDON)), Condition.RangeBreak(12, Cross.ABOVE)),
            short = listOf(Condition.SessionIs(listOf(Session.LONDON)), Condition.RangeBreak(12, Cross.BELOW)),
            targetR = 1.5, maxBars = 18,
        ),
        StrategyDef(
            id = "ny-continuation", name = "NY Continuation",
            summary = "In the New York session, price reclaims EMA20 in the direction of the trend.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5, Timeframe.M15), trendTf = Timeframe.H4,
            likes = TREND + HTF + setOf("ny"), avoids = setOf("ranging"),
            long = listOf(Condition.SessionIs(listOf(Session.NY)), ema20over50(Compare.GREATER), Condition.PriceMaCross(20, Cross.ABOVE)),
            short = listOf(Condition.SessionIs(listOf(Session.NY)), ema20over50(Compare.LESS), Condition.PriceMaCross(20, Cross.BELOW)),
        ),
        StrategyDef(
            id = "asian-fade", name = "Asian Range Fade",
            summary = "In the quiet Asian session, fade moves outside the Bollinger bands.",
            markets = setOf(MarketClass.FOREX, MarketClass.SYNTHETICS, MarketClass.METALS),
            entryTf = listOf(Timeframe.M15), trendTf = Timeframe.H1,
            likes = setOf("ranging", "quiet", "asian"), avoids = TREND + setOf("wild", "london", "ny"),
            long = listOf(Condition.SessionIs(listOf(Session.ASIAN)), Condition.BollingerCross(Band.LOWER, Cross.ABOVE), Condition.RsiCompare(40.0, Compare.LESS)),
            short = listOf(Condition.SessionIs(listOf(Session.ASIAN)), Condition.BollingerCross(Band.UPPER, Cross.BELOW), Condition.RsiCompare(60.0, Compare.GREATER)),
            stopAtr = 1.0, targetR = 1.5, hiddenIn = setOf(Session.LONDON, Session.NY),
        ),
        StrategyDef(
            id = "vol-breakout", name = "Volatility Breakout",
            summary = "Volatility expands (ATR well above its average) and price breaks the 20-bar range.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5), trendTf = Timeframe.H1,
            likes = setOf("wild", "london", "ny"), avoids = setOf("quiet", "ranging"),
            long = listOf(Condition.AtrRatioCompare(1.3, Compare.GREATER), Condition.RangeBreak(20, Cross.ABOVE)),
            short = listOf(Condition.AtrRatioCompare(1.3, Compare.GREATER), Condition.RangeBreak(20, Cross.BELOW)),
        ),
        StrategyDef(
            id = "metals-trend", name = "Gold / Silver Trend",
            summary = "Gold and silver trend-following: EMA20 > EMA50, ADX > 20, MACD crosses its signal.",
            markets = setOf(MarketClass.METALS), entryTf = listOf(Timeframe.M15), trendTf = Timeframe.H1,
            likes = TREND + setOf("normal", "london", "ny"), avoids = setOf("ranging", "wild"),
            long = listOf(ema20over50(Compare.GREATER), Condition.AdxCompare(20.0, Compare.GREATER), Condition.MacdSignalCross(Cross.ABOVE)),
            short = listOf(ema20over50(Compare.LESS), Condition.AdxCompare(20.0, Compare.GREATER), Condition.MacdSignalCross(Cross.BELOW)),
        ),
        StrategyDef(
            id = "synth-momentum", name = "Synthetics Momentum",
            summary = "Volatility 50/75/100: MACD histogram flips with RSI and ADX confirming momentum.",
            markets = setOf(MarketClass.SYNTHETICS), entryTf = listOf(Timeframe.M5, Timeframe.M1), trendTf = Timeframe.M15,
            likes = TREND + setOf("normal", "wild"), avoids = setOf("quiet", "ranging"),
            long = listOf(Condition.MacdHistCross(Cross.ABOVE), Condition.RsiCompare(50.0, Compare.GREATER), Condition.AdxCompare(20.0, Compare.GREATER)),
            short = listOf(Condition.MacdHistCross(Cross.BELOW), Condition.RsiCompare(50.0, Compare.LESS), Condition.AdxCompare(20.0, Compare.GREATER)),
            maxBars = 30,
            symbols = setOf("R_50", "R_75", "R_100", "1HZ50V", "1HZ75V", "1HZ100V"),
        ),
        StrategyDef(
            id = "r-range-scalp", name = "R-Range Scalp",
            summary = "Volatility 10/25 in a range: Stochastic turns from the extreme zone, quick 1R target.",
            markets = setOf(MarketClass.SYNTHETICS), entryTf = listOf(Timeframe.M1), trendTf = Timeframe.M15,
            likes = setOf("ranging", "quiet"), avoids = TREND + setOf("wild"),
            long = listOf(Condition.AdxCompare(20.0, Compare.LESS), Condition.StochCross(Cross.ABOVE, zone = 20.0)),
            short = listOf(Condition.AdxCompare(20.0, Compare.LESS), Condition.StochCross(Cross.BELOW, zone = 20.0)),
            stopAtr = 1.0, targetR = 1.0, maxBars = 20,
            symbols = setOf("R_10", "R_25", "1HZ10V", "1HZ25V"),
            hiddenIn = setOf(Session.LONDON, Session.NY),
        ),
        StrategyDef(
            id = "fvg-retrace", name = "FVG Retracement (ICT)",
            summary = "With the trend, price retraces into an unfilled fair-value gap and holds.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.M5, Timeframe.M15), trendTf = Timeframe.H1,
            likes = TREND + HTF + setOf("london", "ny"), avoids = setOf("ranging", "wild"),
            long = listOf(ema20over50(Compare.GREATER), Condition.FvgRetrace(Side.BULLISH)),
            short = listOf(ema20over50(Compare.LESS), Condition.FvgRetrace(Side.BEARISH)),
        ),
        StrategyDef(
            id = "vwap-reclaim", name = "VWAP Reclaim",
            summary = "With the trend, price crosses back over the session VWAP.",
            markets = setOf(MarketClass.CRYPTO_FUT, MarketClass.FOREX, MarketClass.METALS, MarketClass.INDICES),
            entryTf = listOf(Timeframe.M5), trendTf = Timeframe.H1,
            likes = TREND + setOf("normal", "london", "ny"), avoids = setOf("quiet", "late", "ranging"),
            long = listOf(ema20over50(Compare.GREATER), Condition.VwapCross(Cross.ABOVE)),
            short = listOf(ema20over50(Compare.LESS), Condition.VwapCross(Cross.BELOW)),
        ),
        StrategyDef(
            id = "news-straddle", name = "News Straddle",
            summary = "In the 30 minutes after high-impact news for the pair's currencies, trade the break of the last hour's range.",
            markets = setOf(MarketClass.FOREX, MarketClass.METALS, MarketClass.CRYPTO_FUT, MarketClass.CRYPTO_SPOT, MarketClass.INDICES),
            entryTf = listOf(Timeframe.M5, Timeframe.M1), trendTf = Timeframe.M15,
            likes = setOf("wild", "london", "ny"), avoids = setOf("quiet"),
            long = listOf(Condition.NewsNear(0, 30), Condition.RangeBreak(12, Cross.ABOVE)),
            short = listOf(Condition.NewsNear(0, 30), Condition.RangeBreak(12, Cross.BELOW)),
            targetR = 1.5, maxBars = 24,
            note = "Uses this week's news calendar, so the backtest only sees this week's events — few trades. Check upcoming news on the Decide tab.",
        ),

        // ---- v1.14: higher-timeframe strategies. Short-timeframe rules lose most of their edge to
        // spread and fees (a 5m crypto-spot trade starts ~0.6R down); on 4h and daily bars the same
        // costs are a few hundredths of R. These are the textbook families with the longest public
        // track record (trend breakouts, and buying short pullbacks inside a long-term uptrend).
        // None is promised to work: the evidence gate judges each one per market like every other.
        StrategyDef(
            id = "h4-donchian", name = "4h Donchian Trend",
            summary = "Turtle-style: the 4h close breaks the 55-bar high (low) while price is on the right side of the EMA200. Tight 1.5xATR stop, 5R target, holds up to ~27 days. Measured on the trend basket (Dec 2026): the 5R target beats 3R and 2R, and trailing stops are worse.",
            markets = HTF_MARKETS, entryTf = listOf(Timeframe.H4), trendTf = Timeframe.D1,
            likes = TREND + HTF + setOf("normal", "wild"), avoids = setOf("ranging", "quiet"),
            long = listOf(Condition.RangeBreak(55, Cross.ABOVE), Condition.PriceMaCompare(200, Compare.GREATER, MaKind.EMA)),
            short = listOf(Condition.RangeBreak(55, Cross.BELOW), Condition.PriceMaCompare(200, Compare.LESS, MaKind.EMA)),
            stopAtr = 1.5, targetR = 5.0, maxBars = 160,
        ),
        StrategyDef(
            id = "d1-breakout", name = "Daily 20-Day Breakout",
            summary = "The daily close breaks the 20-day high (low) with ADX above 20. A slow trend entry: few trades, small cost per trade.",
            markets = HTF_MARKETS, entryTf = listOf(Timeframe.D1), trendTf = Timeframe.D1,
            likes = TREND + HTF + setOf("normal", "wild"), avoids = setOf("ranging", "quiet"),
            long = listOf(Condition.RangeBreak(20, Cross.ABOVE), Condition.AdxCompare(20.0, Compare.GREATER)),
            short = listOf(Condition.RangeBreak(20, Cross.BELOW), Condition.AdxCompare(20.0, Compare.GREATER)),
            stopAtr = 2.0, targetR = 3.0, maxBars = 30,
        ),
        StrategyDef(
            id = "d1-rsi2-pullback", name = "Daily RSI(2) Pullback",
            summary = "Buy a sharp 1-3 day dip (RSI(2) under 10) while the market is above its 200-day average; sell the mirror image. Quick 1R target, out within 7 days.",
            markets = HTF_MARKETS, entryTf = listOf(Timeframe.D1), trendTf = Timeframe.D1,
            likes = HTF + setOf("normal", "quiet"), avoids = setOf("wild"),
            long = listOf(Condition.PriceMaCompare(200, Compare.GREATER, MaKind.SMA), Condition.RsiCompare(10.0, Compare.LESS, period = 2)),
            short = listOf(Condition.PriceMaCompare(200, Compare.LESS, MaKind.SMA), Condition.RsiCompare(90.0, Compare.GREATER, period = 2)),
            stopAtr = 2.0, targetR = 1.0, maxBars = 7,
        ),
        StrategyDef(
            id = "fib-impulse-pullback", name = "1h Impulse + Fib Pullback",
            summary = "Your strategy: a 1h impulsive leg that breaks structure (BOS/CHoCH), a pullback past its 0.5 level but not beyond 0.786, then a reversal candle (engulfing, pin bar or star) to enter.",
            markets = ALL_MARKETS, entryTf = listOf(Timeframe.H1), trendTf = Timeframe.H4,
            likes = TREND + HTF + setOf("normal", "london", "ny"), avoids = setOf("ranging"),
            long = listOf(Condition.FibPullback(Side.BULLISH)),
            short = listOf(Condition.FibPullback(Side.BEARISH)),
            maxBars = 48,
            exitText = "tight stop just beyond the entry candle (the whole pattern for a star), target the leg's end, time-out after 48 bars",
        ),
        StrategyDef(
            id = "htf-stoch-zone", name = "1h Trend + Stochastic Zone",
            summary = "Trade with the 1h trend (EMA20 vs EMA50 on closed 1h candles). Enter on 15m or 5m when Stochastic (8,3,3) %K crosses %D in the oversold zone (buys) or overbought zone (sells).",
            markets = setOf(MarketClass.FOREX, MarketClass.METALS, MarketClass.INDICES, MarketClass.CRYPTO_FUT, MarketClass.SYNTHETICS),
            entryTf = listOf(Timeframe.M15, Timeframe.M5), trendTf = Timeframe.H1,
            likes = TREND + HTF + setOf("normal", "london", "ny"), avoids = setOf("ranging"),
            // the trader's own setting: Stochastic (8,3,3)
            long = listOf(Condition.HtfTrend(up = true), Condition.StochZoneTrade(Side.BULLISH, k = 8, d = 3, slowing = 3)),
            short = listOf(Condition.HtfTrend(up = false), Condition.StochZoneTrade(Side.BEARISH, k = 8, d = 3, slowing = 3)),
            maxBars = 48,
            exitText = "stop just beyond the candle that made the Stochastic cross; take profit when %K reaches the opposite zone (80 for buys, 20 for sells), closed at that candle's close; time-out after 48 bars",
        ),
    )

    /** The trader's own two strategies stay active next to the Trend + Zone + Entry family. */
    private val KEEP = setOf("fib-impulse-pullback", "htf-stoch-zone")

    /**
     * v1.17 — Trend + Zone + Entry options (entry timeframe, trigger, trend reading, target), set by
     * the app from Settings. One strategy per zone is generated from them.
     */
    data class TzeOptions(
        val trendTf: Timeframe = Timeframe.H1,
        val entryTf: Timeframe = Timeframe.M15,
        val entry: EntryTrigger = EntryTrigger.CANDLE,
        val trend: TrendMode = TrendMode.STRUCTURE_EMA,
        val target: TargetMode = TargetMode.FIXED_2R,
    )

    @Volatile
    var tzeOptions: TzeOptions = TzeOptions()

    fun tzeId(zone: ZoneType) = "tze-" + zone.id

    fun tze(zone: ZoneType, o: TzeOptions = tzeOptions): StrategyDef {
        fun cond(side: Side) = TrendZoneEntry(side = side, zone = zone, entry = o.entry, trend = o.trend, target = o.target, htfMinutes = o.trendTf.minutes)
        val entryWord = if (o.entry == EntryTrigger.CANDLE) "a reversal candle" else "a Stochastic (8,3,3) cross"
        return StrategyDef(
            id = tzeId(zone), name = "Trend + ${zone.label}",
            summary = "${o.trendTf.label} trend (${o.trend.label.lowercase()}), then on ${o.entryTf.label}: ${zone.blurb}, entered on $entryWord.",
            markets = setOf(MarketClass.FOREX, MarketClass.METALS, MarketClass.INDICES, MarketClass.CRYPTO_FUT, MarketClass.SYNTHETICS),
            entryTf = listOf(o.entryTf), trendTf = o.trendTf,
            likes = TREND + HTF + setOf("normal", "london", "ny"), avoids = setOf("ranging"),
            long = listOf(cond(Side.BULLISH)), short = listOf(cond(Side.BEARISH)),
            maxBars = 48,
            exitText = "tight stop just beyond the entry candle (+0.1×ATR), target ${o.target.label}, time-out after 48 bars",
        )
    }

    /** Every strategy, retired ones included (alerts made with them must still resolve). */
    val all: List<StrategyDef>
        get() = classic.map { if (it.id in KEEP) it else it.copy(retired = true) } + ZoneType.entries.map { tze(it) }

    /** What Strategies, Decide and Scan offer. */
    val active: List<StrategyDef>
        get() = all.filter { !it.retired }.sortedBy { if (it.id.startsWith("tze-")) 0 else 1 }   // the family first

    fun byId(id: String): StrategyDef? = all.firstOrNull { it.id == id }

    /** Trend / entry timeframe pairs the app offers: the trend chart must be bigger, at most 60× the entry chart. */
    val TREND_TFS = listOf(Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.H4, Timeframe.D1)
    val ENTRY_TFS = listOf(Timeframe.M1, Timeframe.M3, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1)
    /** Options from saved settings; an impossible pair keeps the trend and picks the nearest entry chart. */
    fun tzeOptionsOf(trendMin: Int, entryMin: Int, entry: EntryTrigger, trend: TrendMode, target: TargetMode): TzeOptions {
        val t = TREND_TFS.firstOrNull { it.minutes == trendMin } ?: Timeframe.H1
        val ok = entryTfsFor(t)
        val e = ok.firstOrNull { it.minutes == entryMin } ?: ok.minByOrNull { kotlin.math.abs(it.minutes - entryMin) } ?: Timeframe.M15
        return TzeOptions(trendTf = t, entryTf = e, entry = entry, trend = trend, target = target)
    }

    fun entryTfsFor(trend: Timeframe): List<Timeframe> =
        ENTRY_TFS.filter { it.minutes < trend.minutes && trend.minutes / it.minutes <= 60 && trend.minutes % it.minutes == 0 }
}
