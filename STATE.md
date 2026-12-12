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
- **DERIV MARKET (waiting on the user): the screenshot market could not be identified.** Deriv's
  public feed (`wss://api.derivws.com/trading/v1/options/ws/public`, 95 symbols) carries **no Flip
  index at all**: `FLIP150` and `CBFLIP150` are not in `active_symbols` and `ticks_history` rejects
  them, so a Crash/Boom *Flip* cannot be plotted by Radar (it is MT5-only). Working Crash/Boom codes
  verified live: `CRASH150N`, `CRASH500`, `CRASH600`, `CRASH300N`, `BOOM300N`, `BOOM500`, `BOOM600`,
  `BOOM1000`, `CRASH1000`, `R_10` — most of them are **already** in `Instruments`. Ask the user for the
  exact name from their screenshot, then add one line with `synth("CODE", "Label")` (or
  `index(sym, label, derivCode, ccy)` for an index) in `core/.../market/Instruments.kt`, bump the
  version and rebuild.
- **DEVICE CHECK (user): install `~/storage/downloads/KashMoniRadar-2.5.0.apk`** and confirm (a) there
  is no Chart tab and no 📈 anywhere, (b) the 3m chip appears in the alert builder / markets / plan
  timeframes and behaves, (c) Decide opens on the market you last picked after a restart. Also still
  unverified from v2.3.x/2.4.0: basket-market bars vs the exchange, matrix row → alert/plan, and the 52
  basket alerts firing.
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
