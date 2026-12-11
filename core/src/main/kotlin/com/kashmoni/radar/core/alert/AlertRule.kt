package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.core.plan.LevelSet
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How the conditions combine. */
@Serializable
enum class Match(val label: String) { ALL("all conditions (AND)"), ANY("any condition (OR)") }

/** When the alert is checked. */
@Serializable
enum class Trigger(val label: String) {
    /** On the bar that just closed — matches MT5's "new bar" behaviour. Default. */
    ON_CLOSE("on candle close"),
    /** On the bar that is still forming — fires as soon as it happens, at most once per bar. */
    INTRABAR("intra-candle"),
}

/** What the alert means for a trade — decides the alarm's title and vibration. */
@Serializable
enum class AlertDirection(val label: String, val prefix: String) {
    BUY("Buy", "🟢 BUY"), SELL("Sell", "🔴 SELL"), NONE("Just alert", "🔔")
}

/** App-wide preferences (alarm behaviour, Telegram copy, quiet hours). */
@Serializable
data class AppSettings(
    /** Re-ring an alarm you haven't stopped after this many minutes (0 = never). */
    val reRingMinutes: Int = 5,
    /** How long one ring lasts before it stops by itself. */
    val ringSeconds: Int = 60,
    val telegramToken: String = "",
    val telegramChatId: String = "",
    /** Quiet hours (phone's local time): alarms become silent notifications. from == to = off. */
    val quietFromHour: Int = 0,
    val quietToHour: Int = 0,
    /** News pause window around high-impact events, for alerts that ask for it. */
    val newsBeforeMin: Int = 15,
    val newsAfterMin: Int = 15,
    /** Notify when Bitcoin's 4h trend flips (EMA20 crosses EMA50). */
    val btcFlipAlert: Boolean = false,
    /** v1.19 — a quiet notification when an alert is one step from firing ("getting ready"). */
    val readyNotices: Boolean = true,
    /**
     * v1.21 — the timeframes this trader sets alerts on (minutes). The smallest is the fastest
     * Radar checks; fewer / bigger timeframes = less battery. null = not asked yet (match alerts).
     */
    val alertTfs: List<Int>? = null,
    // ---- v2.0 ----
    /** The first-run questions (markets, timeframes, notice) have been answered. */
    val onboarded: Boolean = false,
    /** Last known Pro state and its Play purchase token (so Pro works offline between checks). */
    val proCached: Boolean = false,
    val proToken: String = "",
    /** Server alerts (Pro): server address, this install's access token and id. */
    val serverUrl: String = "",
    val serverToken: String = "",
    val serverUserId: String = "",
    /** Run my alerts on the server (Telegram delivery). */
    val serverOn: Boolean = false,
    /** Also keep checking alerts on this phone while the server runs them (uses battery). */
    val phoneAlsoOn: Boolean = false,
    /** Newest server fire already copied into the Journal (epoch seconds). */
    val lastServerFire: Long = 0,
    /** Free plan: backtests used today (day number since 1970, count). */
    val backtestDay: Long = 0,
    val backtestCount: Int = 0,
    /** Trade-plan calculator: account balance and risk per trade. */
    val balance: Double = 0.0,
    val riskPct: Double = 1.0,
    /**
     * S5 — most markets one Scan sweep may run over. [ScanEngine.MARKET_CAP] is only the default:
     * a cold sweep is one request per market, so this is the user's dial, not the app's opinion.
     */
    val marketCap: Int = com.kashmoni.radar.core.strategy.ScanEngine.MARKET_CAP,
    /** S5 — the symbols you picked for the Scan screen's manual list (app keys, e.g. XAUUSD). */
    val scanManualSymbols: List<String> = emptyList(),
    /**
     * v1.12.0 — the markets you chose. Markets shows only these, and Scan only sweeps these.
     * null = never set (an install from before the watchlist): seeded once from your alerts.
     */
    val watchlist: List<String>? = null,
    /** v1.14 — how many candles Decide (and Scan, by default) backtests on. More = fewer "thin" verdicts. */
    val backtestBars: Int = 2000,
    /** v1.17 — Trend + Zone + Entry: entry timeframe (15 or 5 minutes), trigger, trend reading, target. */
    val tzeTfMin: Int = 15,
    /** v1.18 — trend chart for Trend + Zone + Entry (minutes); 1h by default. */
    val tzeTrendTfMin: Int = 60,
    /** v1.18 — the first-time "which timeframes do you trade?" question has been answered. */
    val tzeAsked: Boolean = false,
    val tzeEntry: EntryTrigger = EntryTrigger.CANDLE,
    val tzeTrend: TrendMode = TrendMode.STRUCTURE_EMA,
    val tzeTarget: TargetMode = TargetMode.FIXED_2R,
) {
    val telegramOn: Boolean get() = telegramToken.isNotBlank() && telegramChatId.isNotBlank()

    fun isQuiet(localHour: Int): Boolean = when {
        quietFromHour == quietToHour -> false
        quietFromHour < quietToHour -> localHour in quietFromHour until quietToHour
        else -> localHour >= quietFromHour || localHour < quietToHour      // e.g. 23 → 6
    }
}

