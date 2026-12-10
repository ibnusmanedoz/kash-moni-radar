package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Patterns
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.indicators.Stochastic
import com.kashmoni.radar.core.model.CandleSeries
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * v1.17 — Trend + Zone + Entry, the trader's own framework, as one condition:
 *
 *   1. TREND  on the 1h chart (built from the entry chart's own candles, closed hours only):
 *             structure (a close beyond the last confirmed 1h swing = BOS/CHoCH) and/or EMA.
 *   2. ZONE   on the entry chart (15m or 5m): where price has pulled back to.
 *   3. ENTRY  on the entry chart: a reversal candle (engulfing, pin bar, star) or a Stochastic
 *             (8,3,3) cross out of the oversold/overbought zone, within 3 bars of touching the zone.
 *
 * Exits: a tight stop just beyond the entry candle(s) plus 0.1 × ATR(14); target 2R, or the next
 * confirmed 1h swing when that is further (never less than 2R).
 */

/** "5m", "1h", "4h", "1d". */
fun tfWord(minutes: Int): String = when {
    minutes >= 1440 && minutes % 1440 == 0 -> "${minutes / 1440}d"
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes}m"
}

@Serializable
enum class TrendMode(val label: String, val blurb: String) {
    STRUCTURE_EMA("Structure + EMA", "last break of structure on the trend chart AND price on the right side of its EMA50"),
    STRUCTURE("Structure only", "direction of the last break of structure on the trend chart (BOS/CHoCH, on closes)"),
    EMA("EMA only", "EMA20 above/below EMA50 on the trend chart"),
}

@Serializable
enum class ZoneType(val id: String, val label: String, val blurb: String) {
    VALUE("value", "Value zone", "a pullback into the EMA20-EMA50 band"),
    FIB("fib", "Fib zone", "a pullback to 0.5-0.786 of the latest impulse leg"),
    FLIP("flip", "Flip zone", "a retest of the last trend-chart swing that was broken (old resistance becomes support)"),
    DEMAND_SUPPLY("ob", "Demand / supply", "a return to the base the last strong impulse launched from"),
    FVG("fvg", "Fair value gap", "a retrace into an unfilled imbalance"),
    PREV_DAY("pd", "Previous day level", "a retest of yesterday's high or low"),
    SESSION_SWEEP("sweep", "Session sweep", "the Asian range swept at the London or New York open, then reclaimed"),
}

@Serializable
enum class EntryTrigger(val label: String) {
    CANDLE("Candlestick (engulfing, pin bar, star)"),
    STOCH("Stochastic (8,3,3) cross out of the zone"),
}

@Serializable
enum class TargetMode(val label: String) {
    FIXED_2R("Fixed 2R"),
    NEXT_SWING("Next trend-chart swing (at least 2R)"),
}

/** Higher-timeframe candles built from a lower-timeframe series; [done] maps each lower bar to its last CLOSED bucket. */
internal class HtfBars(
    val o: DoubleArray, val h: DoubleArray, val l: DoubleArray, val c: DoubleArray,
    val done: IntArray,
) {
    val size: Int get() = c.size

    companion object {
        fun build(s: CandleSeries, minutes: Int): HtfBars {
            val span = minutes * 60L
            val starts = ArrayList<Long>()
            val o = ArrayList<Double>(); val h = ArrayList<Double>(); val l = ArrayList<Double>(); val c = ArrayList<Double>()
            // Real higher-timeframe candles when the engine attached them; rebuilt ones only for the
            // stretch before they start. Either way only CLOSED buckets are used (see done[]).
            val real = s.higher[minutes]?.candles.orEmpty()
            val realFrom = real.firstOrNull()?.timeSec ?: Long.MAX_VALUE
            for (k in s.candles) {
                if (k.timeSec >= realFrom) break
                val b = Math.floorDiv(k.timeSec, span) * span
                if (starts.isEmpty() || starts[starts.size - 1] != b) {
                    starts += b; o += k.open; h += k.high; l += k.low; c += k.close
                } else {
                    val j = c.size - 1
                    if (k.high > h[j]) h[j] = k.high
                    if (k.low < l[j]) l[j] = k.low
                    c[j] = k.close
                }
            }
            // a rebuilt bucket that overlaps the first real candle is replaced by the real one
            if (real.isNotEmpty() && starts.isNotEmpty() && starts[starts.size - 1] + span > realFrom) {
                val j = starts.size - 1
                starts.removeAt(j); o.removeAt(j); h.removeAt(j); l.removeAt(j); c.removeAt(j)
            }
            for (k in real) { starts += k.timeSec; o += k.open; h += k.high; l += k.low; c += k.close }
            val done = IntArray(s.size)
            var d = -1
            for (i in 0 until s.size) {
                val barClose = s.candles[i].timeSec + s.timeframeMinutes * 60L
                while (d + 1 < starts.size && starts[d + 1] + span <= barClose) d++
                done[i] = d
            }
            return HtfBars(o.toDoubleArray(), h.toDoubleArray(), l.toDoubleArray(), c.toDoubleArray(), done)
        }
    }
}

