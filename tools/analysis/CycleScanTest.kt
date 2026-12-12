package com.kashmoni.radar.core.alert

import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * TEMPORARY structure-cycle simulation (analysis only, not part of the product).
 *
 * The rule under test, everything on ONE chart:
 *   1. bullish BOS / CHoCH = close above the last confirmed swing high (5-bar fractal)
 *   2. entry 1 at the 0.618 discount of that impulse leg
 *   3. entry 2 = 2x size at a deeper level (0.79 fib, or the last bearish candle above the protected low)
 *   4. stop = the protected swing low (the leg's origin) — the "trend flip"
 *   5. target = 2R from the CURRENT average (so it drops after the add)
 *   6. no new cycle until this one closes
 *
 * Variants: 0 = single entry, 1 = 2x add at 0.79, 2 = 2x add at the order block.
 * Worst-case same-bar handling: if one bar reaches the add level and the stop, the add fills first.
 */
class CycleScanTest {

    private val dir = File("/data/data/com.termux/files/home/KashMoniProjects/_logs/edgescan/data")
    private val out = dir.parentFile

    private class Mkt(val sym: String, val cls: String, val cost: Double)

    private val markets = listOf(
        Mkt("BTCUSDT", "crypto", 0.10), Mkt("ETHUSDT", "crypto", 0.10),
        Mkt("SOLUSDT", "crypto", 0.10), Mkt("XRPUSDT", "crypto", 0.10),
        Mkt("frxXAUUSD", "metals", 0.035), Mkt("frxXAGUSD", "metals", 0.035),
        Mkt("RB100", "synthetics", 0.03), Mkt("RB200", "synthetics", 0.03),
    )

    private val tfs = listOf(5, 15, 30, 60, 240, 1440)
    private val vnames = listOf(
        "single", "add@0.79", "add@OB", "single/ride", "add/ride",
        "retest", "retest+add", "retest/tight")

    private class Data(val t: LongArray, val o: DoubleArray, val h: DoubleArray, val l: DoubleArray, val c: DoubleArray)

    private val cache = HashMap<String, Data?>()

    private fun load(sym: String, tf: Int): Data? {
        val key = "${sym}_$tf"
        if (cache.containsKey(key)) return cache[key]
        val f = File(dir, "$key.csv")
        if (!f.exists()) { cache[key] = null; return null }
        val lines = f.readLines()
        val n = lines.size - 1
        val t = LongArray(n); val o = DoubleArray(n); val h = DoubleArray(n)
        val l = DoubleArray(n); val c = DoubleArray(n)
        var k = 0
        for (idx in 1 until lines.size) {
            val line = lines[idx]
            if (line.isBlank()) continue
            val p = line.split(',')
            if (p.size < 5) continue
            t[k] = p[0].toLong(); o[k] = p[1].toDouble(); h[k] = p[2].toDouble()
            l[k] = p[3].toDouble(); c[k] = p[4].toDouble(); k++
        }
        if (k < 500) { cache[key] = null; return null }
        val d = Data(t.copyOf(k), o.copyOf(k), h.copyOf(k), l.copyOf(k), c.copyOf(k))
        cache[key] = d
        return d
    }

    class Cyc(
        val p1: Double, val stop: Double, val avg: Double, val exit: Double, val entries: Int,
        val r: Double, val rRisk: Double, val risk1: Double, val riskAll: Double,
        val bars: Int, val reason: String,
    )

    /** One full pass: find every BOS/CHoCH cycle and simulate it. */
    private fun cycles(d: Data, cost: Double, variant: Int, funnel: IntArray, k: Int = 2, capBars: Int = 500): List<Cyc> {
        // capBars = the cycle's time stop (at least 500 bars, at least 60 days on the chart's own timeframe)
        val n = d.c.size
        val shB = ArrayList<Int>(); val shL = ArrayList<Double>()
        val slB = ArrayList<Int>(); val slL = ArrayList<Double>()
        for (i in k until n - k) {
            var isH = true; var isL = true
            for (j in i - k..i + k) {
                if (j == i) continue
                if (d.h[j] >= d.h[i]) isH = false
                if (d.l[j] <= d.l[i]) isL = false
            }
            if (isH) { shB.add(i); shL.add(d.h[i]) }
            if (isL) { slB.add(i); slL.add(d.l[i]) }
        }
        val originOf = DoubleArray(shB.size) { Double.NaN }
        val originBarOf = IntArray(shB.size) { -1 }
        var q2 = -1
        for (q in shB.indices) {
            while (q2 + 1 < slB.size && slB[q2 + 1] < shB[q]) q2++
            if (q2 >= 0) { originOf[q] = slL[q2]; originBarOf[q] = slB[q2] }
        }
        val res = ArrayList<Cyc>()
        var hPtr = -1
        var lPtr = -1
        var lastBreak = -1
        var b = k + 1
        while (b < n - 1) {
            while (hPtr + 1 < shB.size && shB[hPtr + 1] <= b - k) hPtr++
            while (lPtr + 1 < slB.size && slB[lPtr + 1] <= b - k) lPtr++
            if (hPtr < 0 || lPtr < 0) { b++; continue }
            val hBar = shB[hPtr]; val H = shL[hPtr]
            val close = d.c[b]
            // a genuinely new structure point must have printed since the last cycle started
            if (close > H && hBar > lastBreak) {
                val origin = originOf[hPtr]
                val oBar = originBarOf[hPtr]
                val leg = H - origin
                if (origin > 0 && leg > 0 && oBar >= 0) {
                    funnel[0]++
                    val retest = variant >= 5
                    val e1 = if (retest) H else H - 0.618 * leg
                    val stop = origin
                    val tgt0 = e1 + 2.0 * (e1 - stop)
                    // look for the discount fill
                    var j = b + 1
                    var filled = false
                    var why = "stale"
                    var pbLow = Double.MAX_VALUE
                    val scanEnd = min(n, b + 200)
                    while (j < scanEnd) {
                        if (d.l[j] <= stop) { why = "invalid"; break }   // structure broke before we got in
                        if (!retest && d.h[j] >= tgt0) { why = "missed"; break }  // ran away, no pullback
                        if (d.l[j] <= e1) { filled = true; pbLow = min(pbLow, d.l[j]); break }
                        pbLow = min(pbLow, d.l[j])
                        j++
                    }
                    if (filled) funnel[1]++ else if (why == "missed") funnel[2]++ else funnel[3]++
                    if (filled) {
                        val addLevel = if (variant == 1 || variant == 4 || variant == 6) H - 0.79 * leg
                        else if (variant == 2) obLevel(d, b, hBar, oBar, e1, stop, leg) else Double.NaN
                        val stopUse = if (variant == 7) min(pbLow, e1) else stop
                        if (e1 - stopUse < 0.05 * leg) { funnel[3]++; b = max(b + 1, j); continue }
                        val cyc = runCycle(d, cost, variant, j, e1, stopUse, addLevel, capBars)
                        if (cyc != null) {
                            res.add(cyc)
                            lastBreak = b
                            b = max(b + 1, j + cyc.bars)
                            continue
                        }
                    }
                    b = max(b + 1, j)
                    continue
                }
            }
            b++
        }
        return res
    }

    /** The last bearish candle before the impulse that sits below the 0.705 level and above the protected low. */
    private fun obLevel(d: Data, breakBar: Int, hBar: Int, oBar: Int, e1: Double, stop: Double, leg: Double): Double {
        val floor = H705(stop, leg, 0.705, e1)
        var i = breakBar - 1
        while (i > oBar) {
            if (d.c[i] < d.o[i] && d.h[i] < floor && d.h[i] < e1 - 0.05 * leg && d.l[i] > stop) return d.h[i]
            i--
        }
        return Double.NaN
    }

    private fun H705(stop: Double, leg: Double, f: Double, e1: Double) = stop + (1.0 - f) * leg

    private fun runCycle(
        d: Data, cost: Double, variant: Int, entryBar: Int, p1: Double, stop: Double,
        addLevel: Double, capBars: Int,
    ): Cyc? {
        val n = d.c.size
        val c = cost / 100.0
        var avg = p1
        var added = false
        var p2 = 0.0
        val ride = variant == 3 || variant == 4
        var target = p1 + 2.0 * (p1 - stop)
        if (ride) target = Double.MAX_VALUE
        var exit = Double.NaN
        var reason = "timeout"
        var i = entryBar + 1
        val last = min(n - 1, entryBar + capBars)
        while (i <= last) {
            if (variant != 0 && !added && !addLevel.isNaN() && d.l[i] <= addLevel) {
                added = true; p2 = addLevel
                avg = (p1 + 2.0 * p2) / 3.0
                if (!ride) target = avg + 2.0 * (avg - stop)
            }
            if (d.l[i] <= stop) { exit = stop; reason = "stop"; break }
            if (d.h[i] >= target) { exit = target; reason = "target"; break }
            i++
        }
        if (exit.isNaN()) { exit = d.c[last]; reason = "timeout" }
        val u1 = 1.0; val u2 = if (added) 2.0 else 0.0
        val gross = u1 * (exit - p1) + u2 * (exit - p2)
        val fees = (u1 * p1 + u2 * p2) * c
        val pnl = gross - fees
        val risk1 = (p1 - stop) * u1
        val riskAll = (p1 - stop) * u1 + if (added) (p2 - stop) * u2 else 0.0
        return Cyc(p1, stop, avg, exit, if (added) 2 else 1, pnl / risk1, pnl / riskAll, risk1, riskAll,
            i - entryBar, reason)
    }

    private fun f(x: Double, d: Int = 2) = String.format("%.${d}f", x)

    private class Agg {
        var n = 0; var wins = 0; var rSum = 0.0; var rRiskSum = 0.0
        var wSum = 0.0; var wN = 0; var lSum = 0.0; var lN = 0; var adds = 0
        var to = 0; var riskSum = 0.0; var worst = 0.0; var weeks = 0.0; var barSum = 0.0
        fun add(c: Cyc) {
            n++; if (c.r > 0) wins++
            rSum += c.r; rRiskSum += c.rRisk
            if (c.r > 0) { wSum += c.r; wN++ } else { lSum += c.r; lN++ }
            if (c.entries == 2) adds++
            if (c.reason == "timeout") to++
            barSum += c.bars
            riskSum += c.riskAll / c.risk1
            worst = min(worst, c.r)
        }
        val win get() = if (n == 0) 0.0 else wins * 100.0 / n
        val expR get() = if (n == 0) 0.0 else rSum / n
        val expRRisk get() = if (n == 0) 0.0 else rRiskSum / n
        val avgW get() = if (wN == 0) 0.0 else wSum / wN
        val avgL get() = if (lN == 0) 0.0 else lSum / lN
        val addRate get() = if (n == 0) 0.0 else adds * 100.0 / n
        val riskMul get() = if (n == 0) 0.0 else riskSum / n
        val perWk get() = if (weeks <= 0) 0.0 else n / weeks
        val avgBars get() = if (n == 0) 0.0 else barSum / n
        val toPct get() = if (n == 0) 0.0 else to * 100.0 / n
    }

    private val head = String.format("%-11s %-9s %-11s %6s %6s %7s %7s %7s %7s %6s %7s %6s %7s\n",
        "class", "market", "variant", "tf", "n", "win%", "expR", "expRrisk", "avgW", "avgL", "add%", "riskX", "cyc/wk")

    private fun line(cls: String, sym: String, v: String, tf: Int, a: Agg): String = String.format(
        "%-11s %-9s %-11s %6s %6d %7s %7s %8s %7s %7s %6s %7s %7s\n",
        cls, sym, v, if (tf == 1440) "1d" else "${tf}m", a.n, f(a.win, 1), f(a.expR), f(a.expRRisk, 3),
        f(a.avgW), f(a.avgL), f(a.addRate, 0), f(a.riskMul), f(a.perWk, 1))

    private fun weeksOf(d: Data, tf: Int) = (d.t[d.t.size - 1] - d.t[0]).toDouble() / 604800.0

    @Test
    fun cycles() {
        if (!dir.isDirectory) return
        val detail = StringBuilder()
        detail.append("Structure-cycle simulation (Dec 2026). One chart per run: BOS/CHoCH -> 0.618 discount entry,\n")
        detail.append("optional 2x add (0.79 fib or order block), stop at the protected low, target 2R from the average.\n")
        detail.append("expR = per-cycle P&L in leg-1 risk units (1R = entry1 to the stop, 1 unit).\n")
        detail.append("expRrisk = the same P&L divided by the cycle's full money risk at the stop (3 units after an add).\n")
        detail.append("riskX = how many times leg-1 risk the cycle actually risked after the add. add% = share of cycles that added.\n\n")

        val pooled = LinkedHashMap<String, Agg>()          // "cls|tf|variant"
        val perMkt = LinkedHashMap<String, Agg>()          // "cls|sym|tf|variant"
        val funnels = LinkedHashMap<String, IntArray>()    // "cls|tf" -> setups / filled / missed / invalid
        val costR = LinkedHashMap<String, Double>()        // "cls|tf" -> cost in leg-1 R
        val costN = LinkedHashMap<String, Int>()
        detail.append(head)

        for (tf in tfs) {
            for (m in markets) {
                val d = load(m.sym, tf) ?: continue
                val wk = weeksOf(d, tf)
                for (v in 0..7) {
                    val fn = IntArray(4)
                    val cs = cycles(d, m.cost, v, fn, capBars = max(500, 60 * 1440 / tf))
                    if (v == 0) { val f0 = funnels.getOrPut("${m.cls}|$tf") { IntArray(4) }; for (q in 0..3) f0[q] += fn[q] }
                    if (cs.isEmpty()) continue
                    val a = Agg(); a.weeks = wk
                    for (c in cs) a.add(c)
                    perMkt["${m.cls}|${m.sym}|$tf|$v"] = a
                    val key = "${m.cls}|$tf|$v"
                    val p = pooled.getOrPut(key) { Agg() }
                    for (c in cs) p.add(c)
                    pooled[key]!!.weeks += wk
                    detail.append(line(m.cls, m.sym, vnames[v], tf, a))
                    // average cost of one leg in leg-1 R for this market/timeframe
                    val cr = cs.sumOf { (it.p1 * (m.cost / 100.0)) / it.risk1 } / cs.size
                    costR["${m.cls}|$tf"] = (costR["${m.cls}|$tf"] ?: 0.0) + cr
                    costN["${m.cls}|$tf"] = (costN["${m.cls}|$tf"] ?: 0) + 1
                }
            }
            detail.append("\n")
        }
        File(out, "cycle_detail.txt").writeText(detail.toString())

        // ---------- pooled per class / timeframe / variant ----------
        val sb = StringBuilder("Pooled by class and timeframe (Dec 2026). expR in leg-1 risk units.\n")
        sb.append("$/wk = cycles/wk x expRrisk x \\$5 risk per cycle (risk-normalised, so the 2x add is charged its extra risk).\n\n")
        sb.append(String.format("%-11s %6s %-11s %6s %6s %7s %9s %7s %6s %7s %8s %7s %7s %6s\n",
            "class", "tf", "variant", "n", "win%", "expR", "expRrisk", "avgW", "avgL", "riskX", "cyc/wk", "$/wk", "bars", "to%"))
        for (m in markets.map { it.cls }.distinct()) {
            for (tf in tfs) {
                for (v in 0..7) {
                    val a = pooled["${m}|${tf}|$v"] ?: continue
                    if (a.n < 15) continue
                    sb.append(String.format("%-11s %6s %-11s %6d %6s %7s %9s %7s %6s %7s %8s %7s %7s %6s\n",
                        m, if (tf == 1440) "1d" else "${tf}m", vnames[v], a.n, f(a.win, 1), f(a.expR),
                        f(a.expRRisk, 3), f(a.avgW), f(a.avgL), f(a.riskMul), f(a.perWk, 1),
                        f(a.perWk * a.expRRisk * 5.0, 1), f(a.avgBars, 0), f(a.toPct, 0)))
                }
            }
            sb.append("\n")
        }
        sb.append("\nhow often the setup even fills (all markets in the class, variant single):\n")
        sb.append(String.format("%-11s %6s %8s %8s %8s %8s %8s %8s\n", "class", "tf", "setups", "filled", "missed", "invalid", "fill%", "avgBars"))
        for (m in markets.map { it.cls }.distinct()) {
            for (tf in tfs) {
                val fn = funnels["$m|$tf"] ?: continue
                if (fn[0] < 5) continue
                sb.append(String.format("%-11s %6s %8d %8d %8d %8d %7s%% %8s\n", m,
                    if (tf == 1440) "1d" else "${tf}m", fn[0], fn[1], fn[2], fn[3],
                    f(fn[1] * 100.0 / fn[0], 0), ""))
            }
        }
        sb.append("\ncost of one leg, in leg-1 risk units (average across the class):\n")
        sb.append(String.format("%-11s %s\n", "class", tfs.joinToString(" ") { if (it == 1440) "1d" else "${it}m" }))
        for (m in markets.map { it.cls }.distinct()) {
            sb.append(String.format("%-11s %s\n", m,
                tfs.joinToString(" ") { f((costR["$m|$it"] ?: 0.0) / max(1, costN["$m|$it"] ?: 1), 3) }))
        }
        File(out, "cycle_pooled.txt").writeText(sb.toString())

        // ---------- the A/B: does the 2x add earn its extra risk? ----------
        val ab = StringBuilder("Does the 2x add pay for itself? Same entries, same stop, same 2R target (Dec 2026).\n")
        ab.append("All numbers risk-normalised to a \\$5 risk per cycle, so the add's extra exposure is charged to it.\n\n")
        ab.append(String.format("%-11s %6s %-11s %7s %9s %8s %8s %8s %7s\n",
            "class", "tf", "variant", "n", "expRrisk", "cyc/wk", "$/wk", "win%", "avgW/avgL"))
        for (m in markets.map { it.cls }.distinct()) {
            for (tf in tfs) {
                var any = false
                for (v in 0..7) {
                    val a = pooled["${m}|$tf|$v"] ?: continue
                    if (a.n < 15) continue
                    any = true
                    ab.append(String.format("%-11s %6s %-11s %7d %9s %8s %8s %8s %7s\n", m,
                        if (tf == 1440) "1d" else "${tf}m", vnames[v], a.n, f(a.expRRisk, 3), f(a.perWk, 1),
                        f(a.perWk * a.expRRisk * 5.0, 1), f(a.win, 1), f(a.avgW) + "/" + f(a.avgL)))
                }
                if (any) ab.append("\n")
            }
        }
        File(out, "cycle_ab.txt").writeText(ab.toString())

        // ---------- which timeframe wins, per class ----------
        val best = StringBuilder("Which chart to run it on (Dec 2026). Risk-normalised, $5 risk per cycle.\n")
        best.append("Only rows with >= 25 cycles. 'single' is the same rule without the add.\n\n")
        best.append(String.format("%-11s %6s %-11s %6s %7s %9s %8s %8s\n",
            "class", "tf", "variant", "n", "win%", "expRrisk", "cyc/wk", "$/wk"))
        for (m in markets.map { it.cls }.distinct()) {
            val rows = ArrayList<Triple<Int, Int, Agg>>()
            for (tf in tfs) for (v in 0..7) {
                val a = pooled["${m}|${tf}|$v"] ?: continue
                if (a.n >= 25) rows.add(Triple(tf, v, a))
            }
            rows.sortedByDescending { it.third.expRRisk }.take(6).forEach { (tf, v, a) ->
                best.append(String.format("%-11s %6s %-11s %6d %6s %9s %8s %8s\n", m,
                    if (tf == 1440) "1d" else "${tf}m", vnames[v], a.n, f(a.win, 1), f(a.expRRisk, 3),
                    f(a.perWk, 1), f(a.perWk * a.expRRisk * 5.0, 1)))
            }
            best.append("\n")
        }
        File(out, "cycle_best.txt").writeText(best.toString())

        // ---------- entry rule A/B: 0.618 discount vs retest of the broken level ----------
        val rt = StringBuilder("Entry rule A/B (Dec 2026). Same stop (the protected low), same 2R target, same 2x add option.\n")
        rt.append("'retest' = buy when price comes back to the broken swing high instead of waiting for 0.618.\n")
        rt.append("'retest/tight' = same, but the stop is the pullback low instead of the leg origin.\n")
        rt.append("Risk-normalised, \$5 risk per cycle.\n\n")
        rt.append(String.format("%-11s %6s %-13s %6s %6s %7s %9s %6s %7s %8s %8s\n",
            "class", "tf", "variant", "n", "win%", "expR", "expRrisk", "riskX", "cyc/wk", "$/wk", "fill%"))
        for (m in markets.map { it.cls }.distinct()) {
            for (tf in tfs) {
                for (v in listOf(0, 1, 5, 6, 7)) {
                    val a = pooled["${m}|$tf|$v"] ?: continue
                    if (a.n < 15) continue
                    val fn = funnels["$m|$tf"]
                    val fill = if (v >= 5) "" else if (fn != null && fn[0] > 0) f(fn[1] * 100.0 / fn[0], 1) else ""
                    rt.append(String.format("%-11s %6s %-13s %6d %6s %7s %9s %6s %7s %8s %8s\n", m,
                        if (tf == 1440) "1d" else "${tf}m", vnames[v], a.n, f(a.win, 1), f(a.expR),
                        f(a.expRRisk, 3), f(a.riskMul), f(a.perWk, 1), f(a.perWk * a.expRRisk * 5.0, 1), fill))
                }
                rt.append("\n")
            }
        }
        File(out, "cycle_retest.txt").writeText(rt.toString())
    }
}
