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

Boom and Crash are catalogued at every published size — **150, 300, 500, 600, 900, 1000**
(`BOOM150N`/`CRASH150N` added in v2.5.1). Deriv's newer **Crash Boom Flip** indices (150/300/500/1000)
are deliberately **absent**: they are not on the public feed at all (95 live symbols, no `FLIP*`; the
price endpoint rejects `FLIP150` and its variants) and exist on MT5/cTrader only, so there are no
prices for the engine to read. `tools/deriv_probe.py` re-checks any candidate code before it is added.

**Stock MT5 server-time offset.** MT5 candles are stamped in *broker server time* (usually UTC+2/+3);
public feeds are UTC. Every candle is stored in **UTC epoch** and the app keeps a
`serverOffsetMinutes` per symbol (auto-detected for Deriv = 0, manual default +120 for forex/metals) so
that session logic, day boundaries and alerts line up with what you see in MT5. This is shown in
Settings and on the symbol card (e.g. `server UTC+2`).

---

### 4.1 The trend glyph (v1.10.1)

Each Markets row carries four ascending **signal bars** plus the raw reading (`ADX 31`). Direction is
the colour of the bars (green up / red down / amber ranging), strength is how many of the four stand
up. It exists because the tag alone ("trending up") cannot say *how hard* — and a markets list is
read at a glance, so the answer has to be a shape, not a word.

- **Length is a curve, not `adx / 100`**: 0 → 0%, 20 → 45%, 25 → 65%, 45+ → 100%
  (`TrendMeter.fill`). Raw ADX on FX, metals and indices lives between roughly 8 and 60, so a linear
  scale would leave every bar in the bottom third and read as broken. The two numbers spread apart are
  the app's own thresholds (`MarketReader.ADX_TREND` = 20, `ADX_STRONG` = 25), so a bar crossing the
  weak/strong line is visible, and a *strong* reading always stands at least 3 of 4 bars up.
- **Bars**: `TrendMeter.bars` = the fill rounded to the nearest quarter, floored at 1 bar for any
  reading above a dead-flat 5%, and 0 for nothing.
- **No reading is not flat**: `Trend.WARMING` (not enough bars yet) draws the bars **dashed and
  empty** — an empty *solid* glyph means "ranging", and the app must never present "I could not read
  this" as "flat" (same rule as `TrendTag.UNKNOWN` in §16).
- **What it is not**: movement strength is not a probability. The glyph never appears without the ADX
  number beside it, is never labelled "signal strength" or "confidence", and does not feed the
  ranker, the evidence gate or any alert rule. It is a reading, not a recommendation.
- **Scope**: Markets list only (deliberately). Not on the symbol sheet, Decide, the scan or alerts.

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
| **EMA / SMA** | any period | Standard; EMA seeded with SMA. `SMMA` (Wilder RMA, α = 1/n — the same recursion RSI/ATR/ADX use) and `LWMA` (weights 1…n, newest heaviest) also live in `MovingAverage` and are parity-tested, but the alert builder's MA conditions only expose `SMA`/`EMA` (`MaKind`) |
| **VWAP** | session | **UTC-day anchored, not exchange-session anchored**: price = typical `(H+L+C)/3`, weight = bar volume, running Σ(pv)/Σv, reset at every UTC-day boundary (`Vwap.compute(s, offsetMinutes)` shifts the day for a broker server). Feeds that carry no volume (all Deriv forex / metals / synthetics candles) let every bar weigh 1, so there it is a *time-weighted* average — the day's fair value, but not the exchange's volume VWAP. Anchoring to the 08:00 exchange opens is **not built** |
| **Pivots / swings** | fractal-style — **not built** | There is no pivot module. Structural stops use `TradePlan.swingStop` = the extreme of the last `lookback` bars (default 10) ∓ `0.2 × ATR` (default). That is a rolling extreme, not a left/right-confirmed 3/3 fractal; a real `Swings` helper is deferred (§17) |
| **Fair Value Gaps** | 3-candle | Bullish `candle[k−2].high < candle[k].low` (mirror for bearish) with `gap ≥ minAtr × ATR` (default `0.25`), **and** in `fvg_retrace` the gap must still be unfilled: the current bar dips into it and closes back out of its far side |
| **Supertrend** | period 10, factor 3.0 | MT5 ships **no** Supertrend, so there is nothing to match — this is the common TradingView/EA version: bands `hl2 ± factor × ATR(period)` (Wilder ATR, so the input stays MT5-consistent), each band only allowed to tighten while price stays on its side, flip when a close crosses the opposite band. **Seeding:** direction is +1 from the first bar where ATR is defined; a cold series has no history before that bar, so the first direction is arbitrary by construction |

Warm-up: an indicator is only reported once it has `period + buffer` candles. The UI shows
`warming up (37/50)` instead of a wrong number.

**Parity gate — which test covers what:** `Mt5ParityTest` (RSI, ATR, EMA/SMA, applied price, series
helpers, crossings), `Mt5ParityExtendedTest` (Stochastic, MACD, ADX, Bollinger) and
`Mt5ParityExtrasTest` (VWAP day reset + volume weighting + server offset, SMMA, LWMA, Supertrend
values *and* its trailing/warm-up invariants, FVG geometry, swing stop). Reference values come from
`tools/gen_reference_values.py`, `…_extended.py` and `…_extras.py` — independent Python
implementations of the MT5/published formulas over the same synthetic tape, so a drift on either side
fails the build.

