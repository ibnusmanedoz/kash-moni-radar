package com.kashmoni.radar.core.chart

import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.EntryTrigger
import com.kashmoni.radar.core.alert.HtfBars
import com.kashmoni.radar.core.alert.MaKind
import com.kashmoni.radar.core.alert.Side
import com.kashmoni.radar.core.alert.TrendZoneEntry
import com.kashmoni.radar.core.indicators.Adx
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.Bollinger
import com.kashmoni.radar.core.indicators.Macd
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.indicators.Supertrend
import com.kashmoni.radar.core.indicators.Vwap
import com.kashmoni.radar.core.market.Session
import com.kashmoni.radar.core.model.CandleSeries

/**
 * v2.4 — everything the chart can draw, in one place.
 *
 * The Chart tab used to have two hard-coded overlays (EMA 200, Donchian 55). Now every indicator any
 * condition or strategy can read is a named *plot* here, and the app draws whichever ones the user
 * ticks. The rules that make this safe:
 *
 *  - A plot is addressed by a **string id that encodes its parameters**, e.g. `rsi.21`,
 *    `ma.ema.200`, `macd.12.26.9`, `volatility.14.50`. [spec] can therefore describe an id that is not
 *    in the [catalogue] (a user's own RSI(21) alert gets its own line, not a stand-in for RSI(14)).
 *  - [compute] returns plain arrays **the same length as the series**, indexed by absolute bar index,
 *    with `NaN` where the indicator is still warming up — exactly the shape the chart's drawing code
 *    and the other indicators use. No look-ahead: every value is built from bars up to and including
 *    its own index.
 *  - Each plot also carries its own **trigger marks** (the bars where that indicator's condition would
 *    fire: RSI crossing 30/70, a K/D cross, a Supertrend flip, a volume spike, a candle pattern …), so
 *    a user can see *why* an alert would fire without wiring up a condition.
 *  - [forCondition] answers "which plots does this condition read", so a matrix row can offer
 *    "show this setup's indicators" in one tap.
 *
 * The app owns colours and layout; this file owns numbers and meaning.
 */
enum class PlotPane {
    /** Over the candles. */
    PRICE,

    /** The volume histogram. */
    VOLUME,

    /** ATR / volatility. */
    ATR,

    /** RSI / Stochastic. */
    OSC,

    /** MACD. */
    MACD,

    /** ADX + DI. */
    TREND,
}

enum class LineStyle {
    SOLID,
    DASHED,
    /** Horizontal-then-vertical segments (Donchian edges). */
    STEP,
    /** Histogram bars around zero (MACD histogram). */
    BARS,
}

/** Colour slots the app maps to its palette, so the same indicator keeps the same colour everywhere. */
object PlotColour {
    const val GOLD = 0
    const val TEAL = 1
    const val AMBER = 2
    const val GREEN = 3
    const val RED = 4
    const val BLUE = 5
    const val GREY = 6
    const val WHITE = 7
}

/** Shading slots for [Plot.shade]. */
object PlotShade {
    const val NONE = 0
    const val UP = 1
    const val DOWN = 2
    const val NEUTRAL = 3
}

class PlotLine(
    val label: String,
    val values: DoubleArray,
    val style: LineStyle = LineStyle.SOLID,
    val colour: Int = PlotColour.GOLD,
)

/**
 * One drawable indicator. [pane] decides where it goes; a PRICE plot is an overlay on the candles,
 * everything else gets its own pane with its own scale.
 */
class Plot(
    val id: String,
    val label: String,
    val pane: PlotPane,
    val lines: List<PlotLine> = emptyList(),
    /** Horizontal reference lines (RSI 30/70, ADX 25, MACD 0 …) in the plot's own scale. */
    val levels: List<Double> = emptyList(),
    /** Fill between the first and last line (Bollinger). */
    val band: Boolean = false,
    /** Per bar: [PlotShade] — a thin strip under the price pane ("when" this state was true). */
    val shade: IntArray? = null,
    /** Bars where this indicator's condition fires (a dot under the bar). */
    val marks: BooleanArray? = null,
    /** The bearish half of the marks. */
    val marksDown: BooleanArray? = null,
    /** One line of context for the legend, e.g. "K 24.5 · D 31.2". */
    val note: String? = null,
) {
    val hasMarks: Boolean get() = marks != null || marksDown != null
}

