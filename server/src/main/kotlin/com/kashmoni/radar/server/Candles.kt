package com.kashmoni.radar.server

import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.model.Candle
import com.kashmoni.radar.core.server.CandleReply
import com.kashmoni.radar.core.server.CandleWire
import com.kashmoni.radar.data.feed.MarketData
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/** A request the server can't answer (unknown market, bad timeframe) — the API turns it into a message. */
class CandleError(message: String) : Exception(message)

/**
 * v2.3 — bars for the chart tab, cached on the server.
 *
 * Why the server does this at all: the chart, "Scan markets" and the server-side alerts all read the
 * same bars here, so a bar can never be one price on the chart and another in an alert, and the phone
 * spends its data once per market instead of once per screen. The cache is deliberately short-lived —
 * a bar that has just closed should be visible within a minute, not a day.
 *
 * [fetch] is injected so the caching logic can be tested without a network.
 */
class CandleService(
    private val fetch: suspend (symbol: String, tfMin: Int, limit: Int) -> List<Candle>,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    /** How long a download is reused. Bars that close rarely are worth keeping longer. */
    private val ttlSec: (Int) -> Long = { tfMin -> minOf(300L, maxOf(20L, tfMin * 3L)) },
) {
    companion object {
        const val MIN_BARS = 50
        const val MAX_BARS = 1500
        const val DEFAULT_BARS = 400

        /** How long a failing feed is left alone before it is tried again. */
        private const val FAIL_COOL_OFF_SEC = 10L

        fun forMarket(market: MarketData) = CandleService(
            fetch = { symbol: String, tfMin: Int, limit: Int ->
                val instrument = Instruments.resolve(symbol) ?: throw CandleError("unknown market $symbol")
                market.candles(instrument, tfMin, limit = limit).candles
            },
        )
    }

    private class Cached(val at: Long, val reply: CandleReply)

    private val cache = ConcurrentHashMap<String, Cached>()
    private val failing = ConcurrentHashMap<String, Long>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * Newest [CandleReply] for one market and timeframe, oldest bar first, the last bar still forming.
     * Throws [CandleError] for a bad request, and the feed's own exception when the market data
     * source is down (after which the same request is answered from the cooldown for a few seconds).
     */
    suspend fun get(symbolRaw: String, tfRaw: String, barsRaw: Int?): CandleReply {
        val symbol = symbolRaw.trim().uppercase()
        if (symbol.isEmpty()) throw CandleError("symbol is required")
        val instrument = Instruments.resolve(symbol) ?: throw CandleError("unknown market '$symbolRaw'")
        val tfMin = CandleWire.tfMinutes(tfRaw)
            ?: throw CandleError("unknown timeframe '$tfRaw' — use M15, H1, H4, D1 or minutes")
        val bars = (barsRaw ?: DEFAULT_BARS).coerceIn(MIN_BARS, MAX_BARS)
        val key = "${instrument.symbol}|$tfMin|$bars"

        cached(key, tfMin)?.let { return it.copy(cached = true) }

        val lock = locks.getOrPut(key) { Mutex() }
        return lock.withLock {
            // a second request that queued behind this one gets the fresh download, not another one
            cached(key, tfMin)?.let { return@withLock it.copy(cached = true) }

            val t = now()
            val until = failing[key]
            if (until != null && t < until) throw CandleError("market data source is not answering — try again in ${until - t}s")

            val list = try {
                fetch(instrument.symbol, tfMin, bars)
            } catch (e: CandleError) {
                throw e
            } catch (e: Exception) {
                failing[key] = t + FAIL_COOL_OFF_SEC
                throw e
            }
            if (list.isEmpty()) throw CandleError("no bars for ${instrument.symbol} ${CandleWire.label(tfMin)}")
            failing.remove(key)

            val reply = CandleReply(
                symbol = instrument.symbol,
                tf = CandleWire.label(tfMin),
                tfMin = tfMin,
                at = t,
                cached = false,
                bars = list.takeLast(bars).map { CandleWire.toDto(it) },
            )
            cache[key] = Cached(t, reply)
            if (cache.size > 250) cache.entries.removeAll { t - it.value.at > 3600 }
            reply
        }
    }

    private fun cached(key: String, tfMin: Int): CandleReply? {
        val hit = cache[key] ?: return null
        return if (now() - hit.at < ttlSec(tfMin)) hit.reply else null
    }
}
