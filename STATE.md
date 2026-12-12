# Kash Moni Radar — project state

Alerts-only trade companion (technical analysis + journal + risk tools). Kotlin/Compose, modules
`:core` (pure JVM engine) / `:data` (feeds) / `:app` (Android) / `:server` (JVM alert runner).
Repo: github.com/ibnusmanedoz/kash-moni-radar (public). Local clone on the phone:
`~/KashMoniProjects/kash-moni-radar`.

## Build / verify
- Locally (Termux, no Android SDK): `./gradlew :core:test` and `:server:test :server:compileKotlin`.
  Use `GRADLE_OPTS="-Xmx1400m" ./gradlew --no-daemon --max-workers=2
  -Pkotlin.compiler.execution.strategy=in-process --rerun-tasks --no-build-cache` — the default
  2 GB daemon gets OOM-killed on the phone mid-build.
- `:app` needs the Android SDK → only verifiable in GitHub Actions.
- CI: `.github/workflows/build.yml` runs `:core:test`, `:server:test :server:fatJar`,
  `:app:assembleRelease :app:bundleRelease`, publishes APK + PDFs to the rolling `latest` release.
- Never write to `/tmp` on Termux; use repo-local log files (they are gitignored via `*.log`).

## Version
- 2.5.3 (2026-12-12) — **analysis only, part 3: the structure-cycle rule.** The user's own idea
  (BOS/CHoCH → 0.618 discount entry → 2× add at the deeper level → stop at the protected low → 2R from
  the running average), simulated **one chart at a time** across 5m/15m/30m/1h/4h/1d and 8 markets
  (BTC/ETH/SOL/XRP Binance spot; XAU/XAG/RB100/RB200 Deriv), 8 variants, **63,519 cycles**. Report:
  `docs/reports/STRUCTURE_CYCLE_SCAN.md` + `~/storage/downloads/Structure-Cycle-Scan.pdf` (6 pp);
  tables `_logs/edgescan/cycle_detail|pooled|ab|best|retest.txt`; harness `tools/analysis/CycleScanTest.kt`
  (run from `_logs/edgescan`). New data: `tools/deriv_fetch.py big` (5m/30m/1d for the 4 Deriv markets)
  and `_logs/edgescan/fetch_extra2.py` (Binance mirror — Bybit/OKX DNS was dead that day; 1 y of 5m,
  2 y of 30m, 1000 d of 1d).
  **Result: nothing is positive on any chart except crypto 1h/4h with the 2× add (+0.17R/cycle ≈ $0.5/wk
  per market at $5 risk) and metals 30m retest+add (+0.14R, n=269, 1 y).** Three measured causes:
  (1) the 0.618 entry fills in only **2–3% of BOS events** (97% run away) → 0.1–0.6 cycles/wk on 1h/4h,
  and 2–3 cycles per market in 2.7 y on the daily; (2) spread per leg in leg-1 R = **crypto 0.70 (5m) /
  0.40 (15m) / 0.24 (30m) / 0.17 (1h) / 0.07 (4h) / 0.03 (1d)**, synthetics 1.06 at 5m; (3) a 2R target
  from a 0.382-leg stop needs ~40–45% wins and gets 30–45%. **The add itself is sound:** re-anchoring the
  target to the new average lifts the win rate 4–10 pts and improves the risk-normalised expectancy in
  9 of 12 usable rows; the literal OB-at-the-leg-base add is worthless (it sits on the stop, riskX≈1.05).
  Riding to the flip (no target) is worse everywhere except one RB200 outlier (n=47, 3 winners — not a
  result). Advice given: don't ship this rule; test the add on the 4h Donchian basket, and if structure
  entries are wanted use the retest (fills 3–4× more often) with an ATR stop.
