# Part 5 — The app, feature by feature: what each one is for

This part is the bridge between the tool you own and the money rules in Part 2.
Each screen gets three lines: what it does, the decision it exists to make, and the
rule that turns it into money.

## 5.1 Markets — the regime check (30 seconds, twice a day)

**What it does:** the watchlist with live prices, the trend glyph (four ascending
signal bars plus `ADX nn`), and the symbol sheet with the full state: trend,
strength, maturity, volatility, compression, session, spread.

**Decision it makes:** *is this instrument in a state where my strategy's rules are
even legal?*

**Money rules:**
- The bars are a **curve, not a percentage**: no reading under ADX 20 ever shows
  more than two bars, and ADX 25 or more never shows fewer than three. Use it as a
  fast filter, not a forecast.
- When a symbol shows **dashed, empty bars**, that is `Trend.WARMING` — the app does
  not know yet. "No reading" is not "ranging"; do not trade it as if it were.
- Look at **volatility** before size: `wild` volatility plus your normal stop
  distance is how accounts get their worst days.

## 5.2 Decide — the only screen that ranks

**What it does:** ranks the strategies that fit the current condition of the market
you are looking at, with an evidence gate: a setup is only *recommended* if its
backtest has at least 20 trades and positive expectancy **after** the class's
round-trip costs. Everything else is "ranked but not recommended", with the reason
(thin evidence / not positive after costs / no backtest).

**Decision it makes:** *is there anything here worth my risk today, or is the
honest answer "nothing"?*

**Money rules:**
- Treat "nothing clears the gate" as a **result**, not an error. Days like that are
  how you avoid the trades that pay costs and nothing else.
- Never override the gate with your own opinion on a market you have not measured.
  The gate is the same 20-trade bar the journal applies to you (Part 2.7).
- Rank order is not a signal to take the top item and nothing else; it is a
  shortlist with reasons attached. Read the reason.

## 5.3 Strategies — the catalogue (read once, properly)

**What it does:** all 14 strategies with markets, legal timeframes, meta rules,
and a **Scan with this strategy** button.

**Decision it makes:** *which two strategies match my market, my session and my
temperament?*

**Money rules:**
- The catalogue is a menu, not a portfolio. Playbook A/B restrict you to **two**
  strategies for 100 trades.
- Note the timeframe pairs (for example 5m/15m entries confirmed on 1h/4h) — those
  are the pairs the strategy was designed and tested on. Taking a 1m entry "because
  it fired" is a different, unmeasured strategy.
- Turn the session filters into your trading hours: if a strategy is listed for
  London/NY, trading it in the Asian session is an experiment, not a plan.

## 5.4 Alerts — your only entry trigger

**What it does:** fires when your conditions are true on a **closed bar**, with
two-step alerts (step 1 arms, step 2 confirms within a window of bars),
multi-timeframe confirmations, A/B/C grading by independent confirmations, alarm
ringing with quiet hours, Telegram copies, and a news pause.

**Decision it makes:** *has my rule come true, on a closed bar, in a state I trust?*

**Money rules:**
- **Grade = evidence, not a promise.** Grade A means at least 75% of available
  confirmations agreed and at least two were available. It says nothing about the
  outcome. Set a minimum grade if you catch yourself taking C-grade noise.
- Two-step alerts are the single best structural protection against chasing: the
  move has to develop before you are told about it.
- The **news pause** is not decoration — Part 4.2 lists news restrictions among the
  rules that end evaluations quietly.
- Fewer alerts is the goal. If your phone buzzes 20 times a session, your
  conditions are too loose; tighten them until the app is almost boring.

## 5.5 Scan — one strategy, every market

**What it does:** runs one strategy across up to 40 markets (scopes: Watchlist,
current Session, Manual list, or Class), ranks what it finds by **measured
behaviour** — with sample-size awareness — and lists what it skipped and why.

**Decision it makes:** *where is this setup actually appearing, and is the evidence
behind it thick enough to care?*

**Money rules:**
- Use scan output to **build or prune a watchlist**, never as a stream of trades.
  Scanning 40 markets and trading the top five is how you end up with five
  correlated positions and one bad day.
- Keep the cap low while learning (10–20 markets). A shorter list you actually
  understand beats forty you do not.
- Read the skipped list. A market skipped for too few bars is not "no setup"; it is
  "unknown".

## 5.6 Strategy Watch — tell me when a setup appears *here*

**What it does:** saves a level with a cadence and once/repeat behaviour, and
labels it **FIT_NOW** (conditions match the strategy today) or **VALIDATED** (the
setup meets the evidence requirement).

**Decision it makes:** *which two or three markets do I actually intend to trade
this week?*

**Money rules:**
- A watchlist of 3–5 instruments is the practical ceiling for a part-time trader.
  More than that and you will not know your own positions.
