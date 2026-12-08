package com.kashmoni.radar.core.alert

/**
 * M6 — what the journal is actually for: a record of what the app showed you, what you did about
 * it, and what happened next.
 *
 * Every number here is counted from the fired alerts themselves, so the journal can never flatter
 * you with a figure the log does not support. "Undecided" and "open" are first-class counts on
 * purpose: an unanswered alert is the honest reason a track record looks better than it is.
 */
data class JournalStats(
    /** Alerts that fired in the window this was counted over. */
    val fired: Int = 0,
    /** You answered "I took it". */
    val taken: Int = 0,
    /** You answered "skipped it". */
    val skipped: Int = 0,
    /** Fired, never answered — the pile that quietly disappears. */
    val undecided: Int = 0,
    /** Taken, but no result recorded yet (still running, or you forgot). */
    val open: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val breakeven: Int = 0,
    /** Sum of recorded results, in R. */
    val totalR: Double = 0.0,
    val bestR: Double = 0.0,
    val worstR: Double = 0.0,
    /** M7 — closed trades whose result came from prices (your exit, or candles settling the trade). */
    val measured: Int = 0,
    /** M7 — taken trades carrying the price you filled at. */
    val priced: Int = 0,
    /** M7 — your fills were on average this many R worse than the signal bar. null = no fills recorded. */
    val avgSlippageR: Double? = null,
) {
    /** Alerts you gave an answer to (taken or skipped). */
    val answered: Int get() = taken + skipped

    /** Taken trades with a recorded result — the only sample a win rate may be drawn from. */
    val closed: Int get() = wins + losses + breakeven

    /** Wins / closed. null when there is nothing closed yet: no data is not 0%. */
    val winRate: Double? get() = if (closed == 0) null else wins.toDouble() / closed

    /** Average R per closed trade — the number that actually decides whether this is worth doing. */
    val expectancyR: Double? get() = if (closed == 0) null else totalR / closed

    /** Of the alerts you answered, how many you acted on. */
    val takeRate: Double? get() = if (answered == 0) null else taken.toDouble() / answered

    /**
     * Fewer than [MIN_CLOSED] closed trades: show the numbers, but say out loud that they are not
     * evidence yet. Same rule the strategy ranker uses before it recommends anything.
     */
    val thin: Boolean get() = closed < MIN_CLOSED

    /** One honest line for the Journal header. */
    fun summary(): String {
        if (fired == 0) return "No alerts fired yet — the journal fills itself as they do."
        val parts = mutableListOf<String>()
        parts += "$taken taken, $skipped skipped"
        if (undecided > 0) parts += "$undecided unanswered"
        val w = winRate
        val e = expectancyR
        if (w == null || e == null) {
            parts += "no results recorded yet"
        } else {
            parts += "${(w * 100).toInt()}% win of $closed closed"
            parts += (if (e >= 0) "+" else "") + "%.2fR per trade".format(e)
            if (thin) parts += "too few trades to mean anything"
        }
        if (open > 0) parts += "$open still open"
        if (measured > 0) parts += "$measured settled from prices"
        val slip = avgSlippageR
        if (slip != null && kotlin.math.abs(slip) >= 0.005) {
            parts += if (slip > 0) "your fills %.2fR late on average".format(slip)
            else "your fills %.2fR better than the signal".format(-slip)
        }
        return parts.joinToString(" · ")
    }

    companion object {
        /** Below this many closed trades the journal refuses to call anything a track record. */
        const val MIN_CLOSED = 20

        /** |R| under this counts as breakeven, not a win or a loss. */
        const val BREAKEVEN_BAND = 0.05
    }
}

/** Stats for one grade (or the ungraded bucket) — so "grade A actually worked" can be checked. */
data class GradeStats(val grade: Grade?, val stats: JournalStats) {
    val label: String get() = grade?.name ?: "ungraded"
}

/** Stats for one symbol, so you can see which market your alerts suit. */
data class SymbolStats(val symbol: String, val stats: JournalStats)

/** M6 — the journal's maths, kept out of the UI so it can be tested on a plain JVM. */
object Journal {

    /**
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

    fun stats(events: List<FireEvent>): JournalStats {
        var taken = 0
        var skipped = 0
        var undecided = 0
        var open = 0
        var wins = 0
        var losses = 0
        var breakeven = 0
        var total = 0.0
        var best = 0.0
        var worst = 0.0
        var measured = 0
        var priced = 0
        var slipSum = 0.0
        var slipCount = 0
        for (e in events) {
            when (e.taken) {
                true -> {
                    taken++
                    if (e.exitPrice != null) measured++
                    fillSlippage(e)?.let {
                        priced++
                        slipSum += it
                        slipCount++
                    }
                    val r = e.outcomeR
                    if (r == null) {
                        open++
                    } else {
                        total += r
                        if (r > best) best = r
                        if (r < worst) worst = r
                        when {
                            r > JournalStats.BREAKEVEN_BAND -> wins++
                            r < -JournalStats.BREAKEVEN_BAND -> losses++
                            else -> breakeven++
                        }
                    }
                }
                false -> skipped++
                null -> undecided++
            }
        }
        return JournalStats(
            fired = events.size,
            taken = taken,
            skipped = skipped,
            undecided = undecided,
            open = open,
            wins = wins,
            losses = losses,
            breakeven = breakeven,
            totalR = total,
            bestR = best,
            worstR = worst,
            measured = measured,
            priced = priced,
            avgSlippageR = if (slipCount == 0) null else slipSum / slipCount,
        )
    }

    /** A, B, C in that order, then the ungraded bucket — only the buckets that actually fired. */
    fun byGrade(events: List<FireEvent>): List<GradeStats> {
        val buckets = LinkedHashMap<Grade?, List<FireEvent>>()
        for (g in Grade.entries) buckets[g] = events.filter { it.grade == g }
        val ungraded = events.filter { it.grade == null }
        if (ungraded.isNotEmpty()) buckets[null] = ungraded
        return buckets.filterValues { it.isNotEmpty() }.map { GradeStats(it.key, stats(it.value)) }
    }

    /** Symbols with the most fired alerts first, so the busiest market is at the top. */
    fun bySymbol(events: List<FireEvent>, limit: Int = 8): List<SymbolStats> =
        events.groupBy { it.symbol }
            .map { SymbolStats(it.key, stats(it.value)) }
            .sortedWith(compareByDescending<SymbolStats> { it.stats.fired }.thenBy { it.symbol })
            .take(limit)

    /**
     * How many alerts in a row ended at or better than breakeven (positive) or worse (negative),
     * newest first. Counts closed taken trades only.
     */
    fun streak(events: List<FireEvent>): Int {
        var n = 0
        for (e in events.sortedByDescending { it.closedAt }) {
            if (e.taken != true) continue
            val r = e.outcomeR ?: continue
            if (r >= -JournalStats.BREAKEVEN_BAND) {
                if (n < 0) break else n++
            } else {
                if (n > 0) break else n--
            }
        }
        return n
    }

    /** The alerts still waiting for an answer, oldest first — what the Journal screen nags about. */
    fun pending(events: List<FireEvent>, limit: Int = 50): List<FireEvent> =
        events.filter { it.taken == null || (it.taken == true && it.outcomeR == null) }
            .sortedBy { it.firedAt }
            .take(limit)
}
