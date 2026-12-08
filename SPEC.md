# Kash Moni Radar — Trade Companion
### SPEC v1.0 · 2026-12-06 · status: approved-in-principle (build not started)

---

## 0. Identity

| Item | Value |
|---|---|
| **Product name** | **Kash Moni Radar** |
| **Tagline** | *Know the setup before the move.* |
| **Launcher label** | Kash Moni Radar |
| **Package** | `com.kashmoni.radar` |
| **Repo** | `ibnusmanedoz/kash-moni-radar` (public) |
| **Notification channel** | `radar.alerts` |
| **Foreground service** | `RadarService` |
| **Why "Radar"** | Radar detects and alerts — it never fires. Says exactly what the app is: alert-only, no execution. |
| **Logo/icon** | radar scope + sweep + a candle forming the blip · gold sweep, teal rings, deep-charcoal background · flat vector, no text (see `assets/icon/`) |
| **Accent palette** | radar gold `#E8B84B` · signal teal `#2ED3C6` · background `#0E1418` · surface `#151D22` |
| **Type** | Compose Material 3, dark-first |

---

## 1. What it is

A **trade companion** for one trader who trades everything: crypto (spot + futures), forex,
Deriv synthetics and metals (gold, silver), **long and short**.

It does three jobs, in this order of importance:

1. **Alerts** — price alerts and indicator alerts that actually fire, reliably, in the background.
2. **Strategy selection** — tells you *which* of the 14 built-in strategies fits the market you are
   looking at *right now*, and pre-fills an alert for it.
3. **Manual alerts** — free-form indicator combinations (build your own, MT5-style), not limited to
   any preset strategy.

## 2. Non-goals (explicitly out of scope)

- ❌ **No auto-trading, no order execution, no API keys, no account linking, no balances.**
- ❌ No copy-trading, no signals marketplace, no social features.
- ❌ No exchange authentication of any kind. All data is **public market data only**.
- ❌ No "AI will do it for you" — the app ranks, times and explains; the decision stays with you.
- ❌ No walk-forward/out-of-sample research pipeline (§17) — the app validates a rule set, it does not
  invent one.

## 3. Design principles

| Principle | Consequence |
|---|---|
| **MT5 parity first** | Every indicator is calculated with MT5's formulas and MT5's default parameters. Raw candles come from public feeds; the *math* is MT5's. |
| **Alert-first** | The alert engine is the product. UI exists to configure alerts and read the market. |
| **One strategy ≠ all conditions** | The app never assumes a favourite; it re-ranks strategies against the live condition tag every time. |
| **Manual always available** | No strategy preset is ever required to create an alert. |
| **Beautiful + responsive** | Material 3, dark-first, 60fps, no jank while streaming. |
| **Honest about data** | Badge shows feed + age of last candle. If a feed is stale, say so. |

---

## 4. Markets & symbol mapping

**Market classes** (drive which strategies and which direction are legal):

| Class | Tag | Direction allowed | Primary feed |
|---|---|---|---|
| Crypto spot | `crypto_spot` | **Long only** (short illegal, no borrow) | Binance `api/v3` |
| Crypto futures | `crypto_fut` | Long + Short | Binance `fapi` |
| Forex majors | `forex` | Long + Short | Deriv WS (`frx*`) |
| Metals | `metals` | Long + Short | Deriv WS (`frxXAUUSD`, `frxXAGUSD`) |
| Deriv synthetics | `synthetics` | Long + Short | Deriv WS (`R_*`) |

**Built-in mapping table** (user-editable in Settings › Symbols):