/** A plot as the picker lists it: id, human label, group heading, pane, and whether it starts on. */
class PlotSpec(
    val id: String,
    val label: String,
    val group: String,
    val pane: PlotPane,
    val default: Boolean = false,
)

object Plots {

    private const val G_PRICE = "Price"
    private const val G_VOLUME = "Volume"
    private const val G_VOL = "Volatility"
    private const val G_MOM = "Momentum"
    private const val G_TREND = "Trend"

    /** Plots that start switched on — the chart the user already knows. */
    private val defaults = setOf("ma.ema.200", "donchian.55", "volume.20.2", "atr.14")

    /** The ids [defaults] names, for the app's chart and its indicator picker. */
    val defaultIds: Set<String> get() = defaults

    /** Everything the app's conditions can read, with the parameters its strategies use. */
    val catalogue: List<PlotSpec> = listOf(
        // ---- price overlays
        "ma.ema.20", "ma.ema.50", "ma.ema.200", "ma.sma.50", "ma.sma.200",
        "bb.20.2",
        "donchian.20", "donchian.55",
        "vwap",
        "supertrend.10.3",
        "htf.60.20.50",
        "trend.20.50.20",
        "session",
        "patterns",
        "fvg.bull", "fvg.bear",
        "fib.bull", "fib.bear",
        "squeeze.20.0.7.3",
        "shift.bull", "shift.bear",
        // ---- panes
        "volume.20.2",
        "atr.14",
        "volatility.14.50",
        "rsi.7", "rsi.14",
        "stoch.14.3.3",
        "macd.12.26.9",
        "adx.14",
    ).mapNotNull { id -> spec(id) }

    /** The plot an id describes, or null if the id is not a plot at all. */
    fun spec(id: String): PlotSpec? {
        val t = id.split('.')
        val dflt = id in defaults
        return when (t[0]) {
            "ma" -> {
                val kind = maKind(t, 1)
                val p = i(t, 2, 20)
                if (p <= 0) null else PlotSpec(id, "${if (kind == MaKind.EMA) "EMA" else "SMA"} $p", G_PRICE, PlotPane.PRICE, dflt)
            }
            "bb" -> PlotSpec(id, "Bollinger ${i(t, 1, 20)}, ${num(d(t, 2, 2.0))}", G_PRICE, PlotPane.PRICE, dflt)
            "donchian" -> PlotSpec(id, "Donchian ${i(t, 1, 55)}", G_PRICE, PlotPane.PRICE, dflt)
            "vwap" -> PlotSpec(id, "Session VWAP", G_PRICE, PlotPane.PRICE, dflt)
            "supertrend" -> PlotSpec(id, "Supertrend ${i(t, 1, 10)}, ${num(d(t, 2, 3.0))}", G_PRICE, PlotPane.PRICE, dflt)
            "htf" -> PlotSpec(
                id, "${tfWord(i(t, 1, 60))} trend (EMA ${i(t, 2, 20)}/${i(t, 3, 50)})",
                G_PRICE, PlotPane.PRICE, dflt,
            )
            "trend" -> PlotSpec(
                id, "Trend (EMA ${i(t, 1, 20)}/${i(t, 2, 50)} + ADX ≥ ${num(d(t, 3, 20.0))})",
                G_PRICE, PlotPane.PRICE, dflt,
            )
            "session" -> PlotSpec(id, "Trading sessions", G_PRICE, PlotPane.PRICE, dflt)
            "patterns" -> PlotSpec(id, "Candle patterns", G_PRICE, PlotPane.PRICE, dflt)
            "fvg" -> PlotSpec(
                id, "${sideWord(t, 1).replaceFirstChar { it.uppercase() }} fair-value gap",
                G_PRICE, PlotPane.PRICE, dflt,
            )
            "fib" -> PlotSpec(
                id, "${sideWord(t, 1).replaceFirstChar { it.uppercase() }} fib zone (live leg)",
                G_PRICE, PlotPane.PRICE, dflt,
            )
            "squeeze" -> PlotSpec(id, "Squeeze (quiet + tight range)", G_PRICE, PlotPane.PRICE, dflt)
            "shift" -> PlotSpec(id, "Trend shift ${sideWord(t, 1)}", G_PRICE, PlotPane.PRICE, dflt)
            "volume" -> PlotSpec(
                id, "Volume + ${i(t, 1, 20)}-bar avg (${num(d(t, 2, 2.0))}× spikes)",
                G_VOLUME, PlotPane.VOLUME, dflt,
            )
            "atr" -> PlotSpec(id, "ATR ${i(t, 1, 14)}", G_VOL, PlotPane.ATR, dflt)
            "volatility" -> PlotSpec(
                id, "Volatility (ATR ${i(t, 1, 14)} ÷ ${i(t, 2, 50)}-bar avg)",
                G_VOL, PlotPane.ATR, dflt,
            )
            "rsi" -> PlotSpec(id, "RSI ${i(t, 1, 14)}", G_MOM, PlotPane.OSC, dflt)
            "stoch" -> PlotSpec(
                id, "Stochastic ${i(t, 1, 14)}, ${i(t, 2, 3)}, ${i(t, 3, 3)}",
                G_MOM, PlotPane.OSC, dflt,
            )
            "macd" -> PlotSpec(
                id, "MACD ${i(t, 1, 12)}, ${i(t, 2, 26)}, ${i(t, 3, 9)}",
                G_MOM, PlotPane.MACD, dflt,
            )
            "adx" -> PlotSpec(id, "ADX ${i(t, 1, 14)} + DI", G_TREND, PlotPane.TREND, dflt)
            else -> null
        }
    }