/** 1h swings and trend, per closed 1h bucket. */
internal class HtfStructure(
    /** +1 up, -1 down, 0 no trade, per bucket. */
    val trend: IntArray,
    /** The last broken swing high (bull flip level) / low (bear flip level) still holding, per bucket; NaN if none. */
    val flipUp: DoubleArray,
    val flipDown: DoubleArray,
    /** Confirmed swing highs/lows: (bucket index, price, confirmed at bucket). */
    val swingHighs: List<Triple<Int, Double, Int>>,
    val swingLows: List<Triple<Int, Double, Int>>,
) {
    companion object {
        fun of(b: HtfBars, mode: TrendMode, pivot: Int = 3): HtfStructure {
            val n = b.size
            val e20 = MovingAverage.ema(b.c, 20)
            val e50 = MovingAverage.ema(b.c, 50)
            val highs = ArrayList<Triple<Int, Double, Int>>()
            val lows = ArrayList<Triple<Int, Double, Int>>()
            for (k in pivot until n - pivot) {
                var hi = true; var lo = true
                for (j in k - pivot until k) { if (b.h[j] >= b.h[k]) hi = false; if (b.l[j] <= b.l[k]) lo = false }
                for (j in k + 1..k + pivot) { if (b.h[j] > b.h[k]) hi = false; if (b.l[j] < b.l[k]) lo = false }
                if (hi) highs += Triple(k, b.h[k], k + pivot)
                if (lo) lows += Triple(k, b.l[k], k + pivot)
            }
            val trend = IntArray(n)
            val flipUp = DoubleArray(n) { Double.NaN }
            val flipDown = DoubleArray(n) { Double.NaN }
            var hiPtr = 0; var loPtr = 0
            var lastHigh = Double.NaN; var lastLow = Double.NaN
            var state = 0
            var fu = Double.NaN; var fd = Double.NaN
            for (i in 0 until n) {
                while (hiPtr < highs.size && highs[hiPtr].third <= i) { lastHigh = highs[hiPtr].second; hiPtr++ }
                while (loPtr < lows.size && lows[loPtr].third <= i) { lastLow = lows[loPtr].second; loPtr++ }
                val c = b.c[i]
                if (!lastHigh.isNaN() && c > lastHigh) { state = 1; fu = lastHigh; fd = Double.NaN }
                if (!lastLow.isNaN() && c < lastLow) { state = -1; fd = lastLow; fu = Double.NaN }
                // a flip level fails once a 1h candle closes back through it
                if (!fu.isNaN() && c < fu) fu = Double.NaN
                if (!fd.isNaN() && c > fd) fd = Double.NaN
                flipUp[i] = fu; flipDown[i] = fd
                val emaUp = Series.defined(e50[i]) && c > e50[i]
                val emaDown = Series.defined(e50[i]) && c < e50[i]
                val crossUp = Series.defined(e20[i]) && Series.defined(e50[i]) && e20[i] > e50[i]
                val crossDown = Series.defined(e20[i]) && Series.defined(e50[i]) && e20[i] < e50[i]
                trend[i] = when (mode) {
                    TrendMode.STRUCTURE_EMA -> if (state == 1 && emaUp) 1 else if (state == -1 && emaDown) -1 else 0
                    TrendMode.STRUCTURE -> state
                    TrendMode.EMA -> if (crossUp) 1 else if (crossDown) -1 else 0
                }
            }
            return HtfStructure(trend, flipUp, flipDown, highs, lows)
        }
    }
}