**Local pre-push guard:** `app/` and `data/` need the Android SDK, which the phone does not have, so
before a push that touches them the phone runs `tools/kt_scan.py` — it strips comments, normal strings,
raw strings, char literals and backtick names, then checks every bracket and quote in every Kotlin
file (~0.3 s). It is not a compiler; it exists to catch the one failure mode this workflow actually
produced (a lost opening quote inside a concatenated string, which cost a CI round-trip while shipping
v1.8.0). Its own self-test is a deliberately broken file that it must flag.

---

## 6. Market condition engine

Computed on every candle close for each watched symbol × timeframe:

```
trend      : trending_up | ranging | trending_down | trend_unknown   (ADX 14 + EMA 20/50 order)
             strength: strong_trend (ADX ≥25) | weak_trend (20–25)
             maturity: early_trend (ADX still rising) | mature_trend (ADX rolling over)
volatility : quiet | normal | wild                        (ATR14 vs SMA(ATR,50): <0.7 / 0.7-1.5 / >1.5)
             compression = quiet ATR *and* a 20-bar span inside 3×ATR (the pre-breakout squeeze)
             erratic     = ATR14 > 2× its average — a FLAG on the state (shown as a pill), not a
                           volatility bucket: `volatility is …` only accepts quiet/normal/wild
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

### 7.1 Your core continuation setup (strategy #1: `pullback-ema`)

> **Pullback EMA** — trade continuations after a retracement.

**What the app actually runs** (`Strategies.kt`, `id = "pullback-ema"`) — every rule below is evaluated
on the **same series the alert is attached to**; there is no separate higher-timeframe pass in the code:

| | Rule as implemented |
|---|---|
| Long entry | `EMA20 > EMA50` (`MaCompare(20, 50, GREATER)`) **and** `Stochastic(14,3,3)` `%K` crosses back above `%D` while `%K` is still below 20 (`StochCross(ABOVE, zone = 20)`) |
| Short entry | `EMA20 < EMA50` **and** `%K` crosses below `%D` from above 80 (`StochCross(BELOW, zone = 20)`) |
| Stop | `1.5 × ATR(14)` from entry (`stopAtr = 1.5`) — ATR, not a swing level |
| Target | `2.0 ×` the risk (`targetR = 2.0`), i.e. 2R |
| Time-out | closed at market after `maxBars = 48` bars |
| Guards | `btc_filter`, `session in [london, ny]`, `volatility != wild` — picker/alert toggles, not part of the entry rule. The strategy's *metadata* also declares entry timeframes (M5/M15) and a "trend TF" (H1) used by the picker's likes/avoids, not by the rule itself |

**Not implemented** (the idealised form this section used to describe — listed so the gap is visible
rather than implied):
- an `ADX14 ≥ 20` confirmation on the entry series,
- "price pulls back *into* the `EMA20–EMA50` zone" — the only MA test is the 20/50 ordering,
- the "close back above `EMA20`" trigger (the `%K`/`%D` cross is the trigger),
- invalidation on an `htf_bias` flip,
- a swing-low stop (`TradePlan.swingStop` exists for manual trade plans; this strategy uses ATR).

Short is the exact mirror of the long rule.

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
| **Strategy watch** | symbol + (one strategy **or** any), level (`fits now` / `has enough evidence`), check cadence, once/repeat. **No conditions**: the engine re-runs the market's strategies on each close instead of testing chart conditions (§17.2) |

### 9.2 Condition vocabulary

This is the **shipped** vocabulary — `core/…/alert/Condition.kt`, one `@SerialName` per row (that
string is what your saved alerts store, so names never drift). Defaults are the MT5 defaults.

| Family | `@SerialName` | Condition (defaults) | Notes |
|---|---|---|---|
| Price | `price_cross` | level, `crosses above` / `crosses below` | |
| | `price_compare` | level, `is above` / `is below` | |
| | `price_touch` | level, `touches` | distance-to-level in ATR is **not** a condition |
| | `range_break` | `N` = 20, `crosses above/below` the N-bar high/low | |
| RSI | `rsi_cross` | 14, `crosses_above 30` / `crosses_below 70` | |
| | `rsi_compare` | 14, `< 30` / `> 70` / `above 55` / `below 45` | |
| Stochastic | `stoch_cross` | 14/3/3, `%K crosses %D`, optional `zone` (e.g. `< 20`, `> 80`) | the strategy trigger uses `zone = 20` |
| | `stoch_compare` | 14/3/3, `%K` or `%D`, `is above` / `is below` a level | |
| MACD | `macd_signal_cross` | 12/26/9, line `crosses above/below` signal | signal = SMA(9), iMACD |
| | `macd_zero_cross` | 12/26/9, line `crosses above/below` zero | |
| | `macd_hist_cross` | 12/26/9, histogram `crosses above/below` **zero** | |
| | `macd_hist_compare` | 12/26/9, histogram `>` / `<` a level | |
| | `macd_hist_turn` | 12/26/9, histogram turns bullish / bearish | |
| Moving averages | `ma_cross` | `SMA`/`EMA` (`MaKind`), 20 vs 50, `fast crosses above/below slow` | `SMMA`/`LWMA` are implemented and tested but not selectable here |
| | `ma_compare` | as above, `fast is above/below slow` | the `pullback-ema` entry rule |
| | `price_ma_cross` | period 20, price `crosses above/below` the MA | |
| | `price_ma_compare` | period 20, price `is above/below` the MA | |
| VWAP | `vwap_cross` | price `crosses above/below` the UTC-day VWAP (§5) | |
| Bollinger | `bollinger_cross` | 20 / 2.0, band = upper / basis / lower, `crosses above/below` | bandwidth-as-a-condition is **not** built — use `compression` instead |
| ADX / DI | `adx_compare` | 14, `above 25` / `below 20` / `falls_below 20` | |
| | `di_cross` | 14, `+DI crosses above/below −DI` | |
| Volatility | `atr_ratio_compare` | `ATR(14) ÷ SMA(ATR, 50)` `>` / `<` a level (default 1.5) | |
| | `volatility_is` | `quiet` / `normal` / `wild` (`VolTag`) from the condition engine (§6) | `erratic` (ATR14 > 2× its average) is a **flag** on the market state, surfaced as a pill — it is not selectable here |
| | `compression` | squeeze: 20-bar range inside `3 × ATR` **and** `ATR(14) < 0.7 × SMA(ATR, 20)` | |
| Trend | `trend_is` | `up` / `down` / `ranging` / `unknown` (`TrendTag`), with `minAdx` (default 20) | `unknown` = data unreadable, never a fake `ranging` |
| | `trend_shift` | new N-bar extreme (20) **and** Supertrend(10, 3.0) flip within 5 bars **and** `ADX ≥ 20` | the composite "reversal" condition |
| Supertrend | `supertrend_flip` | 10, 3.0, flips to bullish / bearish | |
| | `supertrend_dir` | 10, 3.0, direction is bullish / bearish | |
| Candles | `candle_pattern` | bullish / bearish × `any`, engulfing, pin bar, morning/evening star, strong close | three-candle FVG is its own condition, not a pattern |
| | `fvg_retrace` | side, `lookback` 20, `minAtr` 0.25 | unfilled gap + retrace into it (§5) |
| Volume | `volume_spike` | `volume ≥ 2 ×` its 20-bar average | no volume → never fires (Deriv forex/metals) |
| Session / news | `session_is` | London / NY / Asian, multi-select (default London **or** NY), DST-aware (§6) | |
| | `news_near` | window around a high-impact event: `beforeMin` 0, `afterMin` 30 | pauses alerts; needs the news calendar |

- Every numeric parameter is editable with an **`MT5` chip** that resets it to the MT5 default.
- Groups: `(A AND B) OR (C AND D)` supported, 2 levels deep max (keeps UI sane).
- **Test on last 500 candles** → list of hypothetical fires with time/price, plus what would have
  happened at 1R / 2R / 3R and whether the strategy's stop was hit first. No guessing: same engine.
- Anything a row above does *not* claim is not implemented — notably `inside_bar` patterns,
  "distance ≤ x·ATR" price levels, Bollinger bandwidth conditions and a standalone pivot/swing
  condition.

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
- **Strategy watches** (§17.2) take a separate path: they are not condition alerts, so they skip the
  WS subscription and the condition fetch. Once per close of the rule's own timeframe the engine
  loads that one market's strategy candles, asks `ScanEngine` whether anything is available there,
  and speaks only on a hit. One check per bar, one market per rule.
- Battery: single WS, no tick loops, nothing evaluated between closes unless asked.

### 9.4 Notifications

- Heads-up notification: title = symbol + TF + direction, body = the conditions that fired +
  price; actions **Open in MT5** · **Snooze 15m** · **Dismiss**.
- Sound per alert (system picker) + vibration pattern; **quiet hours** in Settings.
- Grouped under one channel per alert group; ``` rated by importance; optional "sticky until opened".