| MT5 symbol | App symbol | Feed instrument | Class |
|---|---|---|---|
| EURUSD | EURUSD | `frxEURUSD` (Deriv) | forex |
| GBPUSD | GBPUSD | `frxGBPUSD` | forex |
| USDJPY | USDJPY | `frxUSDJPY` | forex |
| AUDUSD | AUDUSD | `frxAUDUSD` | forex |
| USDCAD | USDCAD | `frxUSDCAD` | forex |
| USDCHF | USDCHF | `frxUSDCHF` | forex |
| NZDUSD | NZDUSD | `frxNZDUSD` | forex |
| EURJPY | EURJPY | `frxEURJPY` | forex |
| GBPJPY | GBPJPY | `frxGBPJPY` | forex |
| XAUUSD | XAUUSD | `frxXAUUSD` | metals |
| XAGUSD | XAGUSD | `frxXAGUSD` | metals |
| BTCUSD | BTCUSDT | Binance spot | crypto_spot |
| ETHUSD | ETHUSDT | Binance spot | crypto_spot |
| BTCUSDT (perp) | BTCUSDT.P | Binance fapi | crypto_fut |
| ETHUSDT (perp) | ETHUSDT.P | Binance fapi | crypto_fut |
| SOLUSD | SOLUSDT | Binance spot | crypto_spot |
| R_10 / R_25 / R_50 / R_75 / R_100 | same | Deriv WS | synthetics |
| — | + any Binance USDT pair | Binance spot | crypto_spot |
| — | + any Deriv synthetic (`BOOM500`, `CRASH500`, `stpRNG`, `JD*`, `1HZ*`) | Deriv WS | synthetics |

**Stock MT5 server-time offset.** MT5 candles are stamped in *broker server time* (usually UTC+2/+3);
public feeds are UTC. Every candle is stored in **UTC epoch** and the app keeps a
`serverOffsetMinutes` per symbol (auto-detected for Deriv = 0, manual default +120 for forex/metals) so
that session logic, day boundaries and alerts line up with what you see in MT5. This is shown in
Settings and on the symbol card (e.g. `server UTC+2`).

---

## 5. Indicator engine — MT5 parity

All indicators live in `core/` as pure Kotlin, unit-tested against MT5 reference values.
Each has a **Use MT5 defaults** flag (ON by default) exposed in the alert builder.

| Indicator | MT5 defaults | Implementation notes (parity critical) |
|---|---|---|
| **RSI** | period 14, applied Close | Wilder smoothing (`alpha = 1/period`), seeded with SMA of first 14 changes; **not** Cutler/SMMA variants |
| **Stochastic** | %K 14, %D 3, slowing 3 | MT5 = **ratio of sums** over `slowing` bars: %K = 100·Σ(close−LL)/Σ(HH−LL); %D = SMA(%K, 3); flat range → 100 |
| **MACD** | fast 12, slow 26, signal 9, Close | EMAs of Close; MACD line = fast−slow; signal = **SMA**(9) of MACD line (MT5 iMACD); histogram = MACD − signal |
| **ADX / +DI / −DI** | period 14 | MT5 **iADX** (not iADXWilder): per-bar DI = 100·DM/TR, then EMA(14) of +DI/−DI, DX, EMA(14) of DX; NaN for the first 2·period bars |
| **ATR** | period 14 | Wilder TR smoothing (not SMA) |
| **Bollinger Bands** | period 20, shift 0, deviation 2, Close | **SMA** basis (MT5 uses SMA, not EMA), bands = basis ± 2·σ (population σ) |
| **EMA / SMA** | any period | Standard; EMA seeded with SMA |
| **VWAP** | session | Anchored to the *session* start (server-time aware) |
| **Pivots / swings** | fractal-style | N-bar left/right pivot (default 3/3) used for structural stops |
| **Fair Value Gaps** | 3-candle | candle1.high < candle3.low (bullish gap) / candle1.low > candle3.high (bearish), minimum gap = `0.25 × ATR` |

Warm-up: an indicator is only reported once it has `period + buffer` candles. The UI shows
`warming up (37/50)` instead of a wrong number.

---

## 6. Market condition engine

Computed on every candle close for each watched symbol × timeframe:

```
trend      : trending_up | ranging | trending_down | trend_unknown   (ADX 14 + EMA 20/50 order)
             strength: strong_trend (ADX ≥25) | weak_trend (20–25)
             maturity: early_trend (ADX still rising) | mature_trend (ADX rolling over)
volatility : quiet | normal | wild                        (ATR14 vs SMA(ATR,50): <0.7 / 0.7-1.5 / >1.5)
             compression = quiet ATR *and* a 20-bar span inside 3×ATR (the pre-breakout squeeze)
             erratic     = ATR14 > 2× its average — treat readings with suspicion
session    : asian | london | ny | late                   (exchange clocks, DST-aware — see below)
htf_bias   : htf_up | htf_neutral | htf_down              (4× the selected timeframe, EMA20/50)
btc_filter : btc_up | btc_flat | btc_down                 (crypto only, BTC 4h)
```

