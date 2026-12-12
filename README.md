# Kash Moni Radar

**Know the setup before the move.**

An Android **trade companion** for one trader who trades everything — crypto (spot + futures),
forex, Deriv synthetics and metals (gold, silver), long and short.

It alerts. It does not trade.

- 🔔 **Price and indicator alerts** that fire reliably in the background — candle-close or
  intra-candle, one or many conditions combined (`(RSI < 30 AND %K crosses %D) OR price > 200`).
- 🎯 **Strategy selection** — 14 built-in strategies, long + short, automatically ranked against the
  live market condition (trend · volatility · session · higher-timeframe bias · BTC filter). The app
  tells you *which* strategy fits the symbol in front of you right now, backed by a backtest on that
  exact symbol, and pre-fills an alert for it.
- 🔭 **Scan markets** — the inverse of strategy selection: name *one* strategy and get every market
  ranked by how it actually behaves there (trades, win %, expectancy in R, total R, profit factor, max
  drawdown) *and* by whether the current state fits. Sorted evidence-first, always with its sample
  size, never hiding the denominator behind a winner.
- 👀 **Strategy watch** — "tell me when a set-up appears here": a condition-free alert that re-checks
  one market's strategies each candle close and speaks only when something is finally there (either
  *fits now*, or *has enough evidence*). For the market that has nothing today.