@Serializable
@SerialName("trend_zone_entry")
data class TrendZoneEntry(
    val side: Side = Side.BULLISH,
    val zone: ZoneType = ZoneType.VALUE,
    val entry: EntryTrigger = EntryTrigger.CANDLE,
    val trend: TrendMode = TrendMode.STRUCTURE_EMA,
    val target: TargetMode = TargetMode.FIXED_2R,
    val htfMinutes: Int = 60,
    val stochK: Int = 8, val stochD: Int = 3, val stochSlowing: Int = 3,
    /** Stop buffer beyond the entry candle, in ATR(14). Kept small on purpose: a tight stop. */
    val bufferAtr: Double = 0.1,
    val targetR: Double = 2.0,
) : Condition(), StructureExits {

    override fun higherTimeframes() = setOf(htfMinutes)

    override fun layers(s: CandleSeries): ChartLayers? {
        if (s.size < 30) return null
        val bull = side == Side.BULLISH
        val htf = HtfBars.build(s, htfMinutes)
        val st = HtfStructure.of(htf, trend)
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        val want = if (bull) 1 else -1
        return ChartLayers(
            trend = BooleanArray(s.size) { i -> htf.done[i].let { b -> b >= 0 && st.trend[b] == want } },
            trendLabel = "${tfWord(htfMinutes)} trend ${if (bull) "up" else "down"} (${trend.label})",
            zone = zoneHits(s, htf, st, atr, bull),
            zoneLabel = zone.label,
            stoch = if (entry == EntryTrigger.STOCH) Stochastic.compute(s.highs, s.lows, s.closes, stochK, stochD, stochSlowing) else null,
            stochLabel = "Stochastic $stochK,$stochD,$stochSlowing",
        )
    }

    override fun stages(s: CandleSeries, i: Int): List<Pair<String, Boolean>>? {
        if (s.size < 30 || i < 2 || i >= s.size) return null
        val bull = side == Side.BULLISH
        val htf = HtfBars.build(s, htfMinutes)
        val st = HtfStructure.of(htf, trend)
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        val z = zoneHits(s, htf, st, atr, bull)
        val b = htf.done[i]
        val trendOk = b >= 0 && st.trend[b] == (if (bull) 1 else -1)
        val zoneOk = z[i] || z[i - 1] || z[i - 2]
        val entryWord = when (entry) {
            EntryTrigger.CANDLE -> "a ${if (bull) "bullish" else "bearish"} reversal candle on ${tfWord(s.timeframeMinutes)}"
            EntryTrigger.STOCH -> "Stochastic $stochK,$stochD,$stochSlowing to cross ${if (bull) "up from below 20" else "down from above 80"}"
        }
        return listOf(
            "${tfWord(htfMinutes)} trend ${if (bull) "up" else "down"}" to trendOk,
            "price in the ${zone.label} zone" to zoneOk,
            entryWord to signal(s)[i],
        )
    }

    private class Scan(val signal: BooleanArray, val stop: DoubleArray, val target: DoubleArray)

    override fun signal(s: CandleSeries): BooleanArray = scan(s).signal
    override fun exits(s: CandleSeries): Pair<DoubleArray, DoubleArray> = scan(s).let { it.stop to it.target }

    override fun describe(): String {
        val dir = if (side == Side.BULLISH) "up" else "down"
        return "${tfWord(htfMinutes)} trend $dir (${trend.label}) · ${zone.label}: ${zone.blurb} · entry: ${entry.label} · " +
            "stop just beyond the entry candle · target ${target.label}"
    }

    private fun scan(s: CandleSeries): Scan {
        val n = s.size
        val sig = BooleanArray(n)
        val stop = DoubleArray(n) { Double.NaN }
        val tgt = DoubleArray(n) { Double.NaN }
        if (n < 30) return Scan(sig, stop, tgt)
        val bull = side == Side.BULLISH
        val dir = if (bull) 1 else -1
        val htf = HtfBars.build(s, htfMinutes)
        val st = HtfStructure.of(htf, trend)
        val atr = Atr.compute(s.highs, s.lows, s.closes)
        val zoneHit = zoneHits(s, htf, st, atr, bull)
        val stoch = if (entry == EntryTrigger.STOCH) Stochastic.compute(s.highs, s.lows, s.closes, stochK, stochD, stochSlowing) else null

        for (i in 2 until n) {
            val b = htf.done[i]
            if (b < 0 || st.trend[b] != dir) continue
            if (!(zoneHit[i] || zoneHit[i - 1] || zoneHit[i - 2])) continue
            val a = atr[i]
            if (!Series.defined(a) || a <= 0.0) continue
            // entry trigger, and the first candle it spans (for the stop)
            val first: Int = when (entry) {
                EntryTrigger.CANDLE -> {
                    fun found(k: Patterns.Kind) = if (bull) Patterns.bullish(s, i, k) != null else Patterns.bearish(s, i, k) != null
                    when {
                        found(Patterns.Kind.ENGULFING) || found(Patterns.Kind.PIN_BAR) -> i
                        found(Patterns.Kind.STAR) -> i - 2
                        else -> -1
                    }
                }
                EntryTrigger.STOCH -> {
                    val r = stoch!!
                    val k0 = r.k[i - 1]; val d0 = r.d[i - 1]; val k1 = r.k[i]; val d1 = r.d[i]
                    val ok = Series.defined(k0) && Series.defined(d0) && Series.defined(k1) && Series.defined(d1) &&
                        (if (bull) k0 <= d0 && k1 > d1 && k0 < 20.0 else k0 >= d0 && k1 < d1 && k0 > 80.0)
                    if (ok) i else -1
                }
            }
            if (first < 0) continue
            val entryPx = s.closes[i]
            var extreme = if (bull) s.lows[first] else s.highs[first]
            for (j in first..i) extreme = if (bull) minOf(extreme, s.lows[j]) else maxOf(extreme, s.highs[j])
            val sl = if (bull) extreme - bufferAtr * a else extreme + bufferAtr * a
            val risk = if (bull) entryPx - sl else sl - entryPx
            if (risk <= 0.0) continue
            val twoR = entryPx + dir * targetR * risk
            var tp = twoR
            if (target == TargetMode.NEXT_SWING) {
                // the most recent confirmed 1h swing beyond the entry, if it is further than 2R
                val swings = if (bull) st.swingHighs else st.swingLows
                for (k in swings.indices.reversed()) {
                    val (_, px, confirmedAt) = swings[k]
                    if (confirmedAt > b) continue
                    if (if (bull) px > entryPx else px < entryPx) {
                        if (if (bull) px > twoR else px < twoR) tp = px
                        break
                    }
                }
            }
            sig[i] = true
            stop[i] = sl
            tgt[i] = tp
        }
        return Scan(sig, stop, tgt)
    }

    /** Bars that touch the chosen zone, for this side. */
    private fun zoneHits(s: CandleSeries, htf: HtfBars, st: HtfStructure, atr: DoubleArray, bull: Boolean): BooleanArray {
        val n = s.size
        val out = BooleanArray(n)
        fun near(i: Int, level: Double, tol: Double): Boolean =
            if (bull) s.lows[i] <= level + tol && s.closes[i] >= level - tol
            else s.highs[i] >= level - tol && s.closes[i] <= level + tol
        when (zone) {
            ZoneType.VALUE -> {
                val e20 = MovingAverage.ema(s.closes, 20)
                val e50 = MovingAverage.ema(s.closes, 50)
                for (i in 0 until n) {
                    if (!Series.defined(e20[i]) || !Series.defined(e50[i]) || !Series.defined(atr[i])) continue
                    val top = maxOf(e20[i], e50[i]); val bot = minOf(e20[i], e50[i])
                    out[i] = if (bull) s.lows[i] <= top && s.lows[i] >= bot - 0.5 * atr[i] && s.closes[i] > bot
                    else s.highs[i] >= bot && s.highs[i] <= top + 0.5 * atr[i] && s.closes[i] < top
                }
            }
            ZoneType.FIB -> {
                val f = Condition.FibPullback(if (bull) Side.BULLISH else Side.BEARISH, needCandle = false).signal(s)
                for (i in 0 until n) out[i] = f[i]
            }
            ZoneType.FVG -> {
                val f = Condition.FvgRetrace(if (bull) Side.BULLISH else Side.BEARISH).signal(s)
                for (i in 0 until n) out[i] = f[i]
            }
            ZoneType.FLIP -> {
                for (i in 0 until n) {
                    val b = htf.done[i]
                    if (b < 0 || !Series.defined(atr[i])) continue
                    val level = if (bull) st.flipUp[b] else st.flipDown[b]
                    if (!level.isNaN()) out[i] = near(i, level, 0.25 * atr[i])
                }
            }
            ZoneType.DEMAND_SUPPLY -> {
                // an impulse: >= 2 ATR in 5 bars that breaks the 20-bar range; its base is the last
                // opposite-colour candle before it. Fresh until price closes through it or 60 bars pass.
                var zHi = Double.NaN; var zLo = Double.NaN; var born = -1
                for (i in 21 until n) {
                    val a = atr[i]
                    if (!zHi.isNaN()) {
                        val broken = if (bull) s.closes[i] < zLo else s.closes[i] > zHi
                        if (broken || i - born > 60) { zHi = Double.NaN; zLo = Double.NaN }
                        else if (i > born) out[i] = if (bull) s.lows[i] <= zHi && s.closes[i] >= zLo else s.highs[i] >= zLo && s.closes[i] <= zHi
                    }
                    if (!Series.defined(a) || a <= 0.0) continue
                    var ext = if (bull) s.lows[i] else s.highs[i]
                    for (j in i - 4..i) ext = if (bull) minOf(ext, s.lows[j]) else maxOf(ext, s.highs[j])
                    val move = if (bull) s.closes[i] - ext else ext - s.closes[i]
                    var range = if (bull) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
                    for (j in i - 20..i - 5) range = if (bull) maxOf(range, s.highs[j]) else minOf(range, s.lows[j])
                    val breaks = if (bull) s.closes[i] > range else s.closes[i] < range
                    if (move >= 2.0 * a && breaks) {
                        var base = -1
                        for (j in i - 1 downTo i - 5) {
                            val opposite = if (bull) s.closes[j] < s.opens[j] else s.closes[j] > s.opens[j]
                            if (opposite) { base = j; break }
                        }
                        if (base >= 0) { zHi = s.highs[base]; zLo = s.lows[base]; born = i }
                    }
                }
            }
            ZoneType.PREV_DAY -> {
                var day = Long.MIN_VALUE
                var curHi = Double.NaN; var curLo = Double.NaN
                var pdh = Double.NaN; var pdl = Double.NaN
                for (i in 0 until n) {
                    val d = Math.floorDiv(s.candles[i].timeSec, 86_400L)
                    if (d != day) {
                        if (day != Long.MIN_VALUE) { pdh = curHi; pdl = curLo }
                        day = d; curHi = Double.NaN; curLo = Double.NaN
                    }
                    if (!pdh.isNaN() && Series.defined(atr[i])) {
                        val tol = 0.25 * atr[i]
                        // support for buys: yesterday's low, or yesterday's high once today traded above it
                        val hit = if (bull) near(i, pdl, tol) || (!curHi.isNaN() && curHi > pdh && near(i, pdh, tol))
                        else near(i, pdh, tol) || (!curLo.isNaN() && curLo < pdl && near(i, pdl, tol))
                        out[i] = hit
                    }
                    curHi = if (curHi.isNaN()) s.highs[i] else maxOf(curHi, s.highs[i])
                    curLo = if (curLo.isNaN()) s.lows[i] else minOf(curLo, s.lows[i])
                }
            }
            ZoneType.SESSION_SWEEP -> {
                var day = Long.MIN_VALUE
                var asHi = Double.NaN; var asLo = Double.NaN
                for (i in 0 until n) {
                    val t = s.candles[i].timeSec
                    val d = Math.floorDiv(t, 86_400L)
                    if (d != day) { day = d; asHi = Double.NaN; asLo = Double.NaN }
                    val hour = ((t % 86_400L) + 86_400L) % 86_400L / 3600L
                    if (hour < 7) {
                        asHi = if (asHi.isNaN()) s.highs[i] else maxOf(asHi, s.highs[i])
                        asLo = if (asLo.isNaN()) s.lows[i] else minOf(asLo, s.lows[i])
                        continue
                    }
                    val window = hour in 7..9 || hour in 12..14       // London open, New York open (UTC)
                    if (!window || asHi.isNaN()) continue
                    out[i] = if (bull) s.lows[i] < asLo && s.closes[i] > asLo else s.highs[i] > asHi && s.closes[i] < asHi
                }
            }
        }
        return out
    }
}
