"""M6 + S5 data patch: journaling on FireLogStore, user cap on MarketScanner.scan."""
import sys
from patch import patch

# ---------------------------------------------------------------- FireLogStore: journaling (M6)
patch(
    "data/src/main/kotlin/com/kashmoni/radar/data/store/Stores.kt",
    """    /** Newest first. */
    fun add(event: FireEvent) = update { list -> (listOf(event) + list).take(cap) }

    fun clear() = update { emptyList() }
}""",
    """    /** Newest first. */
    fun add(event: FireEvent) = update { list -> (listOf(event) + list).take(cap) }

    fun get(id: String): FireEvent? = items.value.firstOrNull { it.id == id }

    /** Replace one entry in place, keeping its position (so the list never reshuffles under you). */
    fun edit(id: String, transform: (FireEvent) -> FireEvent) = update { list ->
        list.map { if (it.id == id) transform(it) else it }
    }

    /**
     * M6 — record what you did about an alert. [taken] = null puts the entry back to unanswered,
     * which is allowed on purpose: a mis-tap must not become a fake trade record.
     */
    fun journal(
        id: String,
        taken: Boolean?,
        outcomeR: Double? = null,
        note: String? = null,
        at: Long = System.currentTimeMillis() / 1000,
    ) = edit(id) { e ->
        e.copy(
            taken = taken,
            outcomeR = if (taken == true) outcomeR else null,
            note = note ?: e.note,
            closedAt = if (taken == true && outcomeR != null) at else 0,
        )
    }

    /** M6 — the alerts still waiting for an answer, newest first. */
    fun pendingCount(): Int = items.value.count { it.taken == null }

    fun clear() = update { emptyList() }
}""",
)

# ---------------------------------------------------------------- MarketScanner: honour the user cap (S5)
patch(
    "data/src/main/kotlin/com/kashmoni/radar/data/engine/MarketScanner.kt",
    """        bars: Int = ScanEngine.DEFAULT_BARS,
        progress: ((String) -> Unit)? = null,
        stopped: () -> Boolean = { false },
    ): ScanResult {
        val list = instruments.take(ScanEngine.MARKET_CAP)""",
    """        bars: Int = ScanEngine.DEFAULT_BARS,
        cap: Int = ScanEngine.MARKET_CAP,
        progress: ((String) -> Unit)? = null,
        stopped: () -> Boolean = { false },
    ): ScanResult {
        val list = instruments.take(ScanEngine.cap(cap))""",
)

print("data patched")
