"""SPEC patch for M6 + S5: §9.5 journal, the M6 row, the S5 row."""
from patch import patch

S = "SPEC.md"

patch(S, """- Auto log of every fired alert: alert name, strategy, symbol, TF, direction, condition snapshot,
  price, server time + UTC, feed.
- Optional **\"I took it\"** on an alert → logs entry price, stop, target, then outcome
  (`target` / `stop` / `manual close @ price`) — gives per-strategy, per-symbol, per-session
  **real** win rate next to the backtest number.
- Filters: strategy, symbol, class, session, direction, date range. Export JSON/CSV.""",
"""- Auto log of every fired alert: alert name, strategy, symbol, TF, direction, condition snapshot,
  price, server time + UTC, feed.
- **\"I took it\"** (shipped in v1.9.0) — each fired alert can be answered *taken* / *skipped*, with the
  result in **R** (quick buttons, a typed value, or *still open*) and a free-text note. R rather than
  money, because that is what compares across symbols. Unanswered alerts are a first-class count
  (*unanswered*), never silently folded into the record.
- Derived record, all from the log itself: taken, skipped, unanswered, open, closed, win % over closed
  trades, expectancy in R, total R, best, worst, current streak; broken down by grade (A/B/C) and by
  symbol. Under `JournalStats.MIN_CLOSED = 20` closed trades the UI says the numbers are not evidence
  yet — the same bar `Ranker` uses. `Journal.stats/byGrade/bySymbol/streak/pending` are pure and unit
  tested.
- Badge on the Journal tab = alerts waiting for an answer. Export JSON/CSV; the CSV carries `taken`,
  `outcome_r`, `note`, `result_at`.
- Still open: filters by strategy/symbol/class/session/date range, and any automatic result detection
  (no order data, by design).""")

patch(S, """| **M6** | Journal + \"I took it\" + polish + release | signed release + v1.0.0 tag | 🔄 **mostly** — journal logs every fire with its grade and the conditions that were true; rolling release APK on `latest` (v1.7.0). Left: \"I took it\" journaling and the v1.0.0 tag |""",
"""| **M6** | Journal + \"I took it\" + polish + release | signed release + v1.0.0 tag | ✅ **done (v1.9.0)** — journal logs every fire with its grade and the conditions that were true, and each entry can be answered *taken / skipped* with a result in R (`Journal` + `JournalStats`, 9 core tests), a record header with a hard \"too few trades\" rule under 20 closed trades, breakdowns by grade and symbol, an unanswered badge on the Journal tab, and the new CSV columns. Rolling release APK on `latest`. The `v1.0.0` tag became **v1.9.0** — the app was long past 1.0 by the time journaling shipped |""")

patch(S, """| **S5** | **Scan markets** (one strategy × many markets) | the inverse of Decide: pick one strategy, rank every market by measured behaviour *and* by whether its live state fits — with the selection-bias and request-budget guards | ✅ **done (v1.8.0)** — `ScanEngine` + `ScanRow`/`ScanResult` (pure, 13 core tests), `MarketScanner` (one load per market, skip-on-error, 40-market cap, Stop), Scan markets screen in Tools with strategy/scope/bars pickers, per-row verdict and \"left out\" list. Every headline number carries its sample size; unproven samples sort last and are marked. Plan vs build in **§17.1** |""",
"""| **S5** | **Scan markets** (one strategy × many markets) | the inverse of Decide: pick one strategy, rank every market by measured behaviour *and* by whether its live state fits — with the selection-bias and request-budget guards | ✅ **done (v1.8.0)** — `ScanEngine` + `ScanRow`/`ScanResult` (pure, 13 core tests), `MarketScanner` (one load per market, skip-on-error, Stop), Scan markets screen in Tools with strategy/scope/bars pickers, per-row verdict and \"left out\" list. Every headline number carries its sample size; unproven samples sort last and are marked. Plan vs build in **§17.1** |
| **S5 inputs** | Scan scope and cap | the user picks which markets a sweep covers and how many | ✅ **done (v1.9.0)** — four scopes: **My alerts** (the symbols with an enabled alert — the watchlist the app already knows), **By session** (`ScanEngine.tradesIn`: forex/metals only in London/NY, crypto and synthetics around the clock; Tokyo not offered, no strategy is built for it), **Manual list** (`AppSettings.scanManualSymbols`, edited on the screen or in Settings), **Market class**. The 40-market cap moved out of the code into `AppSettings.marketCap` (10–100, clamped by `ScanEngine.cap`, surfaced in Settings › Scan) |""")

print("spec patched")