### 9.5 Journal

- Auto log of every fired alert: alert name, strategy, symbol, TF, direction, condition snapshot,
  price, server time + UTC, feed.
- **"I took it"** (shipped in v1.9.0) — each fired alert can be answered *taken* / *skipped*, with the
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
  (no order data, by design).

---

## 10. Screens (Material 3, dark-first, 5 tabs)

| Tab | Contents |
|---|---|
| **Home** | Alert on/off list (swipe to mute), last fired, feed health, "Decide for [symbol]" shortcut, today's P&L-free stats (fires, hit rate) |
| **Markets** | Searchable MT5-named symbol list grouped by class, live price + **trend glyph** (four signal bars, §4.1) + ADX number + condition tag chip, tap → symbol sheet |
| **Decide** | the strategy picker (§8): condition tag header, top-3 cards, backtest table, "Set alert" |
| **Alerts** | builder (price / indicator / strategy / manual combo), saved alerts, test-on-history, sound & cooldown |
| **Journal** | fired alerts + "I took it" tracking, filters, stats by strategy |
| *Settings* (via top-bar) | feeds, symbol mapping + server offset, MT5-defaults global toggle, notifications/quiet hours, theme (dark/light, accent teal-gold), data retention, backup/export, about · **Tools**: Trade plan · News calendar · **Scan markets** (§17.1) · Backup & restore |

Interaction notes: symbol sheet = price, sparkline, condition tag, quick price alert, "Decide";
every list is lazy-composed; **no charts** (v2.5.0 — the trader charts in MT5; what Radar draws is
numbers: plan lines, levels in R/pips, the backtest equity curve).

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
- Charts: none (v2.5.0). Price charting happens in MT5; the app keeps `core/chart/Plots.kt` (plot
  catalogue + arithmetic, tested) for a possible return, and draws only the backtest equity curve.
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
- Before every push: `python3 tools/kt_scan.py`. It is not a compiler, but it catches the two things
  that have actually cost us a CI round trip — mangled brackets/quotes (the `edit_file` damage) and
  **`@Composable` theme tokens read inside a plain draw lambda** (`Modifier.drawBehind { }`,
  `Canvas { }`, `onDraw`), which the compiler rejects with "@Composable invocations can only happen
  from the context of a @Composable function". Hoist the colour into a `val` above the lambda.
  (Added in v1.10.1 after exactly that error went to CI: the scanner reproduces it locally in 0.4 s.)