**Sessions follow the exchanges, not a fixed UTC clock.** London opens 08:00 Europe/London and New York
runs 08:00–17:00 America/New_York, so in winter that is London 08–13 UTC / NY 13–22 UTC and in summer
London 07–12 UTC / NY 12–21 UTC. Tokyo has no DST: Asian = 00:00–07:00 UTC all year. (Fixed UTC bands
were used until v1.7.0; they mislabelled the session by an hour for about half the year, which silently
moved the London-breakout and NY-continuation strategies.)

**`trend_unknown` is a real value, not a synonym for `ranging`.** When ADX or the EMAs cannot be computed
the app says so instead of defaulting to "ranging" — three strategies *like* ranging, so the old default
was quietly offering range trades on data that could not be read. A state also records which inputs were
missing, so the UI can say "ADX missing — read with care" rather than showing a confident tag.

**Condition tag** = the tuple above, e.g.
`trending_up · normal · london · htf_up · btc_up`

Stored per candle-close, last 500 tags kept per symbol, so the picker can also show
"conditions 2 hours ago" context.

---

## 7. Strategy catalog — 14 base strategies (long + short where legal)

Each entry: markets it is legal on, timeframes (entry / trend), condition tags it **likes**,
condition tags it **avoids**, indicator parameters, and default exits.
Machine-readable copy: [`spec/strategies.json`](spec/strategies.json).

| # | id | Name | Dir | Markets | Entry / Trend TF | Likes | Avoids |
|---|---|---|---|---|---|---|---|
| 1 | `pullback-ema` | Pullback EMA | L+S | all | 5m–15m / 1h–4h | trending, htf-aligned, normal | ranging, wild, counter-htf |
| 2 | `breakout-adx` | Breakout + ADX | L+S | all | 15m / 1h | trending, normal·wild, london·ny | ranging, quiet, asian |
| 3 | `range-mean-revert` | Range Mean Revert | L+S | all | 5m–15m / 1h | ranging, quiet·normal, asian·late | trending, wild, session open |
| 4 | `stoch-trend-scalp` | Stochastic Trend Scalp | L+S | all | 1m–5m / 15m | trending, normal, london·ny | ranging, wild, asian |
| 5 | `london-breakout` | London Open Breakout | L+S | forex, metals, synthetics, crypto_fut | 5m / 1h | normal·wild, london | quiet, asian, late |
| 6 | `ny-continuation` | NY Continuation | L+S | all | 5m–15m / 4h | trending, htf-aligned, ny | ranging, counter-htf |
| 7 | `asian-fade` | Asian Range Fade | L+S | forex, synthetics, metals | 15m / 1h | ranging, quiet, asian | trending, wild, london·ny |
| 8 | `vol-breakout` | Volatility Breakout | L+S | all | 5m / 1h | wild, london·ny, news | quiet, ranging |
| 9 | `metals-trend` | Gold / Silver Trend | L+S | metals | 15m / 1h–1d | trending, normal, london·ny | ranging, wild |
| 10 | `synth-momentum` | Synthetics Momentum | L+S | synthetics R_50+ | 1m–5m / 15m–1h | trending, normal·wild | quiet, ranging |
| 11 | `r-range-scalp` | R-Range Scalp (R_10/R_25) | L+S | synthetics R_10/25 | 1m / 15m | ranging, quiet, any session | trending, wild |
| 12 | `fvg-retrace` | FVG Retracement (ICT) | L+S | all | 5m–15m / 1h–4h | trending, htf-aligned, london·ny | ranging, wild |
| 13 | `vwap-reclaim` | VWAP Reclaim | L+S | crypto_fut, forex, metals | 5m / 1h | trending, normal, london·ny | quiet, late, ranging |
| 14 | `news-straddle` | News Straddle | L+S | all | 1m–5m | wild, pre-news window | quiet, ranging, after-news |

