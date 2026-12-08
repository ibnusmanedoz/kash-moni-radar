"""v1.10.0 docs: levels on fired alerts, real fills, settling from candles."""
import sys
sys.path.insert(0, "tools")
from patch import patch

# ---------------------------------------------------------------- SPEC §17.3
patch("SPEC.md", "## 18. Decisions taken (recap)",
"""### 17.3 Stage S7 — **Levels on the alert, and your real fill** (M7)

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
- The settle replays from the alert bar. Enter later than that, and the right move is to type your own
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

## 18. Decisions taken (recap)""")

# ---------------------------------------------------------------- GUIDE: journal section
patch("docs/GUIDE.md",
"""2. **Record the result in R.** 1R is what you risked on the trade. Quick buttons cover the usual
   outcomes (−1R stopped, BE, +0.5R, +1R, +1.5R, +2R, +3R), there is a field for anything else
   (+2.35R), and *still open* keeps a running trade counted but unjudged.""",
"""2. **Type the price you filled at.** The dialog knows what the signal bar was quoted at and asks for
   your own fill first, because between the alert and your tap the market moves. Everything is then
   redrawn from *your* entry: risk in points, risk as a % of price, R:R, and how much worse than the
   signal bar your fill was. Leave the field as it is if you filled at the quoted price.
3. **Record the result.** Type your exit price and R is computed from your fill and the stop the alert
   carried, or tap **Settle it from the candles** and Radar replays the bars after the alert through
   the same rules the backtest uses. Quick R buttons (−1R stopped, BE, +0.5R … +3R) stay for the
   trades you did not follow the plan on, and *still open* keeps a running trade counted but unjudged.""")

patch("docs/GUIDE.md",
"""3. **Read your record.** The header counts taken, skipped, unanswered, closed trades, win % on closed
   trades, R per trade, total R, best, worst and your current streak.
4. **Break it down.** *What your answers say* lists each grade (A/B/C) with fired / taken / win % / R
   per trade, and your busiest markets with their totals. That is how you find out whether the grade A
   alerts actually deserved their grade.
5. **Export it.** Settings › Tools › Backup › Export journal CSV now carries `taken`, `outcome_r`,
   `note` and `result_at` as well as the fire details, so you can do your own arithmetic.""",
"""4. **Read your record.** The header counts taken, skipped, unanswered, closed trades, win % on closed
   trades, R per trade, total R, best, worst, your current streak, how many results were settled from
   prices rather than typed, and how late your fills were on average.
5. **Break it down.** *What your answers say* lists each grade (A/B/C) with fired / taken / win % / R
   per trade, and your busiest markets with their totals. That is how you find out whether the grade A
   alerts actually deserved their grade.
6. **Export it.** Settings › Tools › Backup › Export journal CSV carries the fire details, your answer,
   the whole plan the alert carried (entry, stop, target, risk, R:R, ATR, stop multiple, target
   multiple, cost assumption) and your fill, exit and slippage. An old spreadsheet still lines up —
   the new columns are appended on the right.""")

# ---------------------------------------------------------------- GUIDE: new section 17
patch("docs/GUIDE.md", "## 17. What is not built yet",
"""## 17. Levels — the stop and target behind every alert (v1.10.0)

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
- **Settle it from the candles** — Radar fetches the bars since the alert and replays them exactly as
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

## 18. What is not built yet""")

patch("docs/GUIDE.md",
"""- **Results are typed in by you.** Radar never watches a trade you took and never guesses how it
  ended: it has no order or position data, and it is not going to invent any. A trade you took with no
  recorded result stays counted as *still open*.""",
"""- **Results are yours or the candles'.** Since 1.10.0 a taken trade can be settled from the candles
  after the alert bar (measured, and counted as such) or you can type your exit price. Radar still has
  no order or position data and never guesses: a trade you took with no result stays *still open*, and
  if you moved the stop or entered late, the typed exit is the honest answer, not the settlement.
- No levels on manual condition alerts (nothing to draw them from yet), no lot sizing on the fired
  card, no notification action button.""")

patch("docs/GUIDE.md",
"""![First screen](assets/guide/decide.png)""", """![First screen](assets/guide/decide.png)""", count=0) if False else None