## 16. Milestones

| # | Deliverable | Done when | State |
|---|---|---|---|
| **M1** | Repo + skeleton + CI | public repo builds a debug APK (empty Compose shell) | ✅ **done** — build #2 green, APK published to the `latest` release; `:core` already carries the SMA/EMA/SMMA/LWMA + RSI + ATR parity gate (14 tests) |
| **M2** | `core` indicators + parity tests | RSI/Stoch/MACD/ADX/ATR/BB match MT5 reference tables | ✅ **done** — RSI(Wilder), Stoch 14/3/3, MACD(SMA signal), ADX, ATR, BB 20/2, EMA/SMA/SMMA/LWMA, VWAP, SuperTrend + candle patterns, all against the reference tables in `:core:test` (72 tests; parity gate now also covers VWAP, SMMA/LWMA, Supertrend, FVG geometry and the swing stop — `Mt5ParityExtrasTest`, §5) |
| **M3** | Feeds + candles + condition engine | live candles from Binance + Deriv on screen with correct condition tags | ✅ **done** — Binance spot/futures (DNS fallback + OKX), Deriv over one shared socket, metals feed, quote cache so Markets paints instantly |
| **M4** | Alerts (price + indicator + manual combo) + notifications + service | an alert fires on candle close with the phone locked | ✅ **done** — condition builder (30+ conditions), on-close / intra-candle, alarm-style full-screen ring over the lock screen, quiet hours, re-rings, Telegram copy, BUY/SELL vibration, BTC-flip guard |
| **M5** | Strategy catalog + backtester + Decide screen | top-3 recommendation with backtest table on live data | ✅ **done** — 14 strategies (long+short), market state, cost-aware backtester, ranker, Decide + Strategies tabs, "use strategy" → prefilled alert |
| **M6** | Journal + "I took it" + polish + release | signed release + v1.0.0 tag | ✅ **done (v1.9.0)** — journal logs every fire with its grade and the conditions that were true, and each entry can be answered *taken / skipped* with a result in R (`Journal` + `JournalStats`, 9 core tests), a record header with a hard "too few trades" rule under 20 closed trades, breakdowns by grade and symbol, an unanswered badge on the Journal tab, and the new CSV columns. Rolling release APK on `latest`. The `v1.0.0` tag became **v1.9.0** — the app was long past 1.0 by the time journaling shipped |
| **S2** | Stage 2 alerts | two-step, multi-timeframe and pattern/momentum alerts that grade themselves | ✅ **done** — two-step rules, confirmations on other timeframes, candle patterns, SuperTrend (flip/direction), volume spikes, news pause window, A/B/C grading on every fire |
| **S3** | Trade plan, calendar & backup | stop/target/size from your risk %, calendar screen, backup/restore | ✅ **done (v1.6.0)** — `TradePlan` + the Trade plan screen (entry/stop/target in R, position size, "don't chase" check, one-tap alert at the entry), News calendar screen (week's events, which alerts pause, live window), Backup & restore screen (alerts + settings JSON, journal CSV). Engines: `TradePlan`, `NewsCalendar` + ForexFactory `NewsFeed`, `Backup` |
| **S4** | Honesty pass | the app stops over-claiming: no fake `ranging`, real session clocks, evidence-gated recommendations | ✅ **done (v1.7.0)** — DST-aware `Session` (London/NY exchange clocks, Asian fixed UTC), `TrendTag.UNKNOWN` + strength/maturity/age + compression, the `erratic` flag, `trend is …` / `volatility is …` / `squeeze` / composite `trend shift` conditions, `Ranker` evidence gate (`MIN_TRADES = 20` + positive expectancy before a setup is *recommended*), UNKNOWN/evidence pills on Decide. Ships with the docs + parity addendum: §5/§7.1/§9.2 rewritten to match the code, parity gate extended to VWAP/SMMA/LWMA/Supertrend/FVG/swing stop (72 core tests) |
| **S5** | **Scan markets** (one strategy × many markets) | the inverse of Decide: pick one strategy, rank every market by measured behaviour *and* by whether its live state fits — with the selection-bias and request-budget guards | ✅ **done (v1.8.0)** — `ScanEngine` + `ScanRow`/`ScanResult` (pure, 13 core tests), `MarketScanner` (one load per market, skip-on-error, Stop), Scan markets screen in Tools with strategy/scope/bars pickers, per-row verdict and "left out" list. Every headline number carries its sample size; unproven samples sort last and are marked. Plan vs build in **§17.1** |
| **S5 inputs** | Scan scope and cap | the user picks which markets a sweep covers and how many | ✅ **done (v1.9.0)** — four scopes: **My alerts** (the symbols with an enabled alert — the watchlist the app already knows), **By session** (`ScanEngine.tradesIn`: forex/metals only in London/NY, crypto and synthetics around the clock; Tokyo not offered, no strategy is built for it), **Manual list** (`AppSettings.scanManualSymbols`, edited on the screen or in Settings), **Market class**. The 40-market cap moved out of the code into `AppSettings.marketCap` (10–100, clamped by `ScanEngine.cap`, surfaced in Settings › Scan) |
| **S8** | **Trend glyph in the Markets list** | a markets list read at a glance must say *how hard* a market is moving, not just which way, and must never dress "I cannot read this yet" up as "flat" | ✅ **done (v1.10.1)** — design in **§4.1**. `core/strategy/TrendMeter.kt` (`fill` = 0→0%, 20→45%, 25→65%, 45+→100%; `bars` = that rounded to the nearest quarter, 0 only below a dead-flat 5%), private `TrendBars` in `app/.../ui/MarketsScreen.kt` (colour = direction, count = strength, `ADX nn` printed beside it, dashed + empty when `Trend.WARMING`), single-line ellipsised row label now that the row is busier. 6 new core tests guarantee the curve is monotone and that the bar count can never disagree with which side of 20/25 the reading is on. UI reading only: not in the ranker, the evidence gate or any alert. Deliberately Markets-list-only |
| **S7** | **Levels on the alert + your real fill** | an alert must arrive as a plan (entry, stop, target, risk, R:R) and the journal must measure what you actually did, not what the signal bar would have done | ✅ **done (v1.10.0)** — `core/plan/Levels.kt` (`LevelSet`/`Levels`/`Settle`), `Instrument.digits` + `Points` (points/pips table), `AlertRule.strategyId`, `FireEvent.levels/entryPrice/exitPrice/settledHow`, `Journal.rFor/fillSlippage/avgSlippagePoints` + `measured/priced/avgSlippageR` stats. The plan line rides the notification, the ringing screen and the Telegram copy; the *I took it* dialog takes your fill, redraws risk/R:R/slippage from it, offers a re-anchored stop, and can settle the trade from the candles with the backtester's own algorithm. 17 new core tests, including backtest↔levels parity. Design in **§17.3** |
| **S6** | **Strategy watches** — "tell me when a set-up appears here" | the answer to "this market has nothing yet": watch for *evidence* to appear, not a price to be hit | ✅ **done (v1.8.0)** — `StrategyWatch` on `AlertRule` (no conditions), engine check per candle close, `WatchLevel` = `fits now` / `has enough evidence`, quiet one-shot defaults, UI on Decide (whole market + held-back rows), strategy detail, every scanner row, and its own manage dialog in Alerts. Design in **§17.2** |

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
- Watch list auto-scans → "notify me when ANY symbol has a top-fit strategy". **Half shipped** in
  v1.8.0: you can watch one market for *any* strategy (§17.2), but there is still no watch over a
  whole watch list, because that would mean re-reading every listed market on every bar.
- **One strategy × many markets** — the inverse of the Decide screen: name one strategy, rank many
  symbols by how it actually behaves there and by whether the market's *current* state suits it.
  **Built in v1.8.0** (§17.1), together with the per-market strategy watch (§17.2).
- A real **`Swings` / pivot module** (N-bar left/right fractal, default 3/3): §5 ships only the
  rolling-extreme `TradePlan.swingStop`, and §9.2 has no standalone swing condition.
- **Walk-forward / out-of-sample validation.** With ~1000 bars per request the app can validate a rule
  set, but it cannot honestly split it into a training and a hold-out period (let alone several folds),
  and it has no years of history to do it with. Cheaper 80%: bucket the existing backtest trades by the
  market state at entry, so at least the per-regime picture comes from one honest sample. Building real
  walk-forward would turn an alerts app into a research platform — deferred on purpose.

### 17.1 Stage S5 — **Scan markets** (one strategy × many markets)

**Status: shipped in v1.8.0** (`ScanEngine`, `MarketScanner`, `ScanScreen`, 13 core tests). The design
below is kept as the plan; the "built" notes record every place the shipped code differs from it, so
this section can be trusted as documentation rather than aspiration.

#### What it is — and what it must never look like

Decide answers "which strategy suits *this* symbol right now". Scan answers the inverse:
"**I have decided to trade this one strategy — which markets suit *it* right now, and how has it
actually behaved there?**" It stays alerts-only (no orders, no keys — §18). It is a screening tool,
so every screen state has to make the sample size impossible to miss: this feature is where
selection bias would do the most damage, because the natural human reading of a sorted table is
"top row = the best market".

#### Where it lives

Settings › Tools › **Scan markets**, plus a **"Scan with this strategy"** button in the strategy
detail sheet on the Strategies tab. Result screen is its own route (it is a table, not a pill list).

#### Inputs (5, all defaulted)

| Input | Default | Options / limits |
|---|---|---|
| Strategy | the one you came from, else `pullback-ema` | one of the 14 in `Strategies.all` |
| Entry timeframe | app's current TF for that symbol class | only the strategy's own `entryTf` list — the rules were written for those |
| Scope | **My watch list** | watch list · Markets-visible favourites · all symbols of the strategy's `markets` classes (hard cap **40**) |
| Bars | 1000 | 500 (fast) · 1000 · 2000 (slow) — history depth is the honest limit of the whole exercise |
| Options | fits-now first **on**, validated-only **on** | plus "cached only" (zero requests) and "include shorts/longs" display filter |

#### Core API (JVM-testable, no Android, no network)

```kotlin
data class ScanRequest(
    val strategyId: String,
    val timeframe: Timeframe,
    val bars: Int = 1000,
    val minTrades: Int = Ranker.MIN_TRADES,     // one source of truth with the Decide screen
)

data class ScanRow(
    val symbol: String,
    val marketClass: MarketClass,
    val trades: Int,
    val wins: Int,
    val winRate: Double,
    val expectancyR: Double,      // mean R after costs, from Backtester — same money math as Decide
    val totalR: Double,
    val profitFactor: Double?,    // null = no losing trade in the sample (never print "∞" bare)
    val maxDrawdownR: Double,
    val evidence: Ranker.Evidence,// THIN / NEGATIVE / OK / UNKNOWN
    val fitsNow: Boolean,         // live state satisfies the strategy's likes/avoids
    val state: MarketState?,      // for the tag line under the symbol
    val error: String?,           // skip reason: no data · too few bars · feed error · unsupported
)

data class ScanResult(
    val request: ScanRequest,
    val rows: List<ScanRow>,
    val tested: Int,
    val usable: Int,              // symbols that produced a usable series
    val skipped: Int,
    val expectedByChance: Double, // usable × P(a profitable-looking sample by luck alone)
    val cancelled: Boolean = false,
)

object ScanEngine {
    /**
     * Sequential by design (request budget, below). [load] is injected: the app passes the feed,
     * tests pass fixtures, so the whole engine is unit-testable. [onProgress] streams rows to the UI.
     */
    suspend fun scan(
        request: ScanRequest,
        symbols: List<Pair<String, MarketClass>>,
        load: suspend (symbol: String, tf: Timeframe, bars: Int) -> CandleSeries?,
        onProgress: (done: Int, total: Int, row: ScanRow) -> Unit = { _, _, _ -> },
    ): ScanResult
}
```

- Reuses `Backtester.run` with the strategy's **fixed default exit** (`stopAtr`, `targetR`,
  `maxBars`) for every symbol, so rows are comparable. **No per-symbol stop tuning** — that would
  curve-fit the screener itself, which is the one thing this feature must not do.
