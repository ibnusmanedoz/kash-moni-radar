"""M7: journal counts what your real fills did, and how late they were."""
import sys
sys.path.insert(0, "tools")
from patch import patch

P = "core/src/main/kotlin/com/kashmoni/radar/core/alert/Journal.kt"

# 1. new fields on JournalStats
patch(P, """    /** Sum of recorded results, in R. */
    val totalR: Double = 0.0,
    val bestR: Double = 0.0,
    val worstR: Double = 0.0,
) {""",
"""    /** Sum of recorded results, in R. */
    val totalR: Double = 0.0,
    val bestR: Double = 0.0,
    val worstR: Double = 0.0,
    /** M7 — closed trades whose result came from prices (your exit, or candles settling the trade). */
    val measured: Int = 0,
    /** M7 — taken trades carrying the price you filled at. */
    val priced: Int = 0,
    /** M7 — your fills were on average this many R worse than the signal bar. null = no fills recorded. */
    val avgSlippageR: Double? = null,
) {""")

# 2. summary line gains the execution lag
patch(P, """        if (open > 0) parts += \"$open still open\"
        return parts.joinToString(\" · \")""",
"""        if (open > 0) parts += \"$open still open\"
        if (measured > 0) parts += \"$measured settled from prices\"
        val slip = avgSlippageR
        if (slip != null && kotlin.math.abs(slip) >= 0.005) {
            parts += (if (slip > 0) \"your fills \" else \"your fills \") + \"%+.2fR vs the signal bar\".format(-slip)
        }
        return parts.joinToString(\" · \")""")

# 3. count them in stats()
patch(P, """        var total = 0.0
        var best = 0.0
        var worst = 0.0""",
"""        var total = 0.0
        var best = 0.0
        var worst = 0.0
        var measured = 0
        var priced = 0
        var slipSum = 0.0
        var slipCount = 0""")

patch(P, """                true -> {
                    taken++
                    val r = e.outcomeR""",
"""                true -> {
                    taken++
                    if (e.exitPrice != null) measured++
                    fillSlippage(e)?.let {
                        priced++
                        slipSum += it
                        slipCount++
                    }
                    val r = e.outcomeR""")

patch(P, """            totalR = total,
            bestR = best,
            worstR = worst,
        )""",
"""            totalR = total,
            bestR = best,
            worstR = worst,
            measured = measured,
            priced = priced,
            avgSlippageR = if (slipCount == 0) null else slipSum / slipCount,
        )""")

# 4. the two helpers the journal needs: R from your prices, and how late the fill was
patch(P, """    fun stats(events: List<FireEvent>): JournalStats {""",
"""    /**
     * M7 — the R your own entry and exit produced, from the stop the alert carried.
     *
     * This is the whole point of asking for the fill price: a trade entered 34 points late has a
     * different risk than the one the alert described, and only this number knows it.
     */
    fun rFor(entry: Double, exit: Double, stop: Double): Double? {
        val risk = kotlin.math.abs(entry - stop)
        if (risk <= 0.0) return null
        val long = stop < entry
        return (if (long) exit - entry else entry - exit) / risk
    }

    /**
     * How much worse your fill was than the signal bar, in R. Positive = you entered late (or early
     * on a short). null when the event carries no fill and no levels to compare with.
     */
    fun fillSlippage(e: FireEvent): Double? {
        val levels = e.levels ?: return null
        val fill = e.entryPrice ?: return null
        return levels.atYourFill(fill).slippageR
    }

    /** Your fills were this many points worse than the signal bar on average. null = nothing recorded. */
    fun avgSlippagePoints(events: List<FireEvent>): Double? {
        var sum = 0.0
        var n = 0
        for (e in events) {
            if (fillSlippage(e) == null) continue
            val levels = e.levels ?: continue
            sum += levels.atYourFill(e.entryPrice!!).slippagePrice
            n++
        }
        return if (n == 0) null else sum / n
    }

    fun stats(events: List<FireEvent>): JournalStats {""")
print("journal patched")