# ---------------------------------------------------------------- FAQ
patch("docs/FAQ.md",
"""**How do I record the result of a trade I took?**
Tap **I took it** on the alert, then pick a quick result (−1R stopped, BE, +0.5R, +1R, +1.5R, +2R,
+3R), type your own (+2.35), or choose *still open* if the trade is running. Add a note if you want to
remember why you took it.""",
"""**How do I record the result of a trade I took?**
Tap **I took it**, then either type your exit price — R is computed from your fill and the stop the
alert carried — or tap **Settle it from the candles** and Radar replays the bars after the alert
through the same rules the backtest uses. The quick buttons (−1R stopped, BE, +0.5R … +3R) are still
there for the trades you did not follow the plan on, and *still open* keeps a running trade counted but
unjudged.

**Where do the stop and target in an alert come from?**
From the strategy's own exit rules — the ones Radar backtests with: stop = `stopAtr` × ATR(14) from the
entry, target = `targetR` × that risk, time-out after the strategy's bar count. A test in the source
fails the build if an alert's levels and a backtest of the same bar ever disagree.

**Why does the dialog ask for my fill price?**
Because the plan is quoted from the signal bar's close and you rarely get that price. The levels are
redrawn from your entry — risk, R:R, and how much worse (or better) your fill was than the signal bar,
in R and in points. Fill the field with the quoted price if that is where you got in.

**What is "re-anchor stop and target to my fill"?**
An optional toggle that moves the stop to `stopAtr` × ATR(14) from *your* entry, so every trade risks
the same distance — what the backtest assumed. It is off by default because the strategy's stop is a
structural level: moving it changes the idea, not just the arithmetic.

**Are the points and pips right for my symbol?**
Radar knows each symbol's quoted step (EURUSD 5 decimals, USDJPY 3, gold 2, silver 3, Step Index 1) and
shows FX in pips (10 points) and everything else in points, with the risk also given as a % of price.

**Is the settled result as good as a typed one?**
It is measured rather than remembered, which is why the journal counts those separately. But it is
approximate by construction: public-feed candles, not your broker's, and it assumes your stop and
target were resting orders that filled at their level. If you entered later than the alert bar, moved
the stop or bailed early, type your own exit.

**Do manual alerts carry levels too?**
No. An alert you build by hand has no strategy behind it and therefore no exit rule to draw levels
from, so the card says so instead of inventing a stop. The next step, if you want it, is two optional
fields on the rule.""")

patch("docs/FAQ.md",
"""**Does Radar know how my trade ended by itself?**
No, and it never will without order data, which it deliberately does not have. You type the result; a
taken trade with no result stays counted as *still open*.""",
"""**Does Radar know how my trade ended by itself?**
It can now measure it from the candles after the alert bar — but only if you ask it to settle the trade,
and only as a close approximation of the public feed. It still has no order or position data, and a
taken trade with no result stays counted as *still open*.""")

patch("docs/FAQ.md",
"""| Win % in the Journal looks odd | Only *closed* trades you took are counted | Record the results of taken trades, or answer the unanswered ones |""",
"""| Win % in the Journal looks odd | Only *closed* trades you took are counted | Record the results of taken trades, or answer the unanswered ones |
| An alert fired with no SL/TP line | Manual condition alert — it has no strategy exits to draw them from | Use a strategy pick or a watch if you want levels on the alert |
| Settlement says "Stopped out" but you never entered there | It replays from the alert bar; your fill was later | Type your own exit price instead — the app cannot know your fill time |
| Settle button says it couldn't load candles | Feed blocked or offline at that moment | Try again, or type the exit price |""")

# ---------------------------------------------------------------- README bullet
patch("README.md",
"""- 🧮 **Trade plan** — entry, stop, target in R""",
"""- 📐 **Levels on every alert** — an alert that comes from a strategy rings with the stop and target its
  own exit rules produce (`SL 2646.80 · TP 2656.40 · risk 320 pts · R:R 2.0`), in points/pips and as a %
  of price. The journal then asks for the price you *actually* filled at, redraws the risk and R:R from
  it, and can settle the trade from the candles after the alert instead of asking you to remember.
- 🧮 **Trade plan** — entry, stop, target in R""")
print("docs patched")