- 📶 **Trend glyph in the Markets list** — four ascending signal bars per row: how many stand up is how
  hard the market is moving, the colour is which way, `ADX 31` beside it is the reading itself. Drawn
  through a curve that spreads 20/25 (Radar's own weak and strong lines) apart instead of a flat
  `adx/100`; a market with not enough bars yet draws dashed bars, so "no reading" can never pass for
  "flat". Markets list only, and never fed into the ranking or an alert.
- 🧩 **Manual mode** — never limited to presets: build any indicator combination you'd set on MT5.
- 📐 **Levels on every alert** — an alert that comes from a strategy rings with the stop and target its
  own exit rules produce (`SL 2646.80 · TP 2656.40 · risk 320 pts · R:R 2.0`), in points/pips and as a %
  of price. The journal then asks for the price you *actually* filled at, redraws the risk and R:R from
  it, and can settle the trade from the candles after the alert instead of asking you to remember.
- 🧮 **Trade plan** — entry, stop, target in R and position size from your risk %, a "it already ran, don't chase" check, and a one-tap alert left at the entry. The app still never places the order.
- 📅 **News calendar** — this week's high-impact events, which of your alerts go quiet around them, and the live pause window.
- 💾 **Backup & restore** — alerts + settings to a JSON file for the next phone, journal as CSV.
- 📏 **MT5 parity** — indicators use MT5's formulas and MT5's default parameters, with a per-symbol
  server-time offset so session logic and day boundaries match your MT5 charts.
- 🚫 **No auto-trading, no order execution, no API keys, no account linking.** Public market data only.

![icon](assets/icon/icon-preview.png)

---

## Documentation

| Document | Contents |
|---|---|
| [`SPEC.md`](SPEC.md) | the full specification: markets, MT5 indicator parity, condition engine, strategy catalog, ranking algorithm, alert engine, screens, data layer, stack, CI, milestones |
| [`spec/strategies.json`](spec/strategies.json) | machine-readable strategy catalog (tags, parameters, rules, exits, meta-rules, ranking weights) |
| [`assets/icon/README.md`](assets/icon/README.md) | icon set + how the Android resources are generated |

## Identity

| Item | Value |
|---|---|
| Name | Kash Moni Radar |
| Tagline | Know the setup before the move. |
| Package | `com.kashmoni.radar` |
| Accents | radar gold `#E8B84B` · signal teal `#2ED3C6` · background `#0E1418` |
| Notification channel | `radar.alerts` · service `RadarService` |

## Repo layout

```
SPEC.md                     full specification
spec/strategies.json        strategy catalog (machine-readable)

core/                       :core  — pure Kotlin/JVM: indicators, conditions, strategy rules
core/src/test/…             MT5 parity gate (runs in CI on every push)
data/                       :data  — feeds, candle store, alert persistence (M3+)
app/                        :app   — Compose UI, notifications, alert scheduler
app/src/main/res/mipmap-*/  the icon set, ready to use

assets/icon/                master art + generated icon set + alternates
assets/android-res/         the generated mipmaps (source of app/src/main/res/mipmap-*)
tools/make_icons.py         regenerates every icon asset
tools/icon_preview.py       rebuilds the icon contact sheet
tools/gen_reference_values.py  independent MT5 reference values for the parity tests
tools/kt_scan.py            cheap Kotlin sanity guard: strip comments/strings, then check every
                            bracket and quote balances (catches mangled edits in app code, which
                            cannot be compiled on the phone — no Android SDK here)

.github/workflows/build.yml core tests → signed APK → rolling "latest" release
```

## Install on the phone

1. Open **https://github.com/ibnusmanedoz/kash-moni-radar/releases/latest**
2. Download **KashMoniRadar.apk** (≈7.5 MB, currently v2.2.1)
3. Open it — Android asks once to allow installing from this source. Done.

Every build is signed with the same key, so a newer APK installs straight over the old one — no
uninstalling, no lost alerts. Package `com.kashmoni.radar` (the old LazyTrader app is a different
package, so both can live on the phone side by side).

## Build

**Nothing to install locally — CI does it.** Every push to `main` runs:

```bash
./gradlew :core:test          # MT5 parity gate: fails if an indicator drifts from MT5
./gradlew :app:assembleRelease
```

then publishes the APK to the rolling [`latest` release](https://github.com/ibnusmanedoz/kash-moni-radar/releases/latest)
and as a workflow artifact. Runs take ~1–2 minutes when the Gradle cache is warm.

Before pushing changes to `app/` or `data/`, run the free local guard — those two modules need the
Android SDK, so a typo in a string would otherwise cost a CI round-trip:

```bash
python3 tools/kt_scan.py          # 66 files, bracket + quote balance, ~0.3 s
```

To build locally you need JDK 17 + the Android SDK (compileSdk 35):

```bash
./gradlew :core:test              # works with just a JDK — no Android SDK needed
./gradlew :app:assembleDebug      # needs ANDROID_HOME / local.properties
```

`local.properties` (path to the SDK) is gitignored, as are all keystores.

## Documentation

| File | What it is |
|---|---|
| `docs/GUIDE.md` | The user guide — every screen, alert type, tool and limit, written to match the shipped code. |
| `docs/FAQ.md` | 100+ questions grouped by task: install, permissions/battery, feeds, strategies, alerts, scan, watches, plan/news/backup, honesty, plus a troubleshooting table. |
| `docs/KashMoniRadar-Manual-and-FAQ.pdf` | Both of the above as one printable PDF (27 pages, cover + contents). Also attached to the rolling release. |
| `docs/money-guide/` | Source Markdown for the money guide (nine parts: reality check, risk maths, small accounts, prop firms, app-to-money mapping, playbooks, FAQ). |
| `docs/KashMoniRadar-Money-Guide.pdf` | **How to Make Money** — 41 pages on position sizing, expectancy, drawdowns, small-account reality, prop-firm evaluations, routines and anti-patterns. Also attached to the rolling release. |
| `docs/prop-guide/` | Source Markdown for the prop firm playbook (seven parts: market filters, firm shortlist, pass-rate maths, evaluation protocol, after the payout, FAQ/sources/formulas). |
| `docs/KashMoniRadar-Prop-Firm-Playbook.pdf` | **The Prop Firm Playbook** — 31 pages: which firms this app can actually trade, the 14-strategy legality map, Monte Carlo pass rates under real firm limits, and the day-by-day evaluation protocol. Also attached to the rolling release. |

Rebuild the PDF after editing either Markdown file:

```bash
pip install fpdf2
python3 tools/md_to_pdf.py docs/GUIDE.md docs/FAQ.md -o docs/KashMoniRadar-Manual-and-FAQ.pdf \
    --version "1.10.1 (build 14)" --date "December 2026"
python3 tools/md_to_pdf.py docs/money-guide/*.md -o docs/KashMoniRadar-Money-Guide.pdf \
    --title "Kash Moni Radar" --subtitle "How to Make Money" \
    --tagline "Small accounts, prop firms, and the maths in between." \
    --covers "risk maths, small accounts, prop evaluations, playbooks and routines" \
    --version "1.10.1 (build 14)" --date "December 2026"
python3 tools/md_to_pdf.py docs/prop-guide/*.md -o docs/KashMoniRadar-Prop-Firm-Playbook.pdf \
    --title "Kash Moni Radar" --subtitle "The Prop Firm Playbook" \
    --tagline "Which firms fit the app, and the protocol that passes them." \
    --covers "firm rules, the strategy legality map, the pass-rate maths and the evaluation protocol" \
    --version "1.10.1 (build 14)" --date "December 2026"
```

`tools/md_to_pdf.py` needs only fpdf2 (no LaTeX, no Pandoc) and a serif TTF — it uses the system
Noto Serif and Droid Sans Mono on Android/Termux. It renders headings, lists with hanging indents,
tables, blockquotes, bold/italic/code spans, an automatic table of contents and page numbers.

## Signing

The release APK must be signed with a **stable** key or Android refuses to update the app. Since
this repo is public, no keystore is committed: CI generates one on its first run and keeps it in the
Actions cache (`radar-ci-keystore-v1`), so every build shares the same certificate
(`CN=Kash Moni Radar`).

Optional hardening — add these four repository secrets and the workflow uses them instead of the
cached key: `RADAR_KEYSTORE_BASE64`, `RADAR_KEYSTORE_PASSWORD`, `RADAR_KEY_ALIAS`,
`RADAR_KEY_PASSWORD`. Locally, the same values can live in a gitignored `keystore.properties`.

## Status

| Milestone | Deliverable | State |
|---|---|---|
| M0 | Spec, strategy catalog, identity, icon set | ✅ done |
| M1 | Gradle skeleton + CI shipping a signed APK | ✅ done (build #2 green, 14 parity tests passing) |
| M2 | `core` indicators + MT5 parity tests | ✅ RSI, ATR, MAs (EMA/SMA/SMMA/LWMA), Stochastic, MACD, ADX/±DI, Bollinger, VWAP, SuperTrend, FVG geometry, swing stop — 30 parity tests |
| M3 | Feeds + candles + condition engine | ✅ Binance spot/futures + Deriv (forex, metals, synthetics) live; 33 condition types, AND/OR |
| M4 | Alerts + notifications + background service | ✅ on-close / intra-candle, once-per-bar, one-shot, cooldown, boot restart, journal |
| v1.5.0 | Stage 2: two-step alerts (`step1` → `step2` within N bars), cross-timeframe confirmations, candle patterns, SuperTrend flip/direction, volume spikes, news pause, A/B/C grading in the live tester | ✅ done |
| v1.6.0 | Stage 3: **Trade plan** (entry/stop/target in R, position size from your risk %, chase check, alert at the entry), **News calendar** (week's high-impact events, which alerts pause, live window), **Backup & restore** (alerts + settings JSON, journal CSV) — all under Settings › Tools | ✅ done |
| v1.7.0 | Honesty pass: **DST-aware sessions** (London/NY follow the real exchange clocks), **`trend_unknown` instead of a fake "ranging"** when the data can't be read, trend **strength/maturity/age**, the **squeeze** and **erratic** tags, three new conditions — `trend is up/down/ranging`, `volatility is …`, `squeeze` — plus the composite **trend shift** (new extreme + SuperTrend flip + ADX), and an **evidence gate** so only setups with ≥20 trades and positive expectancy after costs are recommended | ✅ done |
| **v1.8.0** | **Scan markets** (S5, §17.1) — one strategy × every market, ranked by measured behaviour *and* live fit, with the coin-flip count and the skipped list always on screen, a 40-market cap, Stop, and a per-row "tell me when this fits" · **Strategy watches** (S6, §17.2) — a condition-free alert that re-runs one market's strategies each candle close and fires only when a set-up appears (`fits now` / `has enough evidence`); quiet one-shot defaults, a manage dialog instead of the condition builder · the **Decide screen now charges the same costs** as the scanner (recommendations are net of spread/fees) and shares one loader with scans and watches, so the three can never disagree — **89 core tests** | ✅ done |
| docs + parity | No app-code change: **SPEC §5 / §7.1 / §9.2 rewritten to match the shipped code** (VWAP is UTC-day anchored and equal-weight when the feed has no volume, there is no pivot module, the `pullback-ema` rule has no ADX/zone/htf gate, the condition table now lists all 33 `@SerialName`s) and the **parity gate extended** to VWAP (day reset, volume weighting, server offset), SMMA, LWMA, Supertrend, FVG geometry and the swing stop — 72 core tests. **§17.1** carried the full plan for "Scan markets" (S5), which was approved and built in v1.8.0 | ✅ done |
| M5 | Strategy catalog + backtester + Decide screen | ✅ done |
| **v1.9.0** | **M6 — "I took it" journaling** (§16): every fired alert can be answered *taken / skipped* with the result in R (quick buttons, custom value, or *still open*), a record header (taken, skipped, unanswered, closed, win %, R per trade, total R, best, worst, streak) with a hard "too few trades" rule under 20 closed trades, breakdowns by grade and by market, an unanswered-count badge on the Journal tab, and `taken`/`outcome_r`/`note`/`result_at` columns in the journal CSV · **S5 inputs**: the Scan screen now takes its markets from **My alerts** (your watchlist), **By session** (only the classes that trade then), a **Manual list**, or one market class — and the sweep cap moved out of the code into Settings (10–100, default 40) — **104 core tests** | ✅ done |
| **v1.9.1** | **Decide: the watch card no longer contradicts the picks.** It sat above them asking "Nothing worth taking on SYMBOL yet?" while a recommended set-up was listed, then offered to "notify me when something fits the market". The card now sits below the picks, takes a `picksNow` count, and with picks on offer says *"N set-ups are on offer … Radar can still speak when the next one appears"* with the button **Notify me about the next SYMBOL set-up** — "nothing yet" wording only survives where nothing is on offer. App-module copy + ordering only, no core change; GUIDE §3.2/§8 and FAQ updated | ✅ done |
| **v2.5.3** | **"Pick a strategy" from any market row.** Tapping a market on the Markets tab opens the read sheet; it now offers a third action beside **New alert** and **Plan a trade**: **Pick a strategy** hands the market to the **Decide** tab, which opens on it and ranks the setups for it — the short path from *this one is moving* to *here is the setup*. The market is written to `AppSettings.decideSymbol`, so Decide also remembers it next time; the hand-over is a one-shot (`decideFor` in `MainActivity`, `focusSymbol`/`onFocusConsumed` on `DecideScreen`) so a later visit does not snap back. The sheet's buttons are now one `Column` + `FlowRow` block, so they wrap cleanly on narrow screens. No server change. versionCode 43 | ✅ done |
| **v2.5.2** | **Delete all alerts in one tap.** The Alerts tab's status line ends in a **⋮** with **Delete all *n* alerts** — for the mornings after a one-tap basket of 52. It confirms first and spells out what survives: fired-alert history, journal entries and the scoreboard are kept, the watchlist and settings are untouched, and the server is told to stop running them. Single-row 🗑 still deletes one; **Settings → Backup** still exports a copy first. `AlertStore.deleteAll()`, plus `DropdownMenu`/`DropdownMenuItem` in `AlertsScreen.kt`. No server change. versionCode 42 | ✅ done |
| **v2.5.1** | **The Markets tab is a market list again, and Boom/Crash 150 is in.** Two fixes from one phone report. (1) The **"Getting ready"** card was pinned *above* the market list: on a day with 24 markets one step from firing it grew taller than the screen, the list was squeezed to zero height and the tab could not be scrolled at all. The card now lives **inside** the scrolling list as its first row and starts **collapsed** — `BTCUSDT.P, ETHUSDT.P, SOLUSDT.P +21 more` with a **Show list (24)** tap — while the Alerts tab keeps it open by default, since there the alerts are the point. (2) **Boom 150 / Crash 150** (`BOOM150N`, `CRASH150N`) join the catalogue, completing the spike family at 150 / 300 / 500 / 600 / 900 / 1000. Deriv's new **Crash Boom Flip** indices are *not* added and cannot be: the live feed carries 95 symbols with no Flip, and price requests for `FLIP150` and its variants are rejected — they are MT5/cTrader-only, so Boom/Crash at the same tick size is the closest Radar can actually watch. New core test `everyBoomAndCrashSizeIsWatchable` (184 core tests green). versionCode 41 | ✅ done |
| **v2.5.0** | **No charts — and a 3-minute timeframe.** Every chart is gone: the Chart tab, the per-alert and per-setup chart sheets, `ChartScreen.kt`, `Charts.kt` and MainActivity's Chart tab. The plan is to chart in MT5 and let Radar do what MT5 cannot. What stays on screen is the *numbers*: the plan line (entry/stop/target in R and pips), the level set a strategy drew, the grade with its evidence, the settle-from-the-candles outcome, and the backtest's equity curve in R. `core/chart/Plots.kt` and `PlotsTest` stay in the tree (nothing calls them) so a chart can return later without redoing the indicator arithmetic. `Timeframe` gains **M3** (`3m`) in the picker, `ENTRY_TFS` and the trend/entry pairing; Binance `3m`, Bybit `3`, Deriv granularity `180` all serve it. Decide now **remembers the last market you picked** (`AppSettings.decideSymbol`) instead of always opening on XAUUSD. versionCode 40 | ✅ done |
| **v2.2.1** | **The basket is now a one-tap alert set, not just a watchlist.** New `strategyAlertRule(symbol, strategy, direction, id)` builds the scanner's real alert without a live candidate (recurring, 4h close only, muted for one trend candle after a fire, strategy levels attached), and `alertFromStrategy` is now a wrapper around it. The Decide card became **Trade the trend basket**: one button creates all **52** rules (26 markets × long/short, stable ids so a repeat tap replaces instead of duplicating) with a one-tap **Remove all 52**. This replaces the quieter strategy watches from 2.2.0. versionCode 36 | ✅ done |
| **v2.2.0** | **The trend basket + gold/silver without Deriv.** 26 markets the 4h Donchian edge was measured on (23 crypto perpetuals + Bybit's `XAUUSDT` / `XAGUSDT` / `XAUTUSDT` perps) are now in the catalogue, with a one-tap **+ Trend basket** fill in the watchlist dialog and a **Watch the trend basket** card on the Decide screen that saves one strategy watch per market. New `FeedId.BYBIT`: gold/silver come from Bybit's public klines (Binance has no such futures), so they work when the Deriv feed is down and trade around the clock, weekends included. `4h Donchian Trend` now uses the measured exits — 1.5xATR stop, **5R** target, up to 160 bars (~27 days) — because 5R beat 3R and 2R on 2.7 years of data and trailing stops were worse. Bybit metal perps are costed at exchange fees (0.10% round trip) instead of the spot-metal spread. versionCode 35 | ✅ done |
| **v2.1.0** | **Everything free, no Google Play payment.** The Play subscription (`radar_pro_monthly`), Billing (BillingClient 8), `ProSheet`, `PlayVerifier`, the `RADAR_BETA` / `RADAR_PRO_USERS` / `RADAR_PLAY_SA` server keys and the `:server` `/v1/pro` endpoint are **all removed**. **Server alerts are now free** for anyone who links the Telegram bot, and the phone-local alert mode stays as a free choice (Settings → Server alerts: "Run my alerts on the server" + "Also check on this phone"). Gone with the paywall: the 3-alert / 3-backtest free caps, the Pro-gated setup chart, "Getting ready" and Strategy Watch — every feature the app has is on for everyone. `MeReply` still answers `pro = true, beta = true` (the fields only exist so pre-2.1 builds keep working; nothing in 2.1 reads them). `RadarJson` has `ignoreUnknownKeys`, so a user's existing `user.json` keeps loading. versionCode 34 | ✅ done |
| **v2.0.3** | Owner / tester access done safely: the server's `RADAR_PRO_USERS` lists install ids that are always Pro (also after the beta ends). No secret code in the app, so nothing to extract from the APK. Settings → Server alerts shows "Your ID" (selectable) to add there | ✅ done |
| **v2.0.2** | Fix: beta Pro was locked behind Pro. The app now registers with the server quietly at start-up (and every 2 minutes until it can), so the server's beta / subscription status switches Pro on by itself; "Connect Telegram" is never locked; the Pro card has "check again" | ✅ done |
| **v2.0.1** | The app points at the live Radar server (`https://134-209-20-82.sslip.io`), so Settings → Server alerts → Connect Telegram works out of the box; Settings → About links its privacy policy | ✅ done |
| **v2.0.0** | **Radar Pro + server alerts.** Free: 3 alerts at a time, scans, 3 backtests a day. **Pro** (`radar_pro_monthly`, Google Play Billing 8): unlimited alerts and backtests, Getting ready, the setup chart, and **server alerts** — a new `:server` module runs the *same* alert engine (core + the data layer, compiled for the JVM) for every Pro user, waking at the candle closes their alerts need, sharing one market download per wake-up, and delivering fires and silent "getting ready" notices to Telegram through one bot (@KashMoniRadarBot: deep-link connect, /status /pause /resume /stop). The phone rests while the server runs alerts (optional "also check on this phone"). Server fires flow back into the Journal. **Scoreboard**: every fired alert with a plan is settled from the candles after it (`Levels.settleAt`, same as the backtester), shown per alert and in total R for 30 days. **Onboarding** (notice, markets → watchlist, trend/entry timeframes). Alerts carry a ⚠️ line when high-impact news for that market is within 60 minutes (`AlertText`, shared by phone and server). About card with the not-financial-advice notice and the privacy policy (served by the server at /privacy). Build: AGP 8.11.1, Gradle 8.13, compile/target SDK 36 (Play requirement); CI builds the Play bundle (.aab) and publishes the server jar to the `server-dist` branch. Deploy: `deploy/setup.sh` (Java 17, Caddy HTTPS on `<ip>.sslip.io`, fail2ban, systemd capped at 350 MB). Optional Play subscription verification (`RADAR_PLAY_SA`). Tests: `ScoreboardTest`, `UsersTest` | ✅ done |
| **v1.21.0** | **Much less battery.** Radar no longer holds the phone awake and checks every 15 s (240 wake-ups an hour). It sets an alarm for the next candle close a switched-on alert needs (+6 s), wakes, checks with a short wake lock, and sleeps again (`WakePlan`, `Waker`). New **Battery & alert speed** card (asked once on the Alerts tab): "Which timeframes do you set alerts on?". It shows wake-ups per hour and a battery word: 1h only = 1×/h (very low), 15m+1h = 4×/h (low), 1m = 60×/h (high). The smallest pick is the fastest check; alerts on smaller charts are checked at that pace and say so on their card. 1m/5m picks use an alarm-clock alarm Android never postpones (⏰ icon, more battery); otherwise exact alarms, with a prompt to allow them if they are off (else Android may run a few minutes late in deep sleep). Live-price alerts are checked every 1 min (1m/5m traders) or 5 min. The service notification shows the next check | ✅ done |
| **v1.20.0** | **See the strategy on the chart.** A small hand-drawn chart (no chart library) of the alert's own closed candles: background shaded where the trend held, amber where price sat in the zone, ▲/▼ where all the rules were true, a Stochastic panel with the 20/80 lines for Stochastic strategies, and for a fired alert the entry, stop (−1R) and target (+R) lines from the candle it fired on. A legend says what each mark means. Opens from a "Getting ready" market, the 📈 on every Journal card, and "See setups on the chart" under a strategy's backtest. Backtests also show an **equity curve** (running total in R per trade). No zoom, drawing tools or indicator picker on purpose. `SetupChartTest` checks the chart matches the rules bar by bar and the curve adds up | ✅ done |
| **v1.19.0** | **Getting ready.** An alert that is one step from firing (every part holds except one) is listed in a "Getting ready" card on the Markets and Alerts tabs, marked on its alert card, counted in the background notification, and posted as a silent notification (Settings → Market → Getting-ready notices). Trend + Zone + Entry is split into its three steps, so you see "✓ 1h trend up ✓ price in the zone ⏳ waiting for a bullish reversal candle"; ordinary alerts count each condition and multi-timeframe confirmation as a step, and two-step alerts use their step 1 / step 2 checks. "Any of" alerts and single-condition alerts are never "getting ready". The notice clears itself when the alert fires or the set-up fades. `UpcomingTest` covers both | ✅ done |
| **v1.18.0** | **Pick your own trend and entry timeframes.** Trend + Zone + Entry now asks "What timeframe do you read the trend on?" (5m, 15m, 30m, 1h, 4h, 1d) and "What timeframe do you enter on?" (1m, 5m, 15m, 30m, 1h), once on first visit and any time on the Strategies tab. 1h trend / 15m entry stays the default; an impossible pair (entry not below the trend) is fixed automatically. Conditions now say which higher timeframes they read, and the alert engine and scanner attach the **real trend-timeframe candles** to the entry chart (rebuilt from entry candles only before the real ones start, closed candles only). This also fixes v1.17 alerts on 5m entries, which only had 300 entry candles and so never had a 1h EMA50. Scans load enough trend candles to cover the whole backtest. `TrendTimeframeTest` covers real-vs-rebuilt parity, no look-ahead, short histories, option fixing and defaults | ✅ done |
| **v1.17.0** | **Trend + Zone + Entry replaces the strategy list.** One composable condition (`TrendZoneEntry`). **Trend** is read on closed 1h candles built from the entry chart: structure (BOS/CHoCH on closes, 3-bar swings) + EMA50 by default, or structure only, or EMA20/50 only. **Zones**: value (EMA20-50), Fib 0.5-0.786, flip (retest of a broken 1h swing), demand/supply (base of the last impulse), fair value gap, previous day high/low, and the Asian-range sweep at the London/NY open. **Entry** on 15m or 5m: a reversal candle (engulfing, pin bar, star) or a Stochastic (8,3,3) cross out of 20/80, within 3 bars of the zone. **Exits**: tight stop just beyond the entry candle(s) + 0.1×ATR; target 2R or the next confirmed 1h swing (never under 2R). The options sit at the top of the Strategies tab, and one strategy per zone is generated from them. The 17 classic strategies are retired, hidden but still resolved by id so existing alerts keep working; the trader's Fib pullback and Stochastic zone stay. `TrendZoneTest` covers trend gating, no look-ahead, tight stops, 2R/next-swing targets, sweep timing and the options | ✅ done |
| **v1.16.1** | 1h Trend + Stochastic Zone now uses the trader's **Stochastic (8,3,3)** for both entry and take-profit. The alert builder can set %K/%D/slowing | ✅ done |
| **v1.16.0** | **1h Trend + Stochastic Zone (the trader's second strategy).** Trend from EMA20 vs EMA50 on closed 1h candles built inside the 15m/5m chart (`HtfTrend`, no look-ahead). Entry when Stochastic %K crosses %D in the oversold (buys) or overbought (sells) zone (`StochZoneTrade`). Stop just beyond the candle that made the cross. Take profit when %K reaches the opposite zone, closed at that candle's close: a new *condition exit* (`StructureExits.exitWhen`, `LevelSet.exitWhen`) used by the backtest, the alert text ("TP when ...") and the journal's settle. Not on crypto spot (fees). Both conditions are in the alert builder. New tests: no-look-ahead on the 1h trend, backtest vs settle parity on condition exits | ✅ done |
| **v1.15.1** | **Fib pullback: tight stop.** The stop now sits just beyond the entry candle (the whole pattern for a star) plus 0.1×ATR for spread, instead of beyond the leg's start. The target is still the leg's end, so reward:risk is typically 3:1 or more. The old stop is one switch away (`stopAtCandle = false`, also in the alert builder) | ✅ done |
| **v1.15.0** | **1h Impulse + Fib Pullback (the trader's own strategy).** An impulsive 1h leg that breaks structure (BOS/CHoCH, confirmed 3-bar swings, at least 2×ATR), a pullback past 0.5 but not beyond 0.786 without breaking the leg's start, then an engulfing, pin bar or star reversal in the zone. One trade per leg. Exits come from the chart: stop just beyond the leg's start, target the leg's end. A new `StructureExits` interface makes the backtest, the alert's SL/TP and the journal all use those same levels. Screens describe exits with `exitSummary`. 4 new core tests on a hand-built chart (signal bar, levels, too-deep pullback, bearish mirror) | ✅ done |
| **v1.14.0** | **Higher-timeframe strategies + longer backtests.** Three new strategies where costs stop eating the edge: **4h Donchian Trend** (55-bar breakout with the EMA200, 2×ATR stop, 3R), **Daily 20-Day Breakout** (with ADX > 20, 3R) and **Daily RSI(2) Pullback** (dip inside a 200-day uptrend, 1R, out within 7 days). They cover crypto, forex, metals and indices, not synthetics. New setting **Backtest history** (1000-5000 bars, default 2000, up from 1000) drives Decide and Scan's default, and Scan offers 3000 and 5000. 17 strategies in all | ✅ done |
| **v1.13.0** | **Tools where you use them, no new tabs.** **Trade plan**: "Plan a trade" when you tap a market, "Plan it" on a Decide pick and on a fired alert in the Journal, opening pre-filled (a fired alert brings its own entry, stop and target). **Scan**: "Scan my watchlist" at the top of Strategies and on every strategy, with that strategy already picked. **News**: a strip at the top of Markets and Alerts, shown only when a high-impact event for your markets is within 3 hours (or its pause is on); tap it for the calendar. Settings keeps only Backup | ✅ done |
| **v1.12.1** | **Fix: the Tools in Settings (Trade plan, News calendar, Scan, Backup) opened behind Settings, so tapping them seemed to do nothing.** Opening a tool now closes Settings first | ✅ done |
| **v1.12.0** | **Watchlist.** Markets opens on *your* markets only. It starts empty (or with the markets you already have alerts on), with an "Add markets" button. "All markets" (or typing a search) browses the full catalogue, and the ☆ on each row adds or removes a market. Scan sweeps only your watchlist (all of it, the part open in a session, or one class), and you can edit it from Scan. The old "manual list" became the watchlist. Saving an alert or a strategy watch adds its market automatically | ✅ done |
| **v1.11.0** | **More markets.** 63 added, 98 in all. Crypto: ADA, AVAX, LINK, LTC, TON, SUI, TRX, DOT spot, plus BNB/XRP/DOGE/ADA/AVAX/LINK/SUI perps. Forex: 16 crosses (EURGBP, AUDJPY, GBPAUD, EURCHF, CADJPY...). Metals: platinum, palladium. New **Stock indices** class (US30, US100, US500, GER40, UK100, FRA40, EU50, JP225, AUS200, HK50 via Deriv), with costs, news currency, London/NY sessions, whole-point stops and sizing. Synthetics: Volatility 15/30/90/150/250 (1s), Jump 10-100, Boom/Crash 300/600/900, Step 200-500. The app now reads Deriv's live `active_symbols` list at start (cached for offline) and hides any Deriv market Deriv doesn't serve, so a retired or mistyped code never shows an empty chart. Capped scans now take markets from each class in turn, so the bigger crypto list can't crowd out gold or indices. 4 new core tests | ✅ done |
| **v1.10.2** | **Journal honesty fix + quieter watches.** A fill already past the stop (or the target), or wildly away from the signal price (a decimal-point typo), is now refused with the reason. Before, it was accepted and settling scored the stop as a +1R win. `Levels.settle` also refuses to replay such an entry. A *repeating* strategy watch now speaks when a set-up appears or changes, not on every candle while it lasts. Removed the one-shot patch scripts from `tools/`. 6 new core tests | ✅ done |
| **v1.10.1** | **Trend glyph in the Markets list.** Four ascending signal bars plus `ADX nn` on every row: count = how hard the market is moving, colour = which way, and a dashed empty glyph when there is no reading yet so "unreadable" can never be mistaken for "flat". Length comes from `TrendMeter.fill` — 0 → 0%, 20 → 45%, 25 → 65%, 45+ → 100% — which spreads Radar's own weak/strong thresholds apart instead of hiding them at a fifth of a bar; `TrendMeter.bars` rounds that to the nearest quarter. 6 new core tests (monotone fill, thresholds at the documented heights, bar count never disagreeing with which side of 20/25 the reading is on). Markets list only, and never fed into the ranking, the evidence gate or an alert | ✅ done |
| **v1.10.0** | **M7/S7 — levels on the alert, your real fill in the journal.** Every alert that comes from a strategy now rings as a plan: entry, stop and target drawn by that strategy's own exit rules, with the risk in points/pips and as a % of price, `R:R`, and every assumption written out — same numbers in the notification, the ringing screen, the Telegram copy and the CSV. The *I took it* dialog asks for your fill first (prefilled with the signal close), redraws risk, risk% and `R:R` from it, shows how late you were in R and in points, offers a *re-anchor to my entry* stop, and can settle the trade from the candles with the backtester's own algorithm — closed bars only, so a half-built candle can never decide a trade the backtest still calls open. The journal header now separates **measured** results from typed ones and states your average slippage; `FireEvent` carries `entryPrice/exitPrice/stopPrice/targetPrice/source`, `Journal` gains `rFor/fillSlippage/avgSlippagePoints`, and instruments know their **digits** (EURUSD 5, USDJPY 3, XAUUSD 2), so FX is quoted in pips and everything else in points — **121 core tests**, including a levels↔backtest parity test | ✅ done |
| M6 | Journal + polish + release | ✅ journaling shipped in v1.9.0 (the v1.0.0 tag became v1.9.0 — the app was already past 1.0) |
