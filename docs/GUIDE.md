# Kash Moni Radar — User Guide

**Know the setup before the move.**

Version 1.10.1 (build 14) · December 2026 · Android · alerts only

---

## 1. What Radar is — and what it is not

Kash Moni Radar is a **trade companion** for one trader who trades everything: crypto (spot and
futures), forex, Deriv synthetics and metals (gold, silver), long and short.

It does three jobs, in this order of importance:

1. **Alerts** — price alerts and indicator alerts that fire reliably in the background, on candle
   close or intra-candle, with one condition or many combined.
2. **Strategy selection** — it tells you which of the 14 built-in strategies fits the market in front
   of you *right now*, backed by a backtest on that exact symbol, and pre-fills an alert for it.
3. **Screening** — Scan markets (one strategy, every market) and Strategy watches (tell me when a
   set-up appears here, so you stop checking back).

What it deliberately does **not** do:

- No auto-trading, no order execution, no API keys, no account linking, no balances.
- No copy-trading, no signal marketplace, no social features.
- No exchange authentication of any kind. All data is public market data.
- No "AI will do it for you" — Radar ranks, times and explains. You decide and you execute.

Radar never asks for a password, a key or a card number. If any screen ever does, something is wrong
and you should close it.

---

## 2. Install and first run

### 2.1 Get the APK

The phone build is published as a rolling release:

`https://github.com/ibnusmanedoz/kash-moni-radar/releases/latest/download/KashMoniRadar.apk`

On the phone, open that link, download the file, and install it. Android will ask you to allow
installing from this source the first time — that is normal for a personal build. The app installs
over the previous version and keeps your alerts and settings (updates do not wipe data).

### 2.2 First-run checklist

Open **Settings** (top-right) and work down the first two cards. Both turn green when they are
satisfied.

**Phone setup**

- **Notifications allowed** — if it is amber, tap *Allow*. Without this, alerts are computed but
  never shown.