**Meta-rules**

- **BTC-Down Guard** — crypto *spot* longs are **soft-blocked** when `btc_down`: still listed, but
  ranked last and shown with a red `BTC 4h down — spot longs risky` badge.
- **Direction legality** — spot crypto never offers shorts (no borrow).
- **Session guard** — `asian-fade` and `r-range-scalp` are hidden during `london`/`ny` opens.
- **Cooldown** — after any alert fires on a symbol, the same strategy is muted on that symbol for
  one full trend-timeframe candle.

### 7.1 Your core continuation setup (strategy #1, canonical form)

> **Pullback EMA** — trade continuations after a retracement.

**Long:**
1. Trend TF (1h): `EMA20 > EMA50` and both rising, `ADX14 ≥ 20`.
2. Entry TF (5m): price pulls back into the `EMA20–EMA50` zone (or touches `EMA20` in strong trend).
3. `Stochastic(14,3,3)` `%K` reaches `< 20` and turns back up; `%K` crosses `%D`.
4. Trigger: bullish close back above `EMA20` (or a bullish engulfing / pin close).
5. Stop: swing low − `0.5 × ATR14`; Target: `1.5R–2R` (or `ema50`/prior swing).
6. Invalidate if price closes below `EMA50` or `htf_bias` flips.

**Short:** exact mirror (`EMA20 < EMA50` falling, stoch `> 80` turning down, close back below EMA20).

Optional filters (toggles): `btc_filter`, `session in [london, ny]`, `volatility != wild`.

---

## 8. Strategy picker — how the app decides "the best strategy right now"