- Reuses `Ranker.Evidence`/`MIN_TRADES` so Scan and Decide cannot disagree about "enough evidence".
- `fitsNow` comes from the live `MarketState` + the strategy's `likes`/`avoids`, **not** from the
  backtest: "fits now" is a state claim, "expectancyR" is a history claim, and they are shown
  separately precisely so they can contradict each other.
- Cancellable: a coroutine job; leaving the screen cancels it and returning rows are kept.

#### Ranking rules (order matters — this is the anti-hype part)

1. `fitsNow = true` first, then validated samples (`trades ≥ minTrades && expectancyR > 0`), then the rest.
2. Sort by `expectancyR` **only among rows with ≥ `minTrades`**; `THIN` rows always sit at the end
   with their mean R still visible but greyed, so a 3-trade fluke can never top the table.
3. The header always states `tested / usable / enough-trades` and the strategy × timeframe. There is
   no screen state that shows one "best market" without its trade count.
4. Print `expectedByChance`: at ~40 markets, a 20-trade sample and a near-coin-flip hit rate, roughly
   1–2 markets will look profitable on noise alone → "by luck alone ≈ X of Y markets would look
   profitable at this sample size".
5. `profitFactor = null` renders as `—*` with "no losing trade in this sample — that is not proof of
   an edge".
