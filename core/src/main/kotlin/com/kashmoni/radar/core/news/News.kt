package com.kashmoni.radar.core.news

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.MarketClass
import kotlinx.serialization.Serializable

/** One economic-calendar event (ForexFactory weekly feed). [timeSec] is UTC. */
@Serializable
data class NewsEvent(
    val timeSec: Long,
    val currency: String,
    val title: String,
    val impact: String,
) {
    val high: Boolean get() = impact.equals("High", ignoreCase = true)
}

/**
 * The calendar the app currently knows (this week's events). The data layer fills it; alert
 * conditions and the news pause read it. Empty = unknown, so nothing is paused.
 */
object NewsCalendar {

    @Volatile
    var events: List<NewsEvent> = emptyList()

    @Volatile
    var loadedAt: Long = 0

    /**
     * Currencies whose news moves this symbol: EURUSD → EUR, USD; gold/silver and crypto → USD;
     * Deriv synthetics → none (they are random number generators, news can't move them).
     */
    fun currenciesOf(symbol: String): List<String> {
        val inst = Instruments.resolve(symbol)
        return when (inst?.market) {
            MarketClass.FOREX -> {
                val s = inst.symbol
                if (s.length >= 6) listOf(s.substring(0, 3), s.substring(3, 6)) else listOf("USD")
            }
            MarketClass.METALS, MarketClass.CRYPTO_SPOT, MarketClass.CRYPTO_FUT -> listOf("USD")
            MarketClass.INDICES -> listOf(inst.quoteCcy ?: "USD")
            MarketClass.SYNTHETICS, null -> emptyList()
        }
    }

    /** True when this market reacts to scheduled news (used for the news pause). */
    fun newsSensitive(symbol: String): Boolean {
        val m = Instruments.resolve(symbol)?.market
        return m == MarketClass.FOREX || m == MarketClass.METALS || m == MarketClass.INDICES
    }

    /** The first high-impact event for this symbol with [timeSec] in [event − before, event + after]. */
    fun near(symbol: String, timeSec: Long, beforeMin: Int, afterMin: Int, list: List<NewsEvent> = events): NewsEvent? {
        val cur = currenciesOf(symbol)
        if (cur.isEmpty()) return null
        return list.firstOrNull { e ->
            e.high && e.currency in cur && timeSec >= e.timeSec - beforeMin * 60L && timeSec <= e.timeSec + afterMin * 60L
        }
    }

    /** High-impact events still to come for these currencies (all currencies when [currencies] is null). */
    fun upcoming(nowSec: Long, withinHours: Int = 24, currencies: Collection<String>? = null, list: List<NewsEvent> = events): List<NewsEvent> =
        list.filter { it.high && it.timeSec >= nowSec - 30 * 60 && it.timeSec <= nowSec + withinHours * 3600L && (currencies == null || it.currency in currencies) }
            .sortedBy { it.timeSec }
}