- Re-arm deliberately. Watches that re-arm themselves and fire constantly train you
  to ignore alerts — the exact habit that costs money.
- `VALIDATED` is the app's word for "has enough evidence". Prefer those levels over
  `FIT_NOW` ones when both are available.

## 5.7 Journal — where the money actually gets made

**What it does:** every fired alert asks you one question — *did you take it?* You
type your real fill, and Radar recomputes risk, R:R and your slippage from your own
entry. Results can be typed or **settled from the candles** (replaying bars through
the same rules the backtest uses). It shows counts of taken/skipped/unanswered,
win % over closed trades only, R per trade, total R, best/worst, streaks, average
fill lateness, and per-grade and per-market breakdowns. Below 20 closed trades it
says "too few trades" out loud. Export writes a CSV with the whole plan and your
fill.

**Decision it makes:** *do I have an edge, and on which subset of my behaviour?*

**Money rules:**
- **Answer every alert, including skips.** The skipped-alert record is how you find
  out that your filter is costing you money — or saving it. Unanswered alerts sit at
  the top of the screen on purpose.
- **Use "settle it from the candles"** for the trades you did not take. It removes
  the temptation to grade yourself kindly, because the rules decide the outcome, not
  your memory.
- **Read the per-grade table monthly.** If grade A alerts do not outperform grade C,
  your confirmations are noise — that is a finding worth more than a month of
  profit.
- **Measure slippage, not just R.** Average fill lateness above 0.1R means your
  execution or your instrument is costing you the entire edge (Part 2.4).
- **No invented win rates.** The app refuses to show a win rate over anything but
  closed trades you took. Hold yourself to the same standard.

## 5.8 Plan (Settings › Tools › Plan) — sizing, before you click

**What it does:** entry, stop and target in R; position size from balance + risk %;
swing or ATR-based stops; a chase check that tells you when the move has already
run; and one-tap alert creation from the plan.

**Decision it makes:** *exactly how much am I risking, in lots and in money?*

**Money rules:**
- Run it **before** you look at the position size your platform suggests. Brokers
  default to the biggest size; the plan tool derives the size from your risk.
- If the plan tool returns a size below your broker's minimum, that is the tool
  telling you your account is too small for this trade (Part 3.3). Do not round up.
- If it says the setup **already ran**, it has done you a favour. Skip it.

## 5.9 News (Settings › Tools › News) — the account killer, flagged

**What it does:** ForexFactory calendar with a high-impact filter and per-symbol
relevance, so you know which releases matter to the instrument you are about to
trade.

**Decision it makes:** *is there a scheduled event inside my holding window?*

**Money rules:**
- No new positions 15 minutes either side of a high-impact release for your symbol.
  If you want to trade news, that is a different strategy — and Prop firms often
  forbid it (Part 4.2).
- Check it before the session, not after the loss. Two minutes of calendar reading
  is the cheapest risk management in the app.

## 5.10 Sessions — trade the hour your strategy was built for

**What it does:** session awareness (London 08:00 Europe/London, New York 08:00–17:00
America/New_York, Asian 00:00–07:00 UTC) with DST handled, used as a filter by the
strategies that care.

**Decision it makes:** *is it my hour?*

**Money rules:**
- Your personal trading window should be **one session**, not "whenever I have
  time". The strategies were validated with session filters for a reason.
- Mark your session in your phone calendar as work time. Consistency in hours is
  half of consistency in results.

## 5.11 Backup (Settings › Tools › Backup) — your record is the asset

**What it does:** export/import alerts and settings via the system file picker
(SAF), plus journal CSV export.

**Money rules:**
- Export **weekly**, and keep the files somewhere other than the phone. Your
  journal is the only evidence that can justify a size increase or a prop fee
  (Part 4.6).
- The CSV includes the full plan the alert carried — entry, stop, target, risk, R:R,
  ATR, stop and target multiples, cost assumption — plus your fill and slippage.
  That is enough for a proper monthly audit and for showing a firm your record if
  they ask.

## 5.12 What the app deliberately does not do

- **No execution, no broker connection, no API keys.** Alerts only. This is a
  safety feature: nothing can trade your account while you sleep or tilt.
- **No guarantees and no "win rate" numbers you did not earn.** Win rates appear
  only over closed trades you took.
- **No signal feed, no copy trading, no social.** Nobody to follow, nobody
  following you.
- **No news-trading edge and no prediction engine.** Bullish/bearish labels are
  vocabulary for conditions, not forecasts.
- **No backtest that can flatter itself.** One position at a time, stop assumed to
  hit first when a bar touches both, costs charged per class.

If a feature you are imagining is not on this list, it is not in the app — and
anything a third party claims the app does beyond this list is not true.