/**
 * A saved alert. Everything the background engine needs, serialisable to JSON.
 *
 * [lastFiredBar] is the open time of the bar that last fired, so an alert never fires twice on the
 * same bar. With [repeat] = false the alert switches itself off after the first fire.
 */
@Serializable
data class AlertRule(
    val id: String,
    val name: String,
    val symbol: String,
    val timeframeMin: Int,
    val conditions: List<Condition>,
    val match: Match = Match.ALL,
    val trigger: Trigger = Trigger.ON_CLOSE,
    val repeat: Boolean = true,
    val cooldownMin: Int = 0,
    val enabled: Boolean = true,
    val createdAt: Long = 0,
    val lastFiredBar: Long = 0,
    val lastFiredAt: Long = 0,
    val fireCount: Int = 0,
    val direction: AlertDirection = AlertDirection.NONE,
    /** Ring like an alarm (full screen, alarm sound until stopped). Off = a normal notification. */
    val ring: Boolean = true,
    /** Must also hold on the last CLOSED bar of other timeframes (multi-timeframe confirmation). */
    val confirm: List<TfCondition> = emptyList(),
    /** Two-step alert: when not empty, [conditions] is step 1 and these must ALL hold within [step2WithinBars] bars after it. */
    val step2: List<Condition> = emptyList(),
    val step2WithinBars: Int = 12,
    /** Only fire when the signal grades at least this well (null = any grade). */
    val minGrade: Grade? = null,
    /** Stay silent around high-impact news for this symbol's currencies (window in settings). */
    val newsPause: Boolean = false,
    /**
     * When set this is not a chart alert at all: it watches whether a STRATEGY becomes available on
     * the market (SPEC §17.2). [conditions] is then empty and ignored, and the background engine
     * re-runs the market's strategies on every close of [timeframeMin] instead.
     */
    val watch: StrategyWatch? = null,
    /**
     * M7 — the strategy whose rules produced this alert, if any. It is what lets a fired alert carry
     * real levels: stop = stopAtr × ATR(14), target = targetR × that risk. Null for hand-built
     * condition alerts, which have no exit rule of their own.
     */
    val strategyId: String? = null,
) {
    /** A strategy watch — "tell me when a set-up appears here" — rather than a price condition. */
    val isWatch: Boolean get() = watch != null

    fun step1Summary(): String {
        val joiner = if (match == Match.ALL) " AND " else " OR "
        return conditions.joinToString(joiner) { it.describe() }
    }

    fun summary(): String = buildString {
        watch?.let { w ->
            append(if (w.anyStrategy) "Any strategy on this market" else "One strategy (" + w.strategyId + ")")
            append(" · ").append(w.level.label.lowercase())
            append(" · checked every ").append(Timeframe.of(timeframeMin).label).append(" close")
            append(" · ").append(w.bars).append("-bar evidence test")
            return@buildString
        }
        append(step1Summary())
        if (step2.isNotEmpty()) append(" → then within $step2WithinBars bars: ").append(step2.joinToString(" AND ") { it.describe() })
        confirm.forEach { append(" · ").append(it.describe()) }
    }
}

/** A condition checked on another timeframe's last closed bar. */
@Serializable
data class TfCondition(val timeframeMin: Int, val condition: Condition) {
    fun describe(): String = "[" + Timeframe.of(timeframeMin).label + "] " + condition.describe()
}

/** Signal quality: A = most confirmations agree, C = few. */
@Serializable
enum class Grade { A, B, C;
    /** A.atLeast(B) == true. */
    fun atLeast(min: Grade): Boolean = ordinal <= min.ordinal
}

/** One time an alert fired — the journal entry. */
@Serializable
data class FireEvent(
    val id: String,
    val direction: AlertDirection = AlertDirection.NONE,
    val alertId: String,
    val alertName: String,
    val symbol: String,
    val timeframeMin: Int,
    val barTime: Long,
    val firedAt: Long,
    val price: Double,
    val details: List<String>,
    val grade: Grade? = null,
    val gradeNotes: List<String> = emptyList(),
    /**
     * M6 journaling — did YOU take this trade? null = not answered yet (the entry is still waiting
     * on the Journal screen), true = took it, false = saw it and skipped it.
     */
    val taken: Boolean? = null,
    /** What the trade you took made or lost, in R (risk multiples). null = still open, not recorded. */
    val outcomeR: Double? = null,
    /** Your own note: why you took it, what you saw, what you'd do differently. */
    val note: String = "",
    /** When you recorded the result (epoch seconds). */
    val closedAt: Long = 0,
    /**
     * M7 — the levels this alert carried when it fired (entry, stop, target, in the market's own
     * units). null when no strategy stood behind the alert, or ATR(14) was not defined on the bar:
     * the app then says the levels are unavailable rather than making them up.
     */
    val levels: LevelSet? = null,
    /** M7 — the price YOU filled at. null = not recorded (the signal bar's close was assumed). */
    val entryPrice: Double? = null,
    /** M7 — where the trade ended: your own exit price, or the level the candles reached. */
    val exitPrice: Double? = null,
    /** M7 — how it ended when it was settled from candles: "stop" / "target" / "time" / "open". */
    val settledHow: String? = null,
    /**
     * v2.0 scoreboard — what the alert's OWN plan did (whether or not you took it), settled from the
     * candles after it fired: "target" / "stop" / "time", its R, and when. null = not settled yet.
     */
    val autoHow: String? = null,
    val autoR: Double? = null,
    val autoAt: Long = 0,
    /** v2.0 — fired by the Radar server (Pro) rather than this phone. */
    val fromServer: Boolean = false,
)