- **Battery: unrestricted** — tap *Fix* and set the app to *Unrestricted* (or *Don't optimise*).
  Android otherwise sleeps the monitoring service and alerts arrive late or not at all. This is the
  single most common cause of "my alerts stopped firing".
- **Full-screen alarms are blocked on this phone** — tap *Allow* to enable the full-screen alarm
  permission. Without it, an alarm-style alert still rings but cannot take over the screen.

**Monitoring**

- Shows how many alerts are on, when the last check happened, and the last feed problem, if any. A
  green dot means the background service is running.

**Data feeds** (further down)

- Tap **Check data feeds**. Radar tests every price source from this phone and lists each one with a
  tick or a cross: Binance spot (two hosts), Bybit spot, Binance futures, Bybit perpetuals, OKX spot,
  OKX perpetuals, and Deriv for synthetics, EURUSD and gold. If a market shows no data, this screen
  tells you which source failed and why.

### 2.3 Updating

Download the newest APK from the same link and install it over the old one. The version is shown in
**Settings › About**. Your alerts, journal and settings survive the update.

---

## 3. The screens

Five tabs along the bottom: **Markets · Decide · Strategies · Alerts · Journal**. Settings opens from
the gear icon in the top bar and contains everything else, including the tools (Plan, News, Scan
markets, Backup).

### 3.1 Markets

The list of markets Radar can read. Search by name or symbol and add any Binance pair, Bybit or OKX
instrument, or Deriv symbol (synthetics and the forex/metals Radar maps). Each row shows the
instrument, its market class and its primary timeframe. Tap a market to see what Radar reads on it —
price, RSI, stochastic, MACD, ADX and ±DI, EMA 20/50, Bollinger and ATR on the current bar, MT5 default
settings.

**Three things you can do from that sheet (v2.5.3).** **New alert** builds an alert on that market and
timeframe. **Pick a strategy** hands the market to the **Decide** tab (§3.2), which opens on it and
tells you which strategy fits right now — it is the short path from *"this one is moving"* to *"here
is the setup"*, and it also becomes the market Decide remembers next time you open the tab.
**Plan a trade** goes straight to the planner with the symbol and timeframe filled in. Tap outside the
sheet to close it.

**"Getting ready" sits inside this list (v2.5.1).** On a busy day a couple of dozen markets are one
step from firing, and the card that lists them used to be pinned above the markets — it grew taller
than the screen and the market list had nothing left to scroll in. It is now the first row *of* the
list and starts collapsed: one line reading `BTCUSDT.P, ETHUSDT.P, SOLUSDT.P +21 more`. Tap **Show
list (24)** to open the rows, **Hide list** to close them again. On the Alerts tab it still opens by
default, because there the alerts are the point. Scrolling past it always reaches the markets.

**The trend glyph (v1.10.1).** Beside the tag on every row sits four little ascending bars and the raw
reading — `ADX 31` for example.

- **How many bars stand up = how hard the market is moving.** One bar is barely moving, four bars is a
  strong push. The colour tells you which way: green up, red down, amber ranging.
- **The reading is the evidence.** The bars are drawn from ADX through a curve that spreads the useful
  range out — 0 → nothing, 20 (Radar's "a trend exists" line) → just under half, 25 ("strong") → about
  two thirds, 45 or more → full. A flat `adx / 100` bar would sit in the bottom third forever and look
  broken, which is why it is not drawn that way.
- **A dashed, empty glyph means "no reading yet"**, not "flat". That happens on a market that has not
  warmed up — not enough candles for the indicators. A flat market draws empty bars with a hairline
  outline; an unreadable one draws dashed ones. Different things, different look.
- **It is strength, not odds.** A full bar means the market is moving hard in one direction — it does
  not mean the next trade is more likely to work. Radar keeps the glyph out of the ranking, the
  evidence gate and every alert rule, and always prints the number next to it so you can judge the
  shape against the actual reading.
- **The rule of thumb Radar holds itself to:** below ADX 20 the glyph never shows more than two bars,
  and at ADX 25 or above it never shows fewer than three. Anything in between is judgement you can
  see: two bars and a "trending" tag means *early* — the direction exists, the push has not proven
  itself yet.

### 3.2 Decide

Pick a market and Radar answers: *which strategy fits here right now, and why?*

- **The pick** — the highest-ranked strategy for that symbol, with its direction (long or short) and
  the timeframe it should be entered on.
- **The evidence** — how many trades the backtest found on that exact symbol, win rate, expectancy in
  R, total R, profit factor and maximum drawdown in R. Costs (fees and spread) are already subtracted.
- **The honest reading** — the market condition that produced the score: trend, strength, maturity,
  volatility, session, higher-timeframe bias, BTC filter, plus anything missing.
- **Why not the others** — the runners-up and the reason each was scored down.
- **One-tap alert** — "Alert me at the entry" saves a strategy alert for that setup.
- **Watch for the next one** — under the picks sits the watch card. With picks on screen it says how
  many are on offer and offers to speak when the *next* one appears; with nothing on offer it asks
  about the first one instead. It never says "nothing here" while a pick is listed above it.

If the market is not ready, Decide says so plainly instead of inventing a pick. That is a feature.
When you do not want to keep checking back, save a **watch** for that market instead (§8) — the card
is right under the picks when there is something to take.

### 3.3 Strategies

The catalogue of all 14 strategies. Each entry shows what it trades, the timeframes it is legal on,
the market classes it applies to, and the meta rules it uses. The detail sheet has **Scan with this
strategy** — which jumps straight into the Scan tool (§7) for that strategy.

### 3.4 Alerts

Your saved alerts, each with a one-line summary and an on/off switch. From here you can build a new
alert (the + button), edit, duplicate, delete, and see when each one last fired. Watches appear in the
same list, tagged as watches; they have their own edit dialog because there are no conditions to
change — only the level, the cadence and the once/repeat behaviour.

**Deleting in bulk (v2.5.2).** The **three-dot menu** at the end of the status line holds **Delete all *n* alerts**.
It asks first, in plain words, and says what survives: fired-alert history, journal entries and the
scoreboard are kept, and the server is told to stop running them as well. Nothing else is touched —
your watchlist and settings stay. It exists because one tap on Decide can create 52 basket alerts, and
52 taps to undo it is not a fair answer. If you only want *some* gone, use the delete icon on its row instead;
if you want a copy first, **Settings → Backup** exports alerts and settings to a file.

### 3.5 Journal

Every fired alert is recorded: time, symbol, timeframe, price, direction, grade, and the detail of
which conditions held and which did not — and since 1.9.0 you answer each one: *I took it* or
*Skipped it*, with the result in R. The header turns those answers into a record (closed trades, win
%, R per trade, streak), broken down by grade and by market. Section 16 covers it properly.

### 3.6 Settings

| Card | What it does |
|---|---|
| **Monitoring** | Service status, alerts on, last check, last feed problem. |
| **Phone setup** | Notification permission, battery restriction, full-screen alarm permission. |
| **Alarms** | Ring length, re-ring interval, alarm sound, quiet hours. |
| **Telegram** | Bot token and chat id — sends a copy of each alert to Telegram. |
| **Markets** | Default market scope and the extra instruments you have added. |
| **Scan** | Most markets one sweep may run over (10–100, default 40) and the manual scan list. |
| **Tools** | Plan, News, Scan markets, Backup and restore. |
| **Data feeds** | Check every price source from this phone. |
| **About** | Version and data-source summary. |

---

## 4. How Radar reads a market

Every screen that says "right now" is reading the same condition engine, so it is worth knowing what
it looks at. For a symbol and a timeframe, Radar computes:

- **Trend** — up, down, ranging, or **unknown** when there is not enough history. Unknown is not the
  same as ranging: unknown means "I cannot tell yet", and Radar refuses to pretend otherwise.
- **Strength** — ADX-based, with "strong trend" starting at ADX 25. The Markets list draws it as the
  four-bar **trend glyph** (§3.1); everything else that reports strength prints the ADX number.
- **Maturity and age** — how many bars the current leg has run.
- **Volatility** — ATR relative to its own recent average (quiet, normal, expanded).
- **Compression** — a squeeze reading for the "coiling before the move" case.
- **Erratic** — a warning tag when the recent bars are unusually noisy.
- **Session** — London, New York, Asian, or off-hours, computed DST-aware (Europe/London 08:00,
  America/New_York 08:00–17:00, Asian 00:00–07:00 UTC).
- **Higher-timeframe bias** — the trend of the next timeframe up.
- **BTC filter** — for crypto, whether Bitcoin itself is with you or against you.
- **Missing inputs** — anything the app could not get this time, named rather than hidden.

Indicators use MT5's formulas and default settings, so numbers you check in MetaTrader match what
Radar shows (see §15).

---

## 5. The 14 strategies

Each strategy is a self-contained rule set: a direction, the timeframes it may be entered on, the
market classes it is legal on, entry conditions, a stop in ATR units, a target in R, a maximum hold in
bars, the conditions it *likes* and the conditions it *avoids*, plus optional guards (BTC filter,
session, volatility).

| # | Strategy | Idea |
|---|---|---|
| 1 | `pullback-ema` | Trend continuation: price pulls back into the EMA stack and resumes. |
| 2 | `breakout-range` | Range breaks on expansion after compression. |
| 3 | `trend-pullback-rsi` | Pullback to RSI support inside an established trend. |
| 4 | `ema-cross` | Fast/slow EMA cross with trend agreement. |
| 5 | `supertrend-flip` | Supertrend flips direction with the higher timeframe. |
| 6 | `bb-squeeze-break` | Bollinger squeeze then break. |
| 7 | `macd-momentum` | MACD histogram turns with trend. |
| 8 | `vwap-reversion` | Reversion to VWAP in ranging conditions. |
| 9 | `session-open-drive` | London/New York open drive. |
| 10 | `rsi-divergence` | Momentum divergence at an extreme. |
| 11 | `range-fade` | Fade the edge of a confirmed range. |
| 12 | `momentum-continuation` | Strong trend, shallow pullback, continuation. |
| 13 | `gold-trend` | Metals trend following with the DXY/risk tone as context. |
| 14 | `synthetic-trend` | Deriv synthetics: trend continuation with tight risk. |

(Short versions exist wherever shorting is legal for that market class.)

A strategy is only ever offered on a market where it is legal: the direction, the timeframe pair and
the market class must all agree.

---

## 6. Decide: how the ranking works

For a symbol, Radar:

1. Takes the symbol's market class and the strategies that are legal on it.
2. Reads the market condition (§4).
3. Scores each legal strategy on five parts, weighted: market fit 0.20, conditions it likes 0.30,
   conditions it avoids 0.25, **backtest edge on this exact symbol 0.35**, timeframe match 0.10.
4. Subtracts soft guards (BTC against you, wrong session, dead volatility).
5. Applies the **evidence gate**: a setup is only *recommended* when the backtest on that symbol has
   at least **20 trades** and a **positive expectancy**. Below that, the app says "thin evidence"
   rather than "best strategy". Backtest edge below 45 (on a 0–100 scale) counts as no edge.

If the phone is offline, the backtest part is unavailable. The score is then computed from the
weights that *are* available rather than being dragged down — so an offline Decide is still useful,
but it is not a backtest.

**Costs are already in.** Every backtest trade pays a round-trip cost by market class: crypto spot
0.20 %, crypto futures 0.10 %, forex 0.012 %, metals 0.035 %, synthetics 0.03 %. A strategy that only
works before costs does not survive this.

**Backtest honesty.** One trade at a time. If a bar touches both stop and target, Radar assumes the
**stop** hit first. After the maximum hold the trade is closed at that bar's close. This makes the
numbers pessimistic, on purpose.

---

## 7. Scan markets — one strategy, every market

**Where:** Settings › Tools › Scan markets, or **Scan with this strategy** in a strategy's detail
sheet.

Decide answers "which strategy suits *this* symbol". Scan answers the inverse: *I have decided to
trade this one strategy — which markets suit it right now, and how has it actually behaved there?*

**What to scan.** Pick the strategy, then where to look. There are four scopes:

| Scope | What it runs over |
|---|---|
| **My alerts** (default) | The markets your enabled alerts watch — your own watchlist, built by using the app instead of maintaining a second list. |
| **By session** | Only the markets actually open in the session you pick (Asian, London, New York, Late). Forex and metals only trade London and New York; crypto and synthetics run around the clock. Tokyo hours are not offered, because no strategy here is built for them. |
| **Manual list** | A list you keep yourself (Settings › Scan, or *Pick markets* on the screen). The sweep always runs in market order whatever order you picked, so two runs compare fairly. |
| **Market class** | One class at a time: metals, forex, crypto spot, crypto perps, synthetics. |

Whichever you pick, the list is filtered to the classes the strategy is legal on and capped at **40
markets per run by default** — the cap is yours to move between 10 and 100 in Settings › Scan.

**Run.** Radar pulls history for each market, runs the strategy on it, and measures behaviour:
trades, win %, expectancy in R, total R, profit factor, maximum drawdown in R.

**History per market.** The table, ranked by measured behaviour first, then by live fit.

Three things in this screen exist purely to stop you fooling yourself:

- **Anti-hype rendering.** Where there is not enough data to compute a profit factor, the cell shows
  `—*` instead of a flattering number.
- **Coin-flip count.** `luckExpected` shows how many of the winning trades a coin flip would have
  produced anyway, given the sample. If the answer is "most of them", the table says so.
- **The skipped list is always shown** — markets that could not be read, and why.

Reading it properly: the top row is *not* "the best market". It is the market where this strategy had
the best measured history *in the sample available*. Small samples at the top of a sorted table are
exactly where selection bias does its damage. Check the trade count before you believe the win rate.

---

## 8. Strategy watches — "tell me when a set-up appears here"

**Where:** the Decide screen (*Tell me when this fits*), or Alerts › + › watch.

A watch is an alert with **no conditions**. Instead of asking "is this price or indicator true on this
bar", it asks the Decide question on every close: *is any strategy on this market past the evidence
bar, and is the market set up for it right now?*

| Field | Meaning |
|---|---|
| **Market** | The symbol you keep looking at. |
| **Strategy** | One strategy, or *any* strategy legal on that market. |
| **Speak when** | **Fits now** — enough evidence *and* the current state fits (the Decide pick rule). **Has enough evidence** — enough evidence whatever the market is doing: fires earlier, and noisier. |
| **Checked on every close of** | The timeframe Radar re-runs the check on. |
| **Speak every time, not just once** | Repeat behaviour, as with any alert. |

Watches are cheap: one history load per bar, no per-bar condition fetching. When a watch fires, the
notification tells you which strategy became available and on which market. If you want it to say it
again, use **Re-arm it** in the edit dialog.

The card adapts to what the market is doing. With set-ups already on offer it reads *"2 set-ups are on
offer on CRASH500 right now — Radar can still speak when the next one appears"* and the button says
**Notify me about the next CRASH500 set-up**. Only on a market with nothing to take does it ask
*"Nothing worth taking on CRASH500 yet?"*. The card sits **below** the picks and **above** the
"not recommended" list, so the screen never claims a market is empty while it is recommending
something on it.

---

## 9. Alerts

### 9.1 Types

| Type | What it is |
|---|---|
| **Price** | Symbol, level, direction (crosses up / crosses down / touches). |
| **Indicator** | Symbol, timeframe, one or more conditions, AND or OR. |
| **Strategy** | A strategy preset, pre-filled from the Strategies or Decide screen, plus its guard toggles. |
| **Manual combo** | Any mix of conditions combined with AND / OR — your own MT5-style alert. |
| **Watch** | A strategy watch (§8) — no conditions at all. |

### 9.2 Building an alert

1. **Symbol** — from your markets.
2. **Timeframe** — the bar the conditions are judged on.
3. **Direction** — *Buy*, *Sell*, or *Just alert*. This only changes the alarm's title and vibration.
4. **Conditions** — one or many, combined with **all conditions (AND)** or **any condition (OR)**.
5. **Checked** — **on candle close** (matches MT5's "new bar" behaviour, the default) or
   **intra-candle** (fires as soon as it happens, at most once per bar).
6. **Ring like an alarm** — on: full screen and alarm sound until you stop it. Off: a normal
   notification.
7. **Repeat** — on: fires every time it happens. Off: switches itself off after the first fire.
8. **Cooldown** — a minimum number of minutes between fires, for noisy conditions.
9. **Extras** (optional): a step-2 condition, other-timeframe confirmations, a minimum grade, a news
   pause.

### 9.3 Two-step alerts

Give an alert a **step 2** and it becomes a sequence: step 1 fires as usual, and then Radar waits for
step 2 to hold **within N bars** (default 12). This is how you express "breakout, *then* retest" or
"signal, *then* confirmation" without staring at the chart. If step 2 never comes, nothing fires.

### 9.4 Multi-timeframe confirmations

Add confirmations and the alert also requires the condition to hold on the **last closed bar** of
another timeframe. Example: 5m RSI turns up, but only if the 4h is still above its EMA. Confirmations
are listed in the alert summary with their timeframe in brackets.

### 9.5 Grades (A / B / C)

When an alert fires, Radar grades the signal by how many **independent confirmations** agree with its
direction: higher-timeframe trend, a candle pattern in that direction, strong trend (ADX ≥ 25), a
volume spike, and (for crypto) whether the coin is stronger or weaker than BTC over the last 24 bars.

- **Grade A** — at least 75 % of the available confirmations agree, and at least two were available.
- **Grade B** — at least 50 % agree.
- **Grade C** — fewer.

Set a **minimum grade** on an alert and it stays silent unless the signal grades that well. Grade A is
rare, and that is the point: it means the evidence lined up, not that the trade wins.

### 9.6 Alarms, ringing and quiet hours

- **Ring length** — how long one ring lasts before it stops by itself (default 60 s).
- **Re-ring** — ring again after N minutes if you have not stopped it (default 5; 0 = never).
- **Quiet hours** — between these hours (phone's local time) alarms become silent notifications. From
  = to means off.
- **Bitcoin flip alert** — notify when BTC's 4h trend flips (EMA20 crossing EMA50). Useful context for
  every crypto alert.

### 9.7 Telegram copies

Fill in a bot token and chat id and every alert is also sent to that Telegram chat, so it reaches you
on a watch or a desktop. Get a token from @BotFather and your chat id from @userinfobot; both are
stored only on the phone.

### 9.8 News pause

Turn on **news pause** for an alert and Radar stays silent around high-impact events for that symbol's
currencies. The window is set in Settings (default 15 minutes before and after).

### 9.9 The condition vocabulary

Conditions are the MT5-style building blocks. The shipped vocabulary covers price levels and crosses,
moving averages (SMA/EMA/WMA) and their crossovers, RSI, MACD (line, signal, histogram), Stochastic
(%K, %D, crosses), Bollinger Bands, ATR, ADX/DMI, Supertrend (direction and flips), volume spikes and
volume vs average, candle patterns, session open/close, higher-timeframe bias, BTC agreement, and
range/compression states — **33 condition types** in all, each with its parameters editable. They
combine freely with AND / OR, so an MT5 alert you already trust can be rebuilt here in a minute.

---

## 10. Trade plan (Settings › Tools › Plan)

Turn a signal into a plan without doing arithmetic on your phone:

- **Entry** — price now, or a level you type.
- **Stop** — 1.5 × ATR, 2 × ATR, or a 10-bar swing stop.
- **Target** — in R.
- **Position size** — from your account balance and risk per trade (set both in Settings; default
  balance 0 means the calculator asks you first).
- **Chase check** — if price has already run past the signal by more than the tolerance, the plan
  tells you it has already run instead of pretending the entry is still good.
- **Alert me at the entry** — saves an alert for the plan's entry level in one tap.

---

## 11. News calendar (Settings › Tools › News)

Upcoming **ForexFactory** events, filtered to high impact if you want, with a per-symbol relevance
view so you can see what actually matters for the instrument in front of you. Use it before trusting
a signal into a rate decision, and to set the news pause window sensibly.

---

## 12. Backup and restore (Settings › Tools › Backup)

Export your alerts, watches and settings to a file anywhere on the phone (SAF picker — Downloads,
SD card, cloud folder). Import restores them. Use it before reinstalling, before a phone change, and
before you experiment with a big alert rewrite. Nothing is stored in any cloud by Radar itself.

---

## 13. Data, feeds and limits

**Price sources.** Crypto: Binance spot (two hosts, so a blocked one falls back to the other), Binance
futures, Bybit spot, Bybit perpetuals, OKX spot, OKX perpetuals. Forex, gold, silver and synthetics:
Deriv. If a source fails, Radar moves to the next working one and remembers the failure — the reason
is shown in Monitoring and in Check data feeds.

**Caching.** Candles are fetched once and cached on the phone, so tab switching and re-checks are
cheap. Nothing is uploaded anywhere: the only network traffic is price history, the news calendar, and
Telegram if you enable it.

**Limits.** Entry timeframes load about 1,000 bars (2,000 for scanning), trend context about 300 bars,
and Scan markets is capped at 40 markets per run. If a market has fewer bars than a strategy needs,
the app says so instead of guessing.

---

## 14. Battery, data and privacy

- **Battery.** Monitoring runs as a foreground service with a persistent notification. That is what
  keeps alerts firing; it is also why the app asks for unrestricted battery. Expect it to cost a few
  percent a day, less if you keep alerts on higher timeframes.
- **Data.** Alerts poll the price feeds on the bar they are checked on; a handful of symbols on 5m is
  still only megabytes a month.
- **Privacy.** No account, no key, no analytics, no cloud storage. Alerts, journal and settings live
  in the app's private storage on this phone. The only outbound traffic is public market data, the
  public news calendar, and Telegram if you set it up.

---

## 15. MT5 parity and server time

Indicators use MT5's formulas and default parameters, and there is a parity test suite in the repo
comparing Radar's indicator values against MT5's output. Bars are aligned to the feed's own
timestamps, and sessions are computed DST-aware so London and New York open at the right hour for
your time of year.

Small differences you may still see: your broker's spread and fees are not your exchange's, and a
Deriv synthetic is not an MT5 symbol. Radar's job is to be right about the *shape* of the market and
explicit about its sample size — not to be your broker's terminal.

---

## 16. Journaling — what you did about each alert

The journal used to be a fire log. Since 1.9.0 it is a record of your decisions, which is the only
version of it that can teach you anything.

**Where:** the Journal tab in the bottom bar (the badge on it counts alerts waiting for an answer).

1. **Answer every alert.** Each fired alert asks one question — did you take it? *I took it* or
   *Skipped it*, one tap each. An unanswered alert stays at the top under **Needs an answer**, oldest
   first, and is counted in the header as **unanswered**, so it cannot quietly disappear.
2. **Type the price you filled at.** The dialog knows what the signal bar was quoted at and asks for
   your own fill first, because between the alert and your tap the market moves. Everything is then
   redrawn from *your* entry: risk in points, risk as a % of price, R:R, and how much worse than the
   signal bar your fill was. Leave the field as it is if you filled at the quoted price.
3. **Record the result.** Type your exit price and R is computed from your fill and the stop the alert
   carried, or tap **Settle it from the candles** and Radar replays the bars after the alert through
   the same rules the backtest uses. Quick R buttons (−1R stopped, BE, +0.5R … +3R) stay for the
   trades you did not follow the plan on, and *still open* keeps a running trade counted but unjudged.
4. **Read your record.** The header counts taken, skipped, unanswered, closed trades, win % on closed
   trades, R per trade, total R, best, worst, your current streak, how many results were settled from
   prices rather than typed, and how late your fills were on average.
5. **Break it down.** *What your answers say* lists each grade (A/B/C) with fired / taken / win % / R
   per trade, and your busiest markets with their totals. That is how you find out whether the grade A
   alerts actually deserved their grade.
6. **Export it.** Settings › Tools › Backup › Export journal CSV carries the fire details, your answer,
   the whole plan the alert carried (entry, stop, target, risk, R:R, ATR, stop multiple, target
   multiple, cost assumption) and your fill, exit and slippage. An old spreadsheet still lines up —
   the new columns are appended on the right.

Two rules the app refuses to break:

- **No invented win rates.** A win rate is only ever shown over *closed* trades you actually took.
  Ten unanswered alerts are not a 0 % record and not a 100 % one — they are a blank.
- **"Too few trades."** Below 20 closed trades the header says so out loud. It is the same bar the
  strategy ranker applies before it calls a strategy validated.

Clearing the journal deletes the fire log and your answers; your alerts and watches stay.

---

## 17. Levels — the stop and target behind every alert (v1.10.0)

An alert that says *something happened* is half an answer. Since 1.10.0 every alert that comes from a
strategy tells you **where the stop and target are**, in the market's own units, the moment it rings —
in the notification, on the ringing screen and in the Telegram copy:

```
Pullback EMA · long — XAUUSD [BUY 15m]
@ 2650.00 — ✓ EMA(20) above EMA(50) · ✓ close above EMA(20)
SL 2646.80 · TP 2656.40 · risk 320 pts (0.12%) · R:R 2.0 · costs 0.05%
```

**Where the numbers come from.** The strategy's own exit rules — the same ones Radar backtests with:
stop = `stopAtr` × ATR(14) away from the entry, target = `targetR` × that risk, time-out after the
strategy's bar count, and the same round-trip cost assumption the backtest pays. A test in the source
(`LevelsTest.levels_matchTheBacktestBarForBar`) re-derives a backtest trade from its levels and fails
if the two ever disagree, so an alert can never quote a plan the app never tested.

**Units.** Points are the symbol's own smallest quoted step: 0.01 on gold, 0.00001 on EURUSD, 0.1 on
Step Index. FX is the one market still quoted in pips (10 points) because that is how a forex stop is
actually discussed. Every alert shows the risk three ways — price distance, points/pips and % of
price — so the same number works whether you think in points or in money.

**Your real fill.** The plan is quoted from the signal bar's close, and you rarely get that price. So
the *I took it* dialog asks for your fill first and redraws everything from it:

- risk and R:R from your entry (a late fill widens the stop and squeezes R:R — that is the honest
  arithmetic of being late);
- how much worse your fill was, in R and in points, e.g. *"You filled 0.27R worse than the signal bar
  (120 pts worse)"*;
- **re-anchor stop and target to my fill** — an optional toggle that moves the stop to
  `stopAtr` × ATR(14) from *your* entry, which is what the backtest assumed: the same risk distance on
  every trade. Off by default, because the strategy's stop is a structural level and moving it changes
  the idea, not just the arithmetic.

**Closing the trade two ways.**

- **Type your exit price** — R is computed from your fill and the stop the alert carried. Use this when
  you moved the stop, took it to break-even, or bailed early.
- **Settle it from the candles** — Radar fetches the *closed* bars since the alert (the candle still
  forming is ignored, the same way a backtest and the scan now-rule treat it) and replays them exactly as
  the backtester does: stop before target when a bar touches both (the conservative reading), a
  time-out after the strategy's bar count, costs taken off. You get *"Target hit at 2656.40 → +1.95R"*
  or *"Stopped out at 2646.80 → −1.05R"*, and it is recorded as a measured result rather than a typed
  one. Because it is measured, the journal counts it separately: the header says how many of your
  results came from prices.

**What it cannot know — stated in the app, not buried here.** Radar's candles are the public feed, not
your broker's, so a settlement is a close approximation, and it assumes your stop and target were
resting orders that filled at their level. If you entered later than the alert bar, the right move is
to type your own exit. And manual condition alerts — the ones you build yourself — carry no levels at
all, because there is no strategy behind them with exits to draw them from; the card says so.

---

## 18. No charts — by choice (v2.5.0)

Radar does not draw charts any more. The **Chart** tab and every in-app chart were removed in 2.5.0:
the plan is to chart in MT5 and let Radar do the part MT5 cannot — watching a market list, reading
trend / volatility / compression, grading setups, ringing when a rule is true, and journalling what
actually happened.

What is still on screen is the *numbers* those rules read, never a picture of them:

- **Markets** — last price, trend glyph and `ADX nn` per row (v1.10.1).
- **Decide / a fired alert** — the plan line: entry, stop and target in R and in pips, the level set
  the strategy itself drew, and the grade with its evidence.
- **Journal** — after an alert, what the *closed* bars since it fired did to that plan (settle from the
  candles), plus the typed result.
- **Strategies → backtest** — win rate, expectancy, trade count and a running equity curve in R.

The chart work from 2.3.0–2.4.0 is not deleted from the codebase's history: `core/chart/Plots.kt` (the
plot catalogue) and the `PlotsTest` suite stay, so a chart can be brought back later without redoing
the indicator arithmetic. Nothing in the app calls a chart, and nothing depends on one.

Two smaller 2.5.0 changes worth knowing: the timeframe picker now offers **3m** as well as
1m/5m/15m/30m/1h/4h/1d (trend + entry pairs still obey the "trend chart is the bigger one" rule), and
**Decide remembers the last market you picked** instead of always starting on XAUUSD.

---

## 19. What is not built yet

Kept honest on purpose:

- **Results are yours or the candles'.** Since 1.10.0 a taken trade can be settled from the candles
  after the alert bar (measured, and counted as such) or you can type your exit price. Radar still has
  no order or position data and never guesses: a trade you took with no result stays *still open*, and
  if you moved the stop or entered late, the typed exit is the honest answer, not the settlement.
- **The trend glyph lives in the Markets list only** (added 1.10.1): the symbol sheet, Decide, the
  scan and the alerts do not draw it. It was kept to one screen on purpose, so the idea can be judged
  before it spreads — and because the Decide screen already states strength in words and numbers.
- No levels on manual condition alerts (nothing to draw them from yet), no lot sizing on the fired
  card, no notification action button.
- No order execution, no broker or exchange keys — and that will not change.
- No attachments (screenshots or chart images) on journal entries.
- No automatic result tracking from a broker statement or CSV import.
- Walk-forward / out-of-sample research tooling is deliberately out of scope; every number Radar shows
  comes from a single backtest sample on that symbol, which is why the sample size is always visible.