    /** The plot's numbers over [s], or null when the id is unknown. */
    fun compute(id: String, s: CandleSeries): Plot? {
        val t = id.split('.')
        val spec = spec(id) ?: return null
        val n = s.size
        if (n == 0) return null
        return when (t[0]) {
            "ma" -> {
                val kind = maKind(t, 1)
                val v = ma(s.closes, i(t, 2, 20), kind)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    lines = listOf(PlotLine(spec.label, v, LineStyle.SOLID, PlotColour.GOLD)),
                    marks = crossAny(s.closes, v), note = last(v),
                )
            }
            "bb" -> {
                val period = i(t, 1, 20)
                val dev = d(t, 2, 2.0)
                val r = Bollinger.compute(s.closes, period, dev)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    lines = listOf(
                        PlotLine("upper", r.upper, LineStyle.SOLID, PlotColour.BLUE),
                        PlotLine("mid", r.middle, LineStyle.DASHED, PlotColour.GREY),
                        PlotLine("lower", r.lower, LineStyle.SOLID, PlotColour.BLUE),
                    ),
                    band = true,
                    marks = crossAny(s.closes, r.upper),
                    marksDown = crossAny(s.closes, r.lower),
                    note = last(r.middle),
                )
            }
            "donchian" -> {
                val period = i(t, 1, 55)
                val edges = donchian(s, period)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    lines = listOf(
                        PlotLine("high", edges.first, LineStyle.STEP, PlotColour.TEAL),
                        PlotLine("low", edges.second, LineStyle.STEP, PlotColour.TEAL),
                    ),
                    marks = BooleanArray(n) { i -> i >= 1 && Series.defined(edges.first[i - 1]) && s.closes[i] > edges.first[i - 1] },
                    marksDown = BooleanArray(n) { i -> i >= 1 && Series.defined(edges.second[i - 1]) && s.closes[i] < edges.second[i - 1] },
                )
            }
            "vwap" -> {
                val v = Vwap.compute(s)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    lines = listOf(PlotLine("VWAP", v, LineStyle.SOLID, PlotColour.BLUE)),
                    marks = crossAny(s.closes, v), note = last(v),
                )
            }
            "supertrend" -> {
                val r = Supertrend.compute(s.highs, s.lows, s.closes, i(t, 1, 10), d(t, 2, 3.0))
                val up = DoubleArray(n) { if (r.dir[it] > 0) r.line[it] else Double.NaN }
                val down = DoubleArray(n) { if (r.dir[it] < 0) r.line[it] else Double.NaN }
                val flipsUp = BooleanArray(n) { it >= 1 && r.dir[it - 1] != 0 && r.dir[it] == 1 && r.dir[it - 1] == -1 }
                val flipsDown = BooleanArray(n) { it >= 1 && r.dir[it - 1] != 0 && r.dir[it] == -1 && r.dir[it - 1] == 1 }
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    lines = listOf(
                        PlotLine("up", up, LineStyle.SOLID, PlotColour.GREEN),
                        PlotLine("down", down, LineStyle.SOLID, PlotColour.RED),
                    ),
                    marks = flipsUp, marksDown = flipsDown,
                    note = when {
                        n == 0 -> null
                        r.dir[n - 1] > 0 -> "up"
                        r.dir[n - 1] < 0 -> "down"
                        else -> null
                    },
                )
            }
            "htf" -> {
                val minutes = i(t, 1, 60)
                val fast = i(t, 2, 20)
                val slow = i(t, 3, 50)
                val shade = IntArray(n)
                if (minutes > s.timeframeMinutes && n > 0) {
                    val b = HtfBars.build(s, minutes)
                    val f = MovingAverage.ema(b.c, fast)
                    val sl = MovingAverage.ema(b.c, slow)
                    for (i in 0 until n) {
                        val k = b.done[i]
                        if (k < 0 || !Series.defined(f[k]) || !Series.defined(sl[k])) continue
                        shade[i] = if (f[k] > sl[k]) PlotShade.UP else PlotShade.DOWN
                    }
                }
                Plot(
                    id, spec.label, PlotPane.PRICE, shade = shade,
                    note = shade.lastOrNull().let {
                        when (it) {
                            PlotShade.UP -> "up"
                            PlotShade.DOWN -> "down"
                            else -> null
                        }
                    },
                )
            }
            "trend" -> {
                val fast = i(t, 1, 20)
                val slow = i(t, 2, 50)
                val minAdx = d(t, 3, 20.0)
                val f = MovingAverage.ema(s.closes, fast)
                val sl = MovingAverage.ema(s.closes, slow)
                val adx = Adx.compute(s.highs, s.lows, s.closes).adx
                val shade = IntArray(n) { i ->
                    val a = adx[i]
                    when {
                        !Series.defined(a) || a < minAdx -> PlotShade.NONE
                        !Series.defined(f[i]) || !Series.defined(sl[i]) -> PlotShade.NONE
                        f[i] > sl[i] -> PlotShade.UP
                        else -> PlotShade.DOWN
                    }
                }
                Plot(
                    id, spec.label, PlotPane.PRICE, shade = shade,
                    lines = listOf(
                        PlotLine("EMA $fast", f, LineStyle.SOLID, PlotColour.TEAL),
                        PlotLine("EMA $slow", sl, LineStyle.SOLID, PlotColour.AMBER),
                    ),
                    note = Series.valueOrNull(adx.lastOrNull() ?: Double.NaN)?.let { "ADX ${"%.0f".format(it)}" },
                )
            }
            "session" -> {
                val shade = IntArray(n) { i ->
                    when (Session.at(s.candles[i].timeSec)) {
                        Session.LONDON -> PlotShade.UP
                        Session.NY -> PlotShade.DOWN
                        Session.ASIAN, Session.LATE -> PlotShade.NEUTRAL
                    }
                }
                Plot(id, spec.label, PlotPane.PRICE, shade = shade, note = "London · New York · Asian")
            }
            "patterns" -> {
                val bull = BooleanArray(n) { Patterns.bullish(s, it, Patterns.Kind.ANY) != null }
                val bear = BooleanArray(n) { Patterns.bearish(s, it, Patterns.Kind.ANY) != null }
                Plot(id, spec.label, PlotPane.PRICE, marks = bull, marksDown = bear)
            }
            "fvg" -> {
                val side = side(t, 1, Side.BULLISH)
                val sig = Condition.FvgRetrace(side, i(t, 2, 20), d(t, 3, 0.25)).signal(s)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    marks = if (side == Side.BULLISH) sig else null,
                    marksDown = if (side == Side.BEARISH) sig else null,
                )
            }
            "fib" -> {
                val side = side(t, 1, Side.BULLISH)
                val sig = Condition.FibPullback(side, needCandle = false).signal(s)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    marks = if (side == Side.BULLISH) sig else null,
                    marksDown = if (side == Side.BEARISH) sig else null,
                )
            }
            "squeeze" -> {
                val sig = Condition.CompressionIs(i(t, 1, 20), d(t, 2, 0.7), d(t, 3, 3.0)).signal(s)
                Plot(id, spec.label, PlotPane.PRICE, shade = IntArray(n) { if (sig[it]) PlotShade.NEUTRAL else PlotShade.NONE })
            }
            "shift" -> {
                val side = side(t, 1, Side.BULLISH)
                val sig = Condition.TrendShift(
                    side, i(t, 2, 20), i(t, 3, 5), d(t, 4, 20.0), i(t, 5, 10), d(t, 6, 3.0),
                ).signal(s)
                Plot(
                    id, spec.label, PlotPane.PRICE,
                    marks = if (side == Side.BULLISH) sig else null,
                    marksDown = if (side == Side.BEARISH) sig else null,
                )
            }
            "volume" -> {
                val period = i(t, 1, 20)
                val mult = d(t, 2, 2.0)
                val avg = MovingAverage.sma(s.volumes, period)
                val spikes = BooleanArray(n) { Patterns.volumeSpike(s, it, mult, period) }
                Plot(
                    id, spec.label, PlotPane.VOLUME,
                    lines = listOf(PlotLine("avg $period", avg, LineStyle.SOLID, PlotColour.AMBER)),
                    marks = spikes,
                    note = if (s.volumes.all { it <= 0.0 }) "no volume on this feed" else Series.valueOrNull(avg.lastOrNull() ?: Double.NaN)?.let { "avg ${short(it)}" },
                )
            }
            "atr" -> {
                val v = Atr.compute(s.highs, s.lows, s.closes, i(t, 1, 14))
                Plot(
                    id, spec.label, PlotPane.ATR,
                    lines = listOf(PlotLine(spec.label, v, LineStyle.SOLID, PlotColour.AMBER)),
                    note = last(v),
                )
            }
            "volatility" -> {
                val period = i(t, 1, 14)
                val base = i(t, 2, 50)
                val r = Condition.atrRatio(s, period, base)
                Plot(
                    id, spec.label, PlotPane.ATR,
                    lines = listOf(PlotLine("ratio", r, LineStyle.SOLID, PlotColour.AMBER)),
                    levels = listOf(0.7, 1.5),
                    shade = IntArray(n) { i -> if (Series.defined(r[i]) && r[i] < 0.7) PlotShade.NEUTRAL else PlotShade.NONE },
                    note = last(r),
                )
            }
            "rsi" -> {
                val v = Rsi.compute(s.closes, i(t, 1, 14))
                Plot(
                    id, spec.label, PlotPane.OSC,
                    lines = listOf(PlotLine(spec.label, v, LineStyle.SOLID, PlotColour.BLUE)),
                    levels = listOf(30.0, 70.0),
                    marks = BooleanArray(n) { i -> i >= 1 && crossLevel(v, 30.0, i, true) },
                    marksDown = BooleanArray(n) { i -> i >= 1 && crossLevel(v, 70.0, i, false) },
                    note = last(v),
                )
            }
            "stoch" -> {
                val k = i(t, 1, 14)
                val dp = i(t, 2, 3)
                val slowing = i(t, 3, 3)
                val r = Stochastic.compute(s.highs, s.lows, s.closes, k, dp, slowing)
                Plot(
                    id, spec.label, PlotPane.OSC,
                    lines = listOf(
                        PlotLine("%K", r.k, LineStyle.SOLID, PlotColour.BLUE),
                        PlotLine("%D", r.d, LineStyle.DASHED, PlotColour.AMBER),
                    ),
                    levels = listOf(20.0, 80.0),
                    marks = BooleanArray(n) { i -> Series.crossedAbove(r.k, r.d, i) },
                    marksDown = BooleanArray(n) { i -> Series.crossedBelow(r.k, r.d, i) },
                    note = "K ${short(r.k.lastOrNull() ?: Double.NaN)} · D ${short(r.d.lastOrNull() ?: Double.NaN)}",
                )
            }
            "macd" -> {
                val r = Macd.compute(s.closes, i(t, 1, 12), i(t, 2, 26), i(t, 3, 9))
                Plot(
                    id, spec.label, PlotPane.MACD,
                    lines = listOf(
                        PlotLine("MACD", r.main, LineStyle.SOLID, PlotColour.BLUE),
                        PlotLine("signal", r.signal, LineStyle.DASHED, PlotColour.AMBER),
                        PlotLine("hist", r.hist, LineStyle.BARS, PlotColour.GREY),
                    ),
                    levels = listOf(0.0),
                    marks = BooleanArray(n) { i -> Series.crossedAbove(r.main, r.signal, i) },
                    marksDown = BooleanArray(n) { i -> Series.crossedBelow(r.main, r.signal, i) },
                    note = last(r.hist),
                )
            }
            "adx" -> {
                val r = Adx.compute(s.highs, s.lows, s.closes, i(t, 1, 14))
                Plot(
                    id, spec.label, PlotPane.TREND,
                    lines = listOf(
                        PlotLine("ADX", r.adx, LineStyle.SOLID, PlotColour.GOLD),
                        PlotLine("+DI", r.plusDi, LineStyle.SOLID, PlotColour.GREEN),
                        PlotLine("-DI", r.minusDi, LineStyle.SOLID, PlotColour.RED),
                    ),
                    levels = listOf(25.0),
                    marks = BooleanArray(n) { i -> Series.crossedAbove(r.plusDi, r.minusDi, i) },
                    marksDown = BooleanArray(n) { i -> Series.crossedBelow(r.plusDi, r.minusDi, i) },
                    note = last(r.adx),
                )
            }
            else -> null
        }
    }

    /**
     * The plots a condition reads, with its own parameters. Empty for conditions that only compare
     * price with a number (those are drawn as price levels, not indicators) and for news.
     */
    fun forCondition(c: Condition): List<String> = when (c) {
        is Condition.PriceCross, is Condition.PriceCompare, is Condition.PriceTouch -> emptyList()
        is Condition.RangeBreak -> listOf("donchian.${c.period}")
        is Condition.RsiCross -> listOf("rsi.${c.period}")
        is Condition.RsiCompare -> listOf("rsi.${c.period}")
        is Condition.StochCross -> listOf("stoch.${c.k}.${c.d}.${c.slowing}")
        is Condition.StochCompare -> listOf("stoch.${c.k}.${c.d}.${c.slowing}")
        is Condition.MacdSignalCross -> listOf("macd.${c.fast}.${c.slow}.${c.signal}")
        is Condition.MacdZeroCross -> listOf("macd.${c.fast}.${c.slow}.${c.signal}")
        is Condition.MacdHistCross -> listOf("macd.${c.fast}.${c.slow}.${c.signal}")
        is Condition.MacdHistCompare -> listOf("macd.${c.fast}.${c.slow}.${c.signal}")
        is Condition.MacdHistTurn -> listOf("macd.${c.fast}.${c.slow}.${c.signal}")
        is Condition.MaCross -> listOf("ma.${kindTag(c.kind)}.${c.fast}", "ma.${kindTag(c.kind)}.${c.slow}")
        is Condition.MaCompare -> listOf("ma.${kindTag(c.kind)}.${c.fast}", "ma.${kindTag(c.kind)}.${c.slow}")
        is Condition.PriceMaCross -> listOf("ma.${kindTag(c.kind)}.${c.period}")
        is Condition.PriceMaCompare -> listOf("ma.${kindTag(c.kind)}.${c.period}")
        is Condition.VwapCross -> listOf("vwap")
        is Condition.BollingerCross -> listOf("bb.${c.period}.${num(c.deviation)}")
        is Condition.AdxCompare -> listOf("adx.${c.period}")
        is Condition.DiCross -> listOf("adx.${c.period}")
        is Condition.AtrRatioCompare -> listOf("volatility.${c.period}.${c.base}")
        is Condition.SessionIs -> listOf("session")
        is Condition.FvgRetrace -> listOf("fvg.${sideTag(c.side)}")
        is Condition.FibPullback -> listOf("fib.${sideTag(c.side)}")
        is Condition.HtfTrend -> listOf("htf.${c.htfMinutes}.${c.fast}.${c.slow}")
        is Condition.StochZoneTrade -> listOf("stoch.${c.k}.${c.d}.${c.slowing}")
        is Condition.CandlePattern -> listOf("patterns")
        is Condition.SupertrendFlip -> listOf("supertrend.${c.period}.${num(c.factor)}")
        is Condition.SupertrendDir -> listOf("supertrend.${c.period}.${num(c.factor)}")
        is Condition.VolumeSpike -> listOf("volume.${c.period}.${num(c.mult)}")
        is Condition.NewsNear -> emptyList()
        is Condition.TrendIs -> listOf("trend.20.50.${num(c.minAdx)}")
        is Condition.VolatilityIs -> listOf("volatility.14.50")
        is Condition.CompressionIs -> listOf("squeeze.${c.period}.${num(c.maxAtrRatio)}.${num(c.spanAtrMult)}")
        is Condition.TrendShift ->
            listOf("shift.${sideTag(c.side)}.${c.lookback}.${c.flipWithin}.${num(c.minAdx)}.${c.stPeriod}.${num(c.stFactor)}")
        // the multi-step "trend + zone + entry" strategy: the higher-timeframe trend it filters on, and
        // the stochastic it triggers with when the entry is a stochastic cross
        is TrendZoneEntry -> buildList {
            add("htf.${c.htfMinutes}.20.50")
            if (c.entry == EntryTrigger.STOCH) add("stoch.${c.stochK}.${c.stochD}.${c.stochSlowing}")
        }
    }

    /** Every plot a list of conditions reads, in order, without repeats. */
    fun forConditions(conditions: List<Condition>): List<String> =
        conditions.flatMap { forCondition(it) }.distinct()

    // ------------------------------------------------------------------ helpers

    private fun ma(values: DoubleArray, period: Int, kind: MaKind): DoubleArray =
        if (kind == MaKind.EMA) MovingAverage.ema(values, period) else MovingAverage.sma(values, period)

    /** Donchian edges: the highest high / lowest low of the [period] bars BEFORE this one. */
    private fun donchian(s: CandleSeries, period: Int): Pair<DoubleArray, DoubleArray> {
        val n = s.size
        val hi = DoubleArray(n) { Double.NaN }
        val lo = DoubleArray(n) { Double.NaN }
        for (i in period until n) {
            var h = s.highs[i - period]
            var l = s.lows[i - period]
            for (j in i - period until i) {
                if (s.highs[j] > h) h = s.highs[j]
                if (s.lows[j] < l) l = s.lows[j]
            }
            hi[i] = h; lo[i] = l
        }
        return hi to lo
    }

    /** Bars where [a] crosses [b] in either direction. */
    private fun crossAny(a: DoubleArray, b: DoubleArray): BooleanArray =
        BooleanArray(a.size) { Series.crossedAbove(a, b, it) || Series.crossedBelow(a, b, it) }

    private fun crossLevel(values: DoubleArray, level: Double, i: Int, above: Boolean): Boolean {
        val p = values[i - 1]
        val c = values[i]
        if (!Series.defined(p) || !Series.defined(c)) return false
        return if (above) p <= level && c > level else p >= level && c < level
    }

    private fun last(values: DoubleArray): String? = Series.lastDefined(values)?.let { short(it) }

    /** Compact number for a legend: 3 decimals for prices, 1 for oscillators. */
    private fun short(v: Double): String {
        if (v.isNaN() || !v.isFinite()) return "—"
        val a = kotlin.math.abs(v)
        val digits = when {
            a >= 1000 -> 1
            a >= 10 -> 2
            a >= 1 -> 3
            else -> 4
        }
        return "%.${digits}f".format(java.util.Locale.US, v)
    }

    /** Integer tokens as they appear in ids: 2.0 → "2", 0.25 → "0.25". */
    fun num(v: Double): String {
        if (v == Math.floor(v) && kotlin.math.abs(v) < 1e9) return v.toLong().toString()
        return java.math.BigDecimal(v).stripTrailingZeros().toPlainString()
    }

    private fun i(t: List<String>, k: Int, dflt: Int): Int = t.getOrNull(k)?.toIntOrNull() ?: dflt

    private fun d(t: List<String>, k: Int, dflt: Double): Double = t.getOrNull(k)?.toDoubleOrNull() ?: dflt

    private fun maKind(t: List<String>, k: Int): MaKind = if (t.getOrNull(k) == "sma") MaKind.SMA else MaKind.EMA

    private fun kindTag(kind: MaKind): String = if (kind == MaKind.EMA) "ema" else "sma"

    private fun side(t: List<String>, k: Int, dflt: Side): Side =
        if (t.getOrNull(k) == "bear") Side.BEARISH else if (t.getOrNull(k) == "bull") Side.BULLISH else dflt

    private fun sideTag(side: Side): String = if (side == Side.BEARISH) "bear" else "bull"

    private fun sideWord(t: List<String>, k: Int): String = if (t.getOrNull(k) == "bear") "bearish" else "bullish"

    private fun tfWord(minutes: Int): String = when {
        minutes % 1440 == 0 -> "${minutes / 1440}d"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes}m"
    }
}