- 2.5.3 (2026-12-12) — **analysis only, part 2: the 15m entry chart.** Same harness, every rule run at
  entry **M15 / trend H1** (the app's default), M15/H4 and H1/H4 on the same 20 markets and the same
  180-day window. Report: `_logs/edgescan/MTF_ENTRY_SCAN.md` + `~/storage/downloads/MTF-Entry-Chart-Costs.pdf`
  (5 pp); tables `mtf_report.txt` / `mtf_best.txt` / `mtf_stress.txt` / `mtf_quality.txt`; harness
  `MtfScanTest.kt` (in `_logs/edgescan`, not in the repo); 15m data fetched with
  `tools/deriv_fetch.py m15` (292 d, 20 markets) + `_logs/edgescan/fetch_m15.py` (Bybit, 375 d).
  **Result: every strategy is negative on a 15m entry chart in all four classes** (best row in the whole
  scan: `tze-flip` 15m/4h metals +0.03R/147, negative at 2x cost). The same rules at 1h are positive in
  metals (`h4-donchian` +0.38R/95, `vol-breakout` +0.52R/27) and forex (`h4-donchian` +0.24R/230). Cause
  is arithmetic, not the rules: cost in R = spread ÷ stop distance, and the stop shrinks with the chart
  (crypto 15m 0.19R ≈ $0.94 per trade at a $5 risk vs 0.04R ≈ $0.18 on 4h; forex 0.17R vs 0.04R).
  **Action for the user: never alert on 15m; 1h minimum, 4h for crypto.** The app still ships
  `TzeOptions(entryTf = M15, trendTf = H1)` — the losing configuration (one-line fix, not yet made).
- 2.5.3 (2026-12-12) — **analysis only, no product change:** market-class backtest (crypto / metals /
  forex / Deriv synthetics) of the whole catalogue with the app's own `Backtester`. Report:
  `~/KashMoniProjects/_logs/edgescan/MARKET_CLASS_SCAN.md` + `Market-Class-Backtest.pdf` (7 pp, also in
  `~/storage/downloads/`), tables in `market_report.txt` / `market_matrix.txt` / `market_best.txt` /
  `market_quality.txt` / `market_sensitivity.txt`, harness `MarketScanTest.kt` (kept in `_logs/edgescan`,
  not in the repo). Headlines: metals best (4h Donchian @1h +0.45R/119, Gold-Silver Trend @4h +0.37R/146
  — stable across halves and 3x cost), crypto only at 4h (+0.20R/1155), forex nothing (best +0.03R),
  synthetics flat-to-negative for trend rules (−0.09R Donchian) but Range Break indices + stochastic-zone
  +1.07R/442 (83 d of 1h data — forward test only). Added `tools/deriv_fetch.py` (Deriv candles →
  edgescan CSVs; the live endpoint is `wss://api.derivws.com/trading/v1/options/ws/public`, old
  `ws.derivws.com/v3` is dead, 2000 bars/request, ~1 yr floor, `ticks_history_expensive` rate limit).
- 2.5.3 / versionCode 43 (2026-12-12) — **"Pick a strategy" from a market row.** The read sheet that
  opens when you tap a market on the Markets tab now has three actions: **New alert** (unchanged),
  **Pick a strategy** and **Plan a trade** (+ tap outside to close). **Pick a strategy** switches to the
  **Decide** tab already pointed at that market. Wiring: `MarketsScreen` gained `onDecide: (String) -> Unit`
  and its buttons became one `Column` + `FlowRow` block (they used to be a `Button` confirm + a `Row`
  dismiss, and the dialog's own flow decided the wrapping — three actions needed a layout we control);
  `MainActivity` holds a one-shot `decideFor` state and the callback sets it and `tab = Tab.Decide`;
  `DecideScreen` gained `focusSymbol`/`onFocusConsumed` — it initialises `symbol` from `focusSymbol`,
  writes it to `AppSettings.decideSymbol` (so Decide's "last market" memory stays honest) and calls
  `onFocusConsumed()` so a later visit does not snap back to the old market. Verified in CI run
  48939331333 **green**; APK 7,755,956 B on the rolling `latest` release (sha256 `4070573c…e199b`,
  versionName `2.5.3`, `"Pick a strategy"` present in classes2.dex) and copied to the phone as
  `~/storage/downloads/KashMoniRadar-2.5.3.apk` (media-scanned). GUIDE §3.1 + FAQ + README updated,
  manual PDF rebuilt (28 pp, v2.5.3). **No server change.**
- 2.5.2 / versionCode 42 (2026-12-12) — **"delete all alerts" in one tap.** The Alerts tab's status
  line ends in a **⋮** (`DropdownMenu`/`DropdownMenuItem`, `Icons.Filled.MoreVert`) with
  **Delete all *n* alerts**; shown only when the list is not empty. It opens an `AlertDialog` that
  states the count and what survives (fired-alert history, journal entries and the scoreboard are kept;
  the server is told to stop running them; watchlist/settings untouched; `Settings → Backup` can export
  a copy first). Confirming runs `Radar.alerts.deleteAll()` (new one-liner in
  `data/store/Stores.kt`), `Radar.engine.reset()` and `RadarService.stop(context)` when
  `RadarService.isRunning`, so nothing keeps waking the phone. Requested because one tap on Decide
  creates 52 basket alerts and undoing that 52 times is not reasonable. **No server change.** App
  module verified by CI run 48937972698 **green**; APK 7,755,956 B on the rolling `latest` release
  (sha256 `b8b88aa5…ab473c`, versionName `2.5.2` from the manifest string pool) and copied to the
  phone as `~/storage/downloads/KashMoniRadar-2.5.2.apk` (media-scanned). GUIDE §3.4 + FAQ + README
  changelog updated, manual PDF rebuilt (28 pp, v2.5.2). `:core:test` untouched (184 tests).
- 2.5.1 / versionCode 41 (2026-12-12) — **two fixes from a phone report.** (1) The **Markets tab could
  not be scrolled**: `GettingReady()` was called in the outer `Column` above the `LazyColumn`, so on a
  day with 24 "getting ready" rows the card was taller than the screen and the list was squeezed to
  zero height. It is now the first `item(key = "getting-ready")` *inside* the list and starts
  **collapsed** (`GettingReady(defaultOpen: Boolean = false)`, one preview line
  `BTCUSDT.P, ETHUSDT.P, SOLUSDT.P +21 more` + "Show list (24)"/"Hide list"); `AlertsScreen` passes
  `defaultOpen = true` so the Alerts tab is unchanged. (2) **Boom 150 / Crash 150** (`BOOM150N`,
  `CRASH150N`) added to `Instruments`, completing the spike family at 150/300/500/600/900/1000. New
  core test `everyBoomAndCrashSizeIsWatchable` (also asserts no `FLIP` symbol is ever listed).
  **184 core tests green**; CI run 48936893034 green; docs + manual PDF (27 pp, v2.5.1) updated.
- 2.5.0 / versionCode 40 (2026-12-12) — **no charts at all, a 3-minute timeframe, and Decide
  remembers the market you picked.** The Chart tab, `ui/ChartScreen.kt` and `ui/Charts.kt` are gone,
  and the per-alert / per-setup chart sheets with them (`JournalScreen`, `StrategiesScreen`,
  `GettingReady` no longer open a chart); new `ui/Equity.kt` keeps the backtest equity curve, the one
  drawing left in the app. `core/chart/Plots.kt` + `PlotsTest` stay in the tree uncalled, so a chart
  can return without redoing the indicator arithmetic. `Timeframe.M3` (`3m`, 180 s) joins the enum
  (Binance `3m`, Bybit `3`, Deriv granularity `180` — all three verified against the live feeds),
  `ENTRY_TFS` gains it, and the trend/entry pairing offers M3 under 15m/30m/1h. `AppSettings.decideSymbol`
  (app key, default XAUUSD) is written whenever you pick a market on Decide and read when the screen
  loads. New `InstrumentsTest` case covers the enum, the lists and the pair rules. `:core:test` **183
  green** locally; app module verified by CI run 48932525062 (green).
- 2.4.0 / versionCode 39 (2026-12-11) — full chart: every condition-readable indicator is a named plot
  (`core/.../chart/Plots.kt`, 13 `PlotsTest` cases). Superseded by 2.5.0, which removed the chart UI
  again; the plot catalogue itself is still in the tree.
- 2.3.1 / versionCode 38 (2026-12-11) — chart cache keyed by market+tf, metal symbols answer to the
  Bybit spelling (XAUUSDT). Commits 276a2f8 + 7c4ad4d, CI run 48801183315 **green** (all steps).
  APK 7,805,104 B on the rolling `latest` release + `~/storage/downloads/KashMoniRadar-2.3.1.apk`
  (versionName 2.3.1 in the manifest string pool). Server redeployed to 7c4ad4d (`update.sh` →
  "Radar server updated to 7c4ad4d", systemctl active, `/health` ok). **Not yet exercised on device.**
- 2.3.0 / versionCode 37 (2026-12-11) — Chart tab + `/v1/candles`. CI run 48797467319 green (all 13
  jobs), APK 2.3.0 on the `latest` release + `~/storage/downloads/KashMoniRadar-2.3.0.apk`
  (versionCode 37 verified). Server redeployed to 0582c0d; `/v1/candles` verified live against Bybit.
- 2.2.1 / versionCode 36 (2026-12-11) — basket one-tap alerts (52 rules).
- 2.2.0 / versionCode 35 (2026-12-11) — trend basket + Bybit gold/silver feed + measured 4h
  Donchian exits. CI green, APK on the rolling `latest` release.
- 2.1.0 / versionCode 34 (2026-12-11). **Live**: CI run 86 green, APK 7,739,572 B on the rolling
  `latest` release (verified versionName 2.1.0 inside the APK). Copy on the phone:
  `~/storage/downloads/KashMoniRadar-2.1.0.apk`.
- Server: droplet 134.209.20.82 (sslip.io, `ssh vps`) — **now running commit 807290c (v2.5.0)**,
  redeployed 2026-12-12. Journal says "server alerts free"; `RADAR_BETA` was removed from
  `/etc/radar/radar.env` (backup `/root/radar.env.bak-*`). Deploy =
  `ssh vps bash /opt/radar/dist/update.sh`.

## Recent changes (newest first)
- 2026-12-12 — **v2.5.3 shipped (commit 53d1886, CI 48939331333 green): "Pick a strategy" on a market
  row.** User sent a screenshot of the market read sheet (CRASH300N · 15m, with New alert / Plan a
  trade / Close) and asked for an option that goes straight to Decide for that market. Done as
  described in the Version entry. Not yet seen on a device — the button layout (a `FlowRow` of three
  actions under the primary button) is the part to eyeball first; if it looks cramped, the quick
  fallback is dropping the redundant **Close** text button, since tapping outside already closes it.
- 2026-12-12 — **v2.5.2 shipped (commit d957b3f, CI 48937972698 green): delete all alerts.** User asked
  for a bulk delete on the Alerts page ("sometimes I want to delete bulk alerts"). Added
  `AlertStore.deleteAll()` and a ⋮ menu on the Alerts status line (see the Version entry for the full
  detail and the exact confirmation wording). No server redeploy needed. APK copied to
  `~/storage/downloads/KashMoniRadar-2.5.2.apk`. Docs: GUIDE §3.4 paragraph, FAQ Q&A, README row, PDF.
  Note for future edits: `docs/GUIDE.md`/`FAQ.md` are rendered with NotoSerif, which has **no glyph**
  for ⋮ or 🗑 — write "three-dot menu" / "delete icon" in docs prose, or the PDF shows blanks.
- 2026-12-12 — **v2.5.1 shipped (commit ebac3b5, CI 48936893034 green).** Markets-tab scroll bug fixed
  (Getting ready is now an item inside the list and collapsed by default — see the Version entry) and
  Boom/Crash 150 added. APK 7,755,956 B on the rolling `latest` release (sha256 `08e76298…4de100`,
  versionName `2.5.1` read from the manifest string pool) and copied to the phone as
  `~/storage/downloads/KashMoniRadar-2.5.1.apk` (media-scanned). README changelog row, GUIDE §3.1
  ("Getting ready" placement), FAQ ("Can I watch the new Crash Boom Flip indices?" → no, with the
  reason), SPEC market table and the manual PDF all updated. Server untouched (server code unchanged).
- 2026-12-12 — **v2.5.0 shipped: charts removed, 3m added, Decide remembers the market.** Commit
  807290c, CI run 48932525062 **green** (`:core:test` 183, `:server:test`, `:app:assembleRelease`,
  `:app:bundleRelease`). APK 7,755,956 B published to the rolling `latest` release and copied to the
  phone as `~/storage/downloads/KashMoniRadar-2.5.0.apk` (2.5.0 read out of the manifest string pool,
  media-scanned). Server redeployed: `ssh vps 'bash /opt/radar/dist/update.sh'` → "Radar server
  updated to 807290c". Docs: GUIDE §18 rewritten as "No charts — by choice", FAQ swapped the
  chart/indicator Q&A for "what does Radar show instead", SPEC §9.4/§11/§20 + README changelog updated,
  manual PDF rebuilt (27 pages, v2.5.0) and republished by CI. New `tools/deriv_symbols.py`,
  `deriv_probe.py`, `deriv_paths.py` (+ cached `deriv_active_symbols.json`) — the helpers used to check
  a Deriv market before adding it. **Not yet exercised on device.**
- 2026-12-11 — **v2.4.0: "full chart / all indicators".** `Plots.kt` maps every indicator a
  `Condition` can read to a plottable series, addressed by an id that encodes its parameters
  (`ma.ema.200`, `rsi.21`, `macd.12.26.9`), so an off-catalogue parameter a user's alert uses still
  gets its own honest line instead of a stand-in. `ChartScreen` gained a grouped indicator picker
  (`PlotPickerDialog`, `AUTO_PLOTS = "auto"`, `suggestedIds` from the chosen `Candidate`'s
  LONG/SHORT condition list) and per-pane legends, dashed levels and trigger dots. `docs/GUIDE.md`
  gained section 18 (chart + picker); the old section 18 renumbered to 19. Also fixed a missing
  `PlotLine` import caught by a local symbol audit (`:app` is CI-only, so the audit matters).
  **Shipped 2026-12-11: commit ad85588, CI run 48814884573 green** (`:core:test`, `:server:test`,
  `:app:assembleRelease`, `:app:bundleRelease`). APK 7,837,876 B (sha256 153b3e8e…) published to the
  rolling `latest` release and copied to the phone as `~/storage/downloads/KashMoniRadar-2.4.0.apk`
  (manifest string pool reads 2.4.0, media-scanned). Server `ssh vps 'bash /opt/radar/dist/update.sh'`
  → "Radar server updated to ad85588", `radar.service` active, log: "Radar server on 127.0.0.1:8787 ·
  bot @KashMoniRadarBot · 1 users". Docs: GUIDE §18 + FAQ rebuilt into the 27-page manual PDF.
- 2026-12-11 — **v2.3.1: two fixes found while exercising `/v1/candles` live.** (1) `ui/ChartScreen.kt`
  kept its bar cache keyed by timeframe only, so after switching market the chart drew the PREVIOUS
  market's candles and the selected strategy's levels could be measured on them; now a file-private
  `BarCache` keyed `symbol|tf` with an 8-entry LRU. (2) `Instruments.resolve` also answers to the
  exchange's own symbol for Bybit-feed instruments (`byExchangeSymbol`), so `XAUUSDT` / `XAGUSDT` /
  `XAUTUSDT` resolve to the `.P` catalogue entries — before this, only the `.P` spelling worked in the
  candles endpoint, a hand-typed watchlist row and the manual scan list. Crypto is deliberately
  untouched: a plain `BTCUSDT` is still spot. New `core/.../market/InstrumentsTest.kt` (4 tests);
  `:core:test` **169 green** locally. App module verified by CI only.
  Live check of `/v1/candles` (server 0582c0d): all **26** trend-basket markets return 400 bars, and
  `XAUUSDT.P` H4 matched Bybit's `kline` exactly (o/h/l/c/v) — the earlier "XAUUSDT invalid" scare was
  a wrong symbol on my side, not a bug in the feed.
- 2026-12-11 — **v2.3.0: the Chart tab.** Six tabs now (Journal kept, Chart inserted after Decide).
  Server: `core/server/ServerApi.kt` (`CandleDto`/`CandleReply`/`CandleWire.tfMinutes|label|toDto|toCandle`),
  `server/Candles.kt` (`CandleService`: 20 s–5 min TTL per tf, 250-entry cap, 10 s failure cooldown,
  injected `fetch` so it is testable) and a **public** `GET /v1/candles?symbol=&tf=&n=400` in
  `server/Api.kt` (no token — market data only). App: `ui/ChartScreen.kt` (plain Compose `Canvas`,
  no charting lib — a lib would break the CI-only `:app` build), `ui/MarketPlan.kt`
  (`DecideState`/`analyse` moved out of DecideScreen so both tabs share them, plus `ChartBars`/
  `chartBars()` = server first, exchange fallback), `ui/RadarIcons.kt` (hand-drawn candles icon;
  no material-icons-extended dep), `Radar.serverCandles()`, `ServerClient.candles()`.
  Design: strategy levels are ALWAYS computed on the strategy's OWN timeframe (4h Donchian stays 4h
  while you look at 15m), lower pane = volume + ATR only, one shared `priceRange()` for drawing,
  gestures, crosshair and long-press. One bar cache entry per timeframe opened this session.
  `:core:test` + `:server:test` 174 green locally; app module verified by CI only.
- 2026-12-11 — **v2.2.1: the basket creates real alerts.** `strategyAlertRule()` (DecideScreen.kt)
  builds the same rule the scanner offers (ON_CLOSE, repeat, cooldown = trendTf, strategy levels)
  without a Candidate; `alertFromStrategy` now delegates to it. `BasketWatchCard` → `BasketAlertCard`
  (WatchUi.kt): creates 52 rules (26 basket markets × LONG/SHORT, ids `basket-h4-donchian-<sym>-L|S`
  so taps are idempotent), shows a "Remove all 52" button once they exist, and adds every market to
  the watchlist. App module verified by CI only.
- 2026-12-11 — **v2.2.0: the trend basket.** `Instruments`: new `FeedId.BYBIT`, `metalPerp()` and 16
  new catalogue entries — Bybit's `XAUUSDT.P` / `XAGUSDT.P` / `XAUTUSDT.P` (MarketClass.METALS, fed
  by Bybit) plus 13 crypto perps (DOT, LTC, ATOM, NEAR, AAVE, ENA, ALGO, UMA, STRK, HYPE, ZEC,
  1000PEPE, WOO); `Instruments.trendBasket` = the 26 measured markets. `Feeds.kt`: BYBIT branch
  (Bybit perps first, Binance futures as back-up) + a "Bybit · XAUUSDT perp (gold)" feed-health
  check. `Backtester.costPct(inst)` charges exchange fees (0.10%) for Bybit-fed instruments;
  `Levels.fromStrategy` takes an optional `costPct`; `AlertEngine` passes it. `ScanEngine.tradesIn(inst)`
  treats a Bybit metal perp as 24/7 (session scans no longer skip gold on weekends).
  `Strategies`: `h4-donchian` now 1.5xATR stop / 5R target / 160 bars (was 2.0 / 3R / 60) — the
  measured best of the Dec 2026 edge scan. UI: "+ Trend basket (26 markets)" in the watchlist dialog
  (ScanScreen) and a `BasketWatchCard` on Decide that saves one stable-id strategy watch per market.
  `:core:test` 161 green locally; app module verified by CI.
- 2026-12-11 — **v2.1.0: Google Play payment removed.** Deleted `billing/Billing.kt`,
  `ui/ProSheet.kt`, `ui/ProSettings.kt` (cards moved to new `ui/ServerSettings.kt`),
  `server/PlayVerifier.kt`, the `/v1/pro` endpoint and all Pro fields in `AlertRule`/`AppSettings`/
  `User`. Server alerts and phone alerts are both free; `Runner.eligible()` = active + Telegram
  connected. Play Billing dependency dropped from `app/build.gradle.kts` and `libs.versions.toml`.
  `:core:test`, `:server:test`, `:server:compileKotlin` all green locally; app module verified by CI.
- 2026-12-08 — v2.0.0 server alerts, v1.10.x trend meter/journal/plan work (see README changelog).

## Known problems
- `MeReply.proUntil` is kept (defaulted to 0) on purpose so 2.0.x builds still parse `/v1/me`.
- The app module has no local compile check; watch the CI run after every push.

## Next steps / pending
- **OPEN (asked 2026-12-12): run the two follow-up simulations?** (a) retest entry + 1.5×ATR stop +
  2R target (the structure idea with the Donchian basket's stop), and (b) the pullback add on the 4h
  Donchian basket — the only mechanic from the structure scan that measured positive per unit of risk.
- **DERIV FLIP INDICES — closed as "cannot be done".** The user's screenshot showed MT5's *Crash Boom
  Flip* folder (Flip 150/300/500/1000, new on Deriv). They are **not on the public feed**: the live
  `active_symbols` list is 95 symbols with no `FLIP*`, `ticks_history` rejects `FLIP150`, `FLIP300`,
  `FLIP500`, `FLIP1000`, `CBFLIP*` and `FLIP*N` (re-tested 2026-12-12), and the legacy
  `ws.derivws.com/websockets/v3` endpoint now answers HTTP 520. They are MT5/cTrader/Deriv-Trader only,
  so Radar has no prices to read. The nearest watchable substitute is Boom/Crash at the same tick size
  (150/300/500/600/900/1000, all now in the catalogue). If the user ever insists on Flip itself the only
  route is **cTrader's Open API** (OAuth app + their cTrader account, protobuf) — a real project, not a
  quick add; nothing has been started on it.
- **DEVICE CHECK (user): install `~/storage/downloads/KashMoniRadar-2.5.3.apk`** and confirm (a) tapping
  a market shows the sheet with **Pick a strategy** and that it lands on the Decide tab already showing
  that market (and still shows it after leaving and returning to the tab), (b) the Alerts tab's ⋮ →
  "Delete all *n* alerts" clears the list, (c) the Markets tab scrolls and "Getting ready" is collapsed,
  (d) Boom 150 / Crash 150 are in the market list and the alert builder, (e) v2.5.0 checks hold: no
  Chart tab, the 3m chip works, Decide opens on the last market picked after a restart. Still
  unverified from v2.3.x/2.4.0: basket-market bars vs the exchange, matrix row → alert/plan, and the 52
  basket alerts firing.
- Superseded device-check APKs still on disk: `~/storage/downloads/KashMoniRadar-2.5.2.apk` (delete-all)
  and `KashMoniRadar-2.5.1.apk` (Markets scroll + Boom/Crash 150). Both checks are folded into the
  2.5.3 list above, so a fresh sideload of 2.5.3 covers everything.
- OPEN QUESTION to the user (asked 2026-12-12, unanswered): whether to drop the "Getting ready" card
  from the Markets tab entirely (it would stay on Alerts) — a one-line change in `MarketsScreen.kt`.
- Edge scan is closed (3 rounds, `~/KashMoniProjects/_logs/edgescan/CONCLUSION.md`): fixed 5R beats
  trailing exits, pyramiding is a wash, and picking only the strongest breakouts per week is clearly
  worse (−0.17R vs +0.15R) — take every signal. Nothing further planned unless the user asks.
- v2.2.0 APK verified and copied to the phone: `~/storage/downloads/KashMoniRadar-2.2.0.apk`
  (7,755,952 B, versionName 2.2.0 read out of the manifest string pool).
- USER: in Play Console remove the `radar_pro_monthly` subscription + IAP declaration and decide
  what to do about existing subscribers (cancel / refund).
- USER: move `GITHUB_TOKEN` out of `~/.bashrc` into `~/.kashmoni/secrets.env`.
- Done 2026-12-11: droplet redeployed to 2.1.0 and the old Play env vars retired.
- Check Play Console > Monetise: the `radar_pro_monthly` product must be gone before the next
  bundle upload, or Play review will still ask for the billing declaration.