6. Drawdown in R (never a bare %), and expectancy is the primary sort key rather than win rate.

#### Request budget (why this is staged, not free)

A cold 40 × 1000-bar sweep is 40 history fetches plus live subscriptions — the largest request
budget in the app. Rules:

- strictly **sequential**, one symbol at a time, small delay after a failure;
- **skip-on-error**, never retry inside a scan (an errored symbol becomes a row with `error`);
- use the quote/history **cache first**: if a symbol already holds ≥ `bars` bars, do not re-request;
- **"Cached only"** toggle = a zero-request scan over what the app already has;
- hard caps: ≤ 40 symbols, ≤ 2000 bars; refuses to start if a scan is already running;
- on mobile data: **one** confirmation dialog with the symbol count before a cold sweep (max once per session);
- progress UI `12/40 · EURUSD` with Cancel; rows stream in so stopping early keeps the finished ones.

#### Screen sketch (Material 3, dark-first)

- Header: strategy + entry TF + a `Change` chip (reopens the inputs) + the honesty line
  (`40 tested · 37 usable · 9 with ≥20 trades · by luck ≈ 1–2`).
- Table columns: `symbol | now (state tag) | trades | win% | exp R | total R | PF | max DD | fits now`.
  Tapping a row opens that symbol's Decide view with this strategy pinned.
- Colour: validated positive expectancy neutral-positive; thin grey; negative grey-red. "Fits now" is
  a small dot on the left edge, never a loud badge.
- Footer: "Same fixed exit as the alert preset (1.5 × ATR stop · 2R target · 48-bar timeout).
  A starting point, not a signal."
- Empty/error states: "no symbol has enough history at this timeframe yet", "feed offline — showing
  cached rows only".

#### What was actually built — and where it differs from the plan

| Planned | Built in v1.8.0 |
|---|---|
| `ScanEngine` with an injected loader | `ScanEngine` is pure and **takes candles, not a loader** (`SeriesBag`). All I/O lives in `data/…/engine/MarketScanner`, which is also what the Decide screen and the watches call — one loader, three callers, so they can never disagree |
| `expectedByChance` from sample size | `luckExpected` = **half the tested markets** (what a coin flip would produce) plus `verdict()`, which always names the tested count, the positive count and the coin-flip count. A crude, explainable model beats a fake-precise one |
| "cached only" toggle, `cancelled` flag | **Stop** button (rows collected so far are kept, `"stopped after N of M markets"` is added to the skipped list) · sequential loads, 40-market cap, skip-on-error with the reason · no cached-only switch |
| Lazy list of rows | Plain list, but ranking is where the honesty lives: group 0 = fits now, group 1 = validated (by expectancy), group 2 = everything else (by **sample size**, so a 4-trade 1.8R can never out-rank a 50-trade market) |
| Fits-now = ranking above a bar | Exactly the Decide screen's rule: `Evidence.VALIDATED` **and** score ≥ `Ranker.NO_EDGE_BELOW`. Costs: scanning and Decide now both charge `Backtester.costPct(marketClass)` per trade (the old Decide screen backtested gross — fixed in v1.8.0, which is why §8 recommendations are now net of spread/fees) |
| 7 acceptance criteria | 13 tests in `ScanEngineTest`: scope/cap, entry-timeframe need, skipped markets, evidence-vs-sample integrity, the sort order, the verdict text in three regimes, `—*` profit factor, availability vs timing, cost deduction, per-class strategy legality |