object AlertEvaluator {

    class Outcome(
        val fired: Boolean,
        val barTime: Long,
        val price: Double,
        /** Description of every condition and whether it held, e.g. "✓ RSI(14) crosses below 30". */
        val checks: List<Pair<String, Boolean>>,
        /** The bars the rule was judged on (closed bars for on-close alerts) — used for grading. */
        val series: CandleSeries? = null,
    ) {
        val firedDetails: List<String> get() = checks.filter { it.second }.map { it.first }
    }

    /**
     * Bars that are fully closed at [nowSec]. Feeds also deliver the bar that is still forming;
     * we drop it by time rather than by position so a feed that hasn't started the new bar yet
     * can't make us evaluate the wrong one.
     */
    fun closedBars(series: CandleSeries, nowSec: Long): CandleSeries {
        val tf = series.timeframeMinutes * 60L
        return CandleSeries(series.symbol, series.timeframeMinutes, series.candles.filter { it.timeSec + tf <= nowSec }, series.higher)
    }

    /**
     * Evaluates the rule without any de-duplication — used by "Test now" and by [evaluate].
     * [others] holds candles of the confirmation timeframes (key = minutes).
     */
    fun check(rule: AlertRule, series: CandleSeries, nowSec: Long, others: Map<Int, CandleSeries> = emptyMap()): Outcome? {
        val s = if (rule.trigger == Trigger.ON_CLOSE) closedBars(series, nowSec) else series
        if (s.size < 2 || rule.conditions.isEmpty()) return null
        val i = s.size - 1
        val checks = ArrayList<Pair<String, Boolean>>()
        val core: Boolean
        if (rule.step2.isEmpty()) {
            rule.conditions.forEach { checks += it.describe() to it.test(s, i) }
            core = if (rule.match == Match.ALL) checks.all { it.second } else checks.any { it.second }
        } else {
            val step1 = rule.conditions.map { it.signal(s) }
            fun step1At(j: Int) = if (rule.match == Match.ALL) step1.all { it[j] } else step1.any { it[j] }
            val from = maxOf(0, i - maxOf(0, rule.step2WithinBars))
            // a step-1 event is used once: bars at or before the last fire don't count again
            val hit = (i downTo from).firstOrNull { s.candles[it].timeSec > rule.lastFiredBar && step1At(it) }
            val ago = hit?.let { i - it }
            checks += ("Step 1: " + rule.step1Summary() + (ago?.let { if (it == 0) " (this bar)" else " ($it bars ago)" } ?: " (not in the last ${rule.step2WithinBars} bars)")) to (hit != null)
            val step2 = rule.step2.map { ("Step 2: " + it.describe()) to it.test(s, i) }
            checks += step2
            core = hit != null && step2.all { it.second }
        }
        var confirmed = true
        for (tc in rule.confirm) {
            val o = others[tc.timeframeMin]?.let { closedBars(it, nowSec) }
            val ok = o != null && o.size >= 2 && tc.condition.test(o, o.size - 1)
            checks += (tc.describe() + if (o == null) " (no data)" else "") to ok
            if (!ok) confirmed = false
        }
        return Outcome(core && confirmed, s.candles[i].timeSec, s.candles[i].close, checks, s)
    }

    /**
     * What the background engine calls. Returns an outcome only when the alert should fire NOW:
     * enabled, conditions met, not already fired on this bar, outside its cooldown.
     */
    fun evaluate(rule: AlertRule, series: CandleSeries, nowSec: Long, others: Map<Int, CandleSeries> = emptyMap()): Outcome? {
        if (!rule.enabled) return null
        if (!rule.repeat && rule.fireCount > 0) return null
        if (rule.cooldownMin > 0 && rule.lastFiredAt > 0 && nowSec - rule.lastFiredAt < rule.cooldownMin * 60L) return null
        val out = check(rule, series, nowSec, others) ?: return null
        if (!out.fired) return null
        if (out.barTime == rule.lastFiredBar) return null
        return out
    }

    /** The rule after it fired: remembers the bar, counts, and switches off one-shot alerts. */
    fun afterFire(rule: AlertRule, out: Outcome, nowSec: Long): AlertRule = rule.copy(
        lastFiredBar = out.barTime,
        lastFiredAt = nowSec,
        fireCount = rule.fireCount + 1,
        enabled = rule.enabled && rule.repeat,
    )
}

/** JSON settings shared by the stores, so saved alerts survive app updates. */
val RadarJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
    prettyPrint = false
}