Input: **symbol** (+ optional timeframe override, default = symbol's primary).
Pipeline:

```
1. class     = symbol.marketClass
2. legal     = strategies where class ∈ strategy.markets and direction legal for class
3. cond      = conditionTag(symbol, strategy.entryTF)            // §6
4. score each legal strategy:
     market   = 1.0                                        weight .20
     likes    = hits / max(1, likes.count)                 weight .30
     avoids   = 1 − (hits / max(1, avoids.count))          weight .25
     backtest = normalised edge on THIS symbol             weight .35   // needs internet
     tfMatch  = 1.0 if TF pair allowed, else 0.4           weight .10
   (Five parts, summed to 1.20 and divided by the weight *available* — so a missing backtest
    redistributes instead of dragging the score down. There is no "4 weights" mode.)
5. soft guards subtract (BTC-down spot longs −0.25; session guard → hide)
6. rank, then apply the evidence gate below, then take the top 3
```

**Evidence gate (v1.7.0).** Rank order is not a recommendation: a thin sample can top the list by luck.
A setup is offered as a recommendation only when its per-symbol backtest has **≥ 20 trades** *and*
**positive expectancy after costs**. Anything else is listed under "Ranked but not recommended" with its
reason (thin / not positive after costs / no backtest), and the screen says plainly that nothing clears
both bars. Expect the Decide screen to go quiet on most symbols — that is the correct behaviour for an
alerts tool.

**Backtest block** (this is the part that needs the internet):
- Fetch up to **1000 recent closed candles** for the strategy's entry timeframe and **300** for its
  trend timeframe (cached, so repeated scans are cheap). Those are the app's history limits, not a
  tuning choice — see §17 for what that rules out.
- Replay the strategy bar-by-bar through the same `core/` engine that the live alert uses —
  *identical code path*, so a backtest win is a real win.
- Metrics: trades, wins %, profit factor, expectancy in R, max DD, average MFE/MAE.
- Recomputed when: you tap *Refresh*, the condition tag changes materially, or every 6h in the
  background (WorkManager, only on Wi-Fi if you prefer).

**Output — the "Decide" screen:** top 3 cards, each with

- fit score ring (0–100) and rank badge
- *Why now* chips: `ADX 28 trending` · `London` · `HTF aligned` · `BTC up`
- *Why not* chips: `expectancy 0.12R on this symbol`
- backtest mini-table (trades / win% / PF / exp R)
- **`Set alert with this`** button → Alert Builder, pre-filled.
- If nothing scores well: honest **`No edge now — consider waiting`** state with the reason.

Offline: picker falls back to the likes/avoids score only and clearly badges
`offline — no fresh backtest`.

---

## 9. Alerts

### 9.1 Alert types

| Type | Fields |
|---|---|
| **Price** | symbol, level, direction (`crosses up/down` or `touches`), evaluation (`intra-candle` / `candle close`), once/repeat, sound, cooldown |
| **Indicator** | symbol, timeframe, **one or more conditions** (see 9.2), evaluation on close (default) or intra-candle where meaningful, once/repeat, sound, cooldown |
| **Strategy** | a strategy preset pre-filling the above + guard toggles (`btc_filter`, `session`, `volatility`) |
| **Manual combo** | N indicator conditions combined with **AND / OR** (any mix, grouped) — "my MT5 alert" |

### 9.2 Condition vocabulary

```
RSI(14)               crosses_above 30 | crosses_below 70 | above 55 | below 45 | < 30 | > 70
Stochastic(14,3,3)    %K crosses_above %D | %K crosses_below %D | %K < 20 | %K > 80
MACD(12,26,9)         line crosses_signal up/down | hist crosses_zero | hist > 0
ADX(14)               above 20 | above 25 | falls_below 20 | +DI crosses_above −DI
ATR(14)               > 1.5 × SMA(ATR,50) | ratio bucket
Bollinger(20,2)       close crosses_above upper | close crosses_below lower | close crosses_above/below basis | bandwidth < x
EMA(p)                close crosses_above/below ema | ema_fast crosses_above/below ema_slow
VWAP                  close crosses_above/below vwap
Level                 price crosses_above/below <value> | touches | distance ≤ x·ATR
Pattern               engulfing | pin | inside_bar | 3-candle FVG (size ≥ 0.25 ATR)
Session/Regime        session is london | trend is up | down | ranging | unknown | volatility quiet/normal/wild
                      squeeze (compression) | new N-bar high/low + Supertrend flip + ADX (trend shift)
```

- Every numeric parameter is editable with an **`MT5` chip** that resets it to the MT5 default.
- Groups: `(A AND B) OR (C AND D)` supported, 2 levels deep max (keeps UI sane).
- **Test on last 500 candles** → list of hypothetical fires with time/price, plus what would have
  happened at 1R / 2R / 3R and whether the strategy's stop was hit first. No guessing: same engine.

### 9.3 Alert engine (background)

- One multiplexed WebSocket per feed (Binance, Deriv) shared by all alerts; subscribe to
  `symbol × tf` set, no duplicate streams.
- Evaluate on **candle close** by default (matches MT5 "New bar"); price-cross and a few
  indicators can evaluate intra-candle if you choose it.
- Gaps: on reconnect, re-fetch the missing candles and **replay** — a missed candle-close alert is
  re-evaluated rather than silently skipped (dedup by `(alertId, candleOpenTime)`).
- **Foreground service** (`ForegroundService` + coroutines) with a low-importance persistent
  notification `Kash Moni Trader — watching 6 alerts`. `WorkManager` handles periodic backtests and
  cache refresh only.
- Restart on boot if alerts are enabled (`BootReceiver`).
- Battery: single WS, no tick loops, nothing evaluated between closes unless asked.

### 9.4 Notifications

- Heads-up notification: title = symbol + TF + direction, body = the conditions that fired +
  price; actions **Open chart** · **Snooze 15m** · **Dismiss**.
- Sound per alert (system picker) + vibration pattern; **quiet hours** in Settings.
- Grouped under one channel per alert group; ``` rated by importance; optional "sticky until opened".

### 9.5 Journal

- Auto log of every fired alert: alert name, strategy, symbol, TF, direction, condition snapshot,
  price, server time + UTC, feed.
- Optional **"I took it"** on an alert → logs entry price, stop, target, then outcome
  (`target` / `stop` / `manual close @ price`) — gives per-strategy, per-symbol, per-session
  **real** win rate next to the backtest number.
- Filters: strategy, symbol, class, session, direction, date range. Export JSON/CSV.

---

## 10. Screens (Material 3, dark-first, 5 tabs)

| Tab | Contents |
|---|---|
| **Home** | Alert on/off list (swipe to mute), last fired, feed health, "Decide for [symbol]" shortcut, today's P&L-free stats (fires, hit rate) |
| **Markets** | Searchable MT5-named symbol list grouped by class, live price + condition tag chip, tap → symbol sheet |
| **Decide** | the strategy picker (§8): condition tag header, top-3 cards, backtest table, "Set alert" |
| **Alerts** | builder (price / indicator / strategy / manual combo), saved alerts, test-on-history, sound & cooldown |
| **Journal** | fired alerts + "I took it" tracking, filters, stats by strategy |
| *Settings* (via top-bar) | feeds, symbol mapping + server offset, MT5-defaults global toggle, notifications/quiet hours, theme (dark/light, accent teal-gold), data retention, backup/export, about |

Interaction notes: symbol sheet = price, sparkline, condition tag, quick price alert, "Decide";
every list is lazy-composed; charts = `lightweight-charts` in a WebView with a JS bridge to draw
alert levels and marker stamps at fires.

---

## 11. Data layer

| Feed | Use | Auth | Notes |
|---|---|---|---|
| **Binance REST** `api/v3/klines` | crypto spot candles + warm-up | none | limit 1000/req, paginate |
| **Binance WS** `wss://stream.binance.com` | spot live closes | none | combined stream, 1 conn |
| **Binance Futures REST/WS** `fapi` | perp candles | none | same shape as spot |
| **Deriv WS** `wss://ws.derivws.com/websockets/v3?app_id=1089` | forex, metals, synthetics candles | app_id only (public) | `ticks_history` + `subscribe`; supports `granularity` 60/300/900/3600/86400 |
| **Deriv ticks** | 1s/10s feeds for synthetics scalps | none | optional, only when a sub-minute alert exists |
| **Twelve Data / Stooq** | forex fallback if Deriv drops | key optional | clearly badged "fallback feed" |

- Room: `candles(symbol, tf, openTime, o,h,l,c,v)`, `conditionTags`, `alerts`, `alertFires`,
  `journalTrades`, `strategyScores`.
- DataStore: prefs, symbol map, server offsets, sound choices.
- Cache policy: candles kept 30 days per TF (5m/15m), 1 year (1h/4h/1d); oldest trimmed nightly.
- Every screen shows `feed · age` badge; stale > 2× TF → banner and alerts paused with a notice.

---

## 12. Tech stack

- **Kotlin** 2.x, **Jetpack Compose** (Material 3), minSdk 26, targetSdk 35.
- Modules:
  - `core` — pure Kotlin/JVM: indicators, condition engine, strategy catalog, backtest, ranking.
    **No Android dependencies** → unit-testable in Termux / on CI.
  - `data` — feed clients (Binance, Deriv), Room, DataStore, repositories, WorkManager workers.
  - `app` — Compose UI, ViewModels, notifications, foreground service, boot receiver.
- Serialisation: `kotlinx.serialization`. Concurrency: coroutines + `Flow`.
- Charts: `lightweight-charts` (Apache-2.0) in a WebView, same approach as the old app but with a
  clean JS bridge (`setData`, `addMarker`, `addLevel`).
- DI: manual (Hilt is overkill for 3 modules).

### Project structure

```
kashmoni-radar/
├─ settings.gradle.kts, build.gradle.kts, gradle.properties
├─ gradle/wrapper/…                      (wrapper committed — no more "gradle 8.9 from CI")
├─ core/src/main/kotlin/…/core/
│   ├─ indicators/  Rsi, Stochastic, Macd, Adx, Atr, Bollinger, Ema, Vwap, Pivots, Fvg
│   ├─ regime/      ConditionTag, RegimeEngine, Sessions
│   ├─ strategy/    StrategyCatalog, StrategySpec, StrategyEvaluator
│   ├─ backtest/    Backtester, Metrics
│   └─ picker/      Ranker
├─ core/src/test/kotlin/…                (MT5 reference-value tests, synthetic-tape tests)
├─ data/src/main/kotlin/…/data/
│   ├─ feed/ BinanceRest, BinanceWs, DerivWs, FallbackFeed
│   ├─ db/  Entities, Daos, KashDatabase, Converters
│   └─ repo/ MarketRepo, AlertRepo, JournalRepo
├─ app/src/main/kotlin/…/app/
│   ├─ ui/ home, markets, decide, alerts, journal, settings, common
│   ├─ service/ AlertService, BootReceiver
│   ├─ notif/  Notifications, Channels
│   └─ MainActivity.kt
├─ spec/ strategies.json, indicator-parity.md
└─ .github/workflows/build.yml
```

---

## 13. Build & CI

- **Gradle wrapper committed** (`gradle-wrapper.jar` + `gradlew`) → CI and local builds use the same
  version; no `gradle-version: 8.9` hack and no zip-in-repo. Sources live at the repo root.
- `.github/workflows/build.yml`:
  1. checkout, `setup-java@v4` (temurin 17), Gradle cache
  2. `./gradlew :core:test` → **unit tests must pass** (this is our indicator-parity gate)
  3. `./gradlew assembleDebug` → upload artifact `kashmoni-radar-debug.apk` on every push
  4. on `v*` tag: `assembleRelease` signed from secrets
     (`KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) → GitHub Release
- **No keystore ever committed.** v1 ships **debug APKs** (installable, self-updating); release
  signing is added once you create the keystore and paste the four secrets.
- Trigger APK builds from CI only (Termux has no Android SDK; local work = `core` tests).

## 14. Repo plan

- **New/clean repo, public**: create **`ibnusmanedoz/kash-moni-radar`** (public) and push the fresh
  project. The old repos stay private as archive: `kash-moni-trader` (empty shell) and
  `kash-moni-trader-` (the previous auto-trading app).
- Fresh history (no old zip, no signing key). Tag `v1.0.0` on the first APK.
- Android applicationId `com.kashmoni.radar` — deliberately different from the old
  `com.lazytrader.tradealarm`, so Radar installs **side by side** with the old app and can never be
  confused with it.

## 15. Local dev workflow in Termux (phone)

- Java 17 + `javac` present ✅ — good for JVM-level sanity checks.
- **No Android SDK, no Gradle** → cannot build the APK on the phone; CI does that (~5–8 min/push).
- `core` is pure JVM, so: `./gradlew :core:test` on CI, or (optional) install the Kotlin compiler
  (`kotlin-compiler.zip` → `~/opt`, ~80 MB) for instant local `kotlinc` checks + a tiny
  `Main.kt` runner that replays a canned candle tape through the strategy engine.
- I edit here, push, watch the CI run, and hand you the APK link.

## 16. Milestones

| # | Deliverable | Done when | State |
|---|---|---|---|
| **M1** | Repo + skeleton + CI | public repo builds a debug APK (empty Compose shell) | ✅ **done** — build #2 green, APK published to the `latest` release; `:core` already carries the SMA/EMA/SMMA/LWMA + RSI + ATR parity gate (14 tests) |
| **M2** | `core` indicators + parity tests | RSI/Stoch/MACD/ADX/ATR/BB match MT5 reference tables | ✅ **done** — RSI(Wilder), Stoch 14/3/3, MACD(SMA signal), ADX, ATR, BB 20/2, EMA/SMA/SMMA/LWMA, VWAP, SuperTrend + candle patterns, all against the reference tables in `:core:test` |
| **M3** | Feeds + candles + condition engine | live candles from Binance + Deriv on screen with correct condition tags | ✅ **done** — Binance spot/futures (DNS fallback + OKX), Deriv over one shared socket, metals feed, quote cache so Markets paints instantly |
| **M4** | Alerts (price + indicator + manual combo) + notifications + service | an alert fires on candle close with the phone locked | ✅ **done** — condition builder (30+ conditions), on-close / intra-candle, alarm-style full-screen ring over the lock screen, quiet hours, re-rings, Telegram copy, BUY/SELL vibration, BTC-flip guard |
| **M5** | Strategy catalog + backtester + Decide screen | top-3 recommendation with backtest table on live data | ✅ **done** — 14 strategies (long+short), market state, cost-aware backtester, ranker, Decide + Strategies tabs, "use strategy" → prefilled alert |
| **M6** | Journal + "I took it" + polish + release | signed release + v1.0.0 tag | 🔄 **mostly** — journal logs every fire with its grade and the conditions that were true; rolling release APK on `latest` (v1.6.0). Left: "I took it" journaling and the v1.0.0 tag |
| **S2** | Stage 2 alerts | two-step, multi-timeframe and pattern/momentum alerts that grade themselves | ✅ **done** — two-step rules, confirmations on other timeframes, candle patterns, SuperTrend (flip/direction), volume spikes, news pause window, A/B/C grading on every fire |
| **S3** | Trade plan, calendar & backup | stop/target/size from your risk %, calendar screen, backup/restore | ✅ **done (v1.6.0)** — `TradePlan` + the Trade plan screen (entry/stop/target in R, position size, "don't chase" check, one-tap alert at the entry), News calendar screen (week's events, which alerts pause, live window), Backup & restore screen (alerts + settings JSON, journal CSV). Engines: `TradePlan`, `NewsCalendar` + ForexFactory `NewsFeed`, `Backup` |

### Signing (decided in M1)

GitHub Actions can't manage repository secrets with the current PAT (403) and PyNaCl won't build in
Termux, so the CI key is **generated once and kept in the Actions cache** (`radar-ci-keystore-v1`):
every build from this repo is signed with the same certificate (`CN=Kash Moni Radar`) and therefore
installs straight over the previous one, with no secret material in the repo.

- To harden it later, add four repository secrets — `RADAR_KEYSTORE_BASE64`,
  `RADAR_KEYSTORE_PASSWORD`, `RADAR_KEY_ALIAS`, `RADAR_KEY_PASSWORD` — and the workflow prefers them
  automatically. (Same layout as `keystore.properties`, which is gitignored.)
- If the cache is ever evicted, a fresh key is generated and the next APK must be installed over an
  uninstalled app once. Making the repo private would keep the cached key genuinely private.

## 17. Deferred (v1.1+)

- **MT5 live bridge** (optional desktop helper over WebSocket) for byte-exact candles.
- Indicator parity harness against real MT5 export (CSV of MT5 indicator values vs ours, diff view).
- Parabolic SAR and Ichimoku: parity tables first, then as conditions.
- Cloud backup of alerts/journal, multi-device sync.
- Watch list auto-scans → "notify me when ANY symbol has a top-fit strategy".
- **One strategy × many markets** (the inverse of the Decide screen): pick a strategy and see which
  symbols suit it right now. Needs a scan loop over the watch list with the same evidence gate per
  symbol, and a result table — deliberately not built yet.
- **Walk-forward / out-of-sample validation.** With ~1000 bars per request the app can validate a rule
  set, but it cannot honestly split it into a training and a hold-out period (let alone several folds),
  and it has no years of history to do it with. Cheaper 80%: bucket the existing backtest trades by the
  market state at entry, so at least the per-regime picture comes from one honest sample. Building real
  walk-forward would turn an alerts app into a research platform — deferred on purpose.

## 18. Decisions taken (recap)

1. Alerts only — no trading, no API keys, no account linking. Ever.
2. 14 base strategies, long + short where legal, auto-ranked per condition tag; **manual combos always allowed**.
3. MT5 parity: MT5 formulas, MT5 defaults, server-time offset per symbol.
4. BTC-down guard: **soft** (rank down + red badge), not hidden.
5. News straddle: kept in the catalog, UI wired, **shipped in v1.1** with the calendar.
6. Added pet strategies: **FVG Retracement (ICT)** and **VWAP Reclaim**.
7. Default TFs — crypto 5m/15m + 1h/4h · forex 15m + 1h/4h · synthetics 1m/5m + 15m/1h ·
   metals 15m + 1h/4h/1d.
8. Stack: Kotlin + Compose + Room + coroutines, 3 modules, sources at repo root, unit tests in CI.
9. Public repo = `ibnusmanedoz/kash-moni-radar`; keystore never committed.