#### Acceptance criteria (all checkable in `:core:test`, except the review-only #7)

1. Ranking on fixtures: fits-now first, thin samples last; `expectancyR` equals the `Backtester`'s
   mean R for the same series (parity between the two code paths). — ✅ `ranking puts a fits-now market first…`
2. A symbol with fewer than `maxBars + warm-up` bars becomes a skipped row with a reason — never a
   `0 trades / 0.00 R` claim. — ✅ `a market without the entry timeframe is reported, not guessed`
3. Cancelling mid-scan returns the finished rows with a reason — changes nothing else. — ✅ (Stop path,
   verified in the run; the reason is appended to the skipped list)
4. `expectedByChance` rises with the number of usable symbols and falls with sample size. — ✅
   `luckExpected` = tested/2, asserted in `verdict names the sample size and what luck alone would give`
5. No request is issued for a strategy whose candles are missing, and each timeframe is fetched at
   most once per market. — ✅ `evaluate only reads strategies whose own candles are present`; the
   "at most once" half is by construction in `MarketScanner.load` (one request per timeframe per market)
6. Determinism: two runs over the same fixtures give identical rows in identical order. — ⚠ covered by
   the total ordering asserted in `ranking puts a fits-now market first and thin samples last` rather
   than by a dedicated run-twice test; the engine is pure and the comparator is total, so equal inputs
   cannot reorder
7. (Review) No UI state exists that shows a top market without its trade count and the tested/usable line. — ✅
   (checked by hand on the built screen: every row shows trades · win% · exp R · total R · PF · max DD,
   and the screen leads with the verdict text that names the denominator)

**Effort (actual):** one session for `core` + tests, one for `MarketScanner` + the screen. No change
to the feeds or the store.

### 17.2 Stage S6 — **Strategy watches** — "tell me when a set-up appears here"

**Status: shipped in v1.8.0** (card wording corrected in **v1.9.1**). This is the answer to the thing
that annoyed the user about Decide: *the market says "nothing available yet" — so how do I stop
checking back?*

> **v1.9.1 fix.** The card used to sit *above* the picks and open with *"Nothing worth taking on SYMBOL
> yet?"* — while the same screen listed a recommended set-up, and its button offered to "notify me when
> something fits the market". It now takes `picksNow` (the Decide screen's recommendation count), moves
> **below** the picks, and with picks on offer reads *"N set-ups are on offer on SYMBOL right now. Radar
> can still speak when the next one appears…"* with the button **Notify me about the next SYMBOL set-up**.
> The "nothing yet" wording is only shown when nothing is on offer, so the screen can no longer claim a
> market is empty while recommending something on it.

#### What it is

A **watch is an alert with no conditions** (`AlertRule.watch != null`, `StrategyWatch` in
`core/…/alert/Watch.kt`). Instead of asking "is this price/indicator true on this bar", it asks the
same question the Decide screen asks: *is any strategy on this market past the evidence bar — and is
the market set up for it right now?*

| Field | Meaning |
|---|---|
| `symbol` | the market you keep looking at |
| `watch.strategyId` | one strategy, or **null = any strategy legal on that market** |
| `watch.level` | `FIT_NOW` = enough evidence **and** the current state fits (the Decide screen's own pick rule) · `VALIDATED` = enough evidence whatever the market is doing (earlier, noisier) |
| `watch.bars` | history of the evidence test, default 1000 |
| `timeframeMin` | **cadence**: how often it is checked — once per close of this timeframe |
| `repeat`, `cooldownMin` | normal alert plumbing. Default for a watch: **once, then switch itself off**; no alarm (`ring = false`) — a set-up appearing is news, not a level being hit |

#### How the engine treats it (`AlertEngine.runWatches`)

1. Skip watches in the condition path entirely — empty conditions never count as a signal, so a watch
   can never fire through `AlertEvaluator`.
2. Once per closed bar of the watch's timeframe (with the same close grace as every other alert):
   resolve the strategy list (`[one strategy]` or `ScanEngine.legalFor(symbol)`), then
   `MarketScanner.load` **that market only**.
3. `ScanEngine.availability` → `Availability.qualifies(watch)`: the best candidate that satisfies the
   level, or nothing.
4. On a hit the fire goes through the normal `afterFire`/notification/Telegram/journal path, with the
   details spelling out why: strategy, direction, timeframe, trades, win rate, expectancy per trade,
   bars tested, and whether costs were included.

#### Cost, honestly

One check = one load of that market (its entry timeframes at 1000 bars, trends at 300, plus BTC 4h for
crypto), once per closed candle. On a 15m watch that is ≤4 checks an hour on **one** market. On a 1m
watch it is 60 — so the UI says this out loud and suggests keeping watches to markets you actually
trade. There is deliberately **no** whole-watch-list version of this yet (§17).

#### Where you meet it

- **Decide** — a "Watch this market" card, shown right under "Nothing to recommend now", with the
  level chips and the cadence chips; and a "🔔 Tell me when this becomes available" button on every
  held-back strategy.
- **Strategy detail** (Strategies tab) — watch one strategy on the symbol you already picked.
- **Scan markets** — every row has "🔔 Tell me when this fits".
- **Alerts** — watches list and behave like any other alert; tapping one opens a small dialog (level,
  cadence, on/off, repeat, **re-arm**, delete) instead of the condition builder, because there is
  nothing to build.

#### Tested (`StrategyWatchTest` ×4, plus the watch half of `ScanEngineTest`)

- `a watch rule has no condition to fire on` — a watch rule carries no conditions, so the condition
  path can never see it as a signal.
- `evidence and timing are different questions` — `Availability.qualifies`: a strategy with evidence but
  no set-up stays quiet for `FIT_NOW` while it speaks for `VALIDATED`; a strategy that is not in the
  pool never fires at any level; and `qualifies` works for "any strategy" as well as for one id.
- `an empty market says why it is empty` — a watch on a market with nothing to report still gets a
  reason, so the journal line is never blank.
- `the summary says what it waits for and how often it looks` — the alert list text names strategy,
  level and cadence.
- `a watch survives the JSON round trip the alert store does` and `older saved alerts stay plain
  alerts` — watches persist, and alerts saved before v1.8.0 (no `watch` key) still load as plain alerts.

---

### 17.3 Stage S7 — **Levels on the alert, and your real fill** (M7)

**Status: shipped in v1.10.0** (versionCode 13). This closes the hole the user found the moment the
first alert rang: *the alert tells me something happened — where is the stop?*

#### What it is

1. **Every strategy-driven alert now carries levels when it fires.** `Rule.strategyId` is saved when
   the app builds an alert out of the pick (`DecideScreen.alertFromStrategy`,
   `StrategiesScreen.alertFor`), and `AlertEngine.runRule` turns the strategy's own exits — the ones
   `Backtester` used, stop = `stopAtr` × ATR(14), target = `targetR` × that risk — into prices on the
   bar that fired. Watches do the same for the strategy that just became available, off that
   strategy's entry timeframe (`AlertEngine.runWatches`).
2. **The notification, the ringing screen and the Telegram copy all carry the plan line:**
   `SL 2646.80 · TP 2656.40 · risk 320 pts (0.12%) · R:R 2.0 · costs 0.05%`. A manual condition alert
   has no exit rule of its own, so it carries no levels and says so instead of inventing them.
3. **The journal asks for the price you actually filled at**, because between the alert and the tap
   the market moves. The levels are then redrawn from *your* entry: risk, risk %, R:R, the slippage
   against the signal bar in R, and (on request) a stop and target re-anchored to the fill so the risk
   distance stays `stopAtr` × ATR. Structural stop (default) vs re-anchored stop is a visible choice,
   not a hidden one.
4. **Two ways to close a trade:** type your exit price (R is computed from your fill and the stop the
   alert carried), or **settle it from the candles** — replay the bars after the alert bar with
   `Levels.settle`, the same algorithm as `Backtester` (stop before target when a bar touches both,
   time-out after `maxBars`, round-trip cost taken off).
5. **Honest units.** `Instrument.digits` (EURUSD 5, USDJPY 3, XAUUSD 2, XAGUSD 3, `stpRNG` 1) plus
   `Points` decide what "a point" is; FX is shown in pips (10 points), everything else in points.

#### New core, all unit-tested (`LevelsTest` ×11, `FillJournalTest` ×6)

- `core/plan/Levels.kt` — `LevelSet` (serialisable: entry, stop, target, ATR, stopAtr, targetR,
  costPct, maxBars, `LevelSource`), `Levels.fromStrategy/atrAt/atYourFill/settle/settleAt/planLine/`
  `lines/slippageText/settleText`, `SettleReason`, `SettleResult`.
- `core/market/Instruments.kt` — `Instrument.digits` + `Points` (digit table, point size, pips,
  formatting). A user-typed Binance pair gets its size from the price.
- `AlertRule.strategyId`; `FireEvent.levels/entryPrice/exitPrice/settledHow`;
  `Journal.rFor`, `Journal.fillSlippage`, `Journal.avgSlippagePoints`, and `JournalStats.measured/`
  `priced/avgSlippageR`.
- Parity test: a trade taken from `Backtester.trades` and the same trade rebuilt with
  `Levels.fromStrategy` + `Levels.settle` must land on the same exit bar and the same R. If those two
  ever drift, the app is quoting a plan it never tested.

#### Limits stated in the app, not in a footnote

- Radar's candles are the public feed, not your broker's: the settlement is a close approximation, and
  it assumes the stop and target were resting orders. If you moved the stop, took the trade to
  break-even or bailed early, type your exit price instead.
- The settle replays from the alert bar, over closed bars only — the still-forming bar is dropped
  (`CandleSeries.closedOnly()`), so a half-built candle can never decide a trade the backtest would
  still call open. Enter later than the alert bar, and the right move is to type your own
  exit.
- Settlement starts from the bars after the alert, so an alert that ran into its stop before you
  entered is still shown as a stop — the app cannot know your fill time, only your fill price.

#### Not in v1.10.0 (deliberate)

- No notification action button: tapping the notification still opens the app, and the journal's
  *Needs an answer* queue is the one-tap path to the dialog.
- Manual condition alerts still get no levels (they have no exit rule to draw them from); the next
  step, if wanted, is two optional fields on the rule (`stopAtr`, `targetR`).
- Lot sizing stays in Settings › Tools › Plan rather than on the fired card.

---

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
10. Evidence first: every recommendation, scan row and watch needs ≥20 trades **and** a positive
    expectancy **after** that market class's costs. The Decide screen charges the same costs as the
    scanner since v1.8.0.
11. A sweep never hides its denominator: tested markets, positive count and coin-flip count are shown
    together, and unproven samples are sorted last (§17.1).
