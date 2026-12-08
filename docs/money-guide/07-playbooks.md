# Part 6 — Playbooks, routines and the traps

## 6.1 Playbook A — "Prove it" (weeks 1–8, zero money at risk)

**Goal:** 100 logged alerts and a measured picture of your behaviour, without
risking a naira. Success is a completed record, not a profit.

| Week | Action | Done when |
|---|---|---|
| 1 | Install; map symbols; pick **one** market class and **one** session; build 2–3 alerts | 10 alerts received, all journaled |
| 2 | Keep alerts running; **take nothing**; settle each alert from the candles | 15 settled outcomes |
| 3 | Review the settled distribution: how many hit −1R, how many +2R | first expectancy estimate (in R, after costs) |
| 4 | Tighten or loosen one condition only; note why | 25 alerts journaled |
| 5 | Add a second strategy in the same class | 35 alerts |
| 6 | Read the per-market breakdown; drop your worst market | 45 alerts |
| 7 | Run the weekly review twice, properly (Part 6.6) | 60 alerts, ≤1 rule breach |
| 8 | Audit against the Part 1.3 gates | go/no-go for Playbook B |

Rules for the whole eight weeks: no live trades, no size decisions, no strategy
changes more than once per week, and every single alert answered — including the
skips.

## 6.2 Playbook B — Micro live account ($50–$500)

**Goal:** real fills, real spread, real psychology — at a size where the worst
month costs less than a takeaway.

- **Class:** crypto futures/synthetics if your capital is under $200; forex or
  metals once you are above $400 (Part 3.3).
- **Risk per trade:** 0.5% (or the forced minimum, whichever is larger — and if the
  forced minimum is above 1%, your account is too small for that market).
- **Trades per day:** maximum 2. Hard stop at 2 losses.
- **Strategies:** the same two from Playbook A. No new strategy until 100 taken
  trades.
- **Session:** the same one, every day, for four weeks.
- **Journaling:** fill price typed in on every trade; **settle from candles** for
  every alert you skipped.
- **Weekly review:** read R per trade, win %, slippage, and rule breaches. Change
  nothing unless a number is outside its target band (Part 6.5).

**What success looks like:** after 8 weeks, ~50 taken trades, expectancy positive
after costs, average slippage under 0.1R, one rule breach or fewer, and a maximum
drawdown you sat through without changing size. The money is irrelevant at this
stage; the record is everything.

**What failure looks like:** you increased size after two wins, you took more than
two trades in a day, you moved a stop, you stopped journaling for a week. All
recoverable — but reset the 8 weeks rather than pretending it did not happen.

## 6.3 Playbook C — The prop evaluation (only after the gates)

**Preconditions (all five, from Part 4.6):** 100+ taken trades journaled; positive
expectancy after costs; slippage under 0.1R; one breach per 50 trades or fewer;
the fee affordable three times over.

**Setup:**
1. Choose the firm with the 16-point checklist (Part 4.7). Prefer static or EOD
   drawdown, no trailing, consistency ≤50%, news allowed, Nigeria-friendly payouts.
2. **Buy the smallest account that carries the same percentage rules.** You are
   buying rules and a track record, not size.
3. Set risk to **0.25%–0.4%** per trade. At 0.25%, a 3% daily limit needs 12
   consecutive losses (Part 2.6).
4. Cap the day at 2 trades, +2R, −1.5%.
5. Run the 30-day plan in Part 4.9.

**If you fail:** maximum two resets, then a mandatory 30-day gap with full re-audit
against the gates. Two failures on the *same* rule means the problem is that rule,
not the market — fix the rule before buying anything else.

**If you pass:** go straight to Playbook D, and do not change your risk.

## 6.4 Playbook D — Scaling a funded account

| Month | Focus | Rule |
|---|---|---|
| 1 | Buffer above starting balance | no withdrawal; risk 0.25%–0.4% |
| 2 | First payout request, on time | keep risk identical; note the rules change after payout |
| 3 | Consistency audit | best day ≤ 40% of total profit, always |
| 4+ | Scale only on the firm's schedule | personal account runs in parallel as control group |
| Any | Drawdown recovery | never chase; reduce risk to 0.25% until back at a new equity high |

The three rules that keep a funded account alive: fixed fractional risk, a daily
stop, and no reaction to a payout.

## 6.5 Playbook E — The 12-month ladder

Scenarios, not promises. Each row assumes the gate above it was passed; a missed
gate means repeating the month, not skipping it.

| Month | Stage | Gate to pass | Money at stake | Realistic result |
|---|---|---|---|---|
| 1 | Playbook A begins | 40 alerts journaled | $0 | none — evidence |
| 2 | Playbook A | 60 alerts; first expectancy read | $0 | none — evidence |
| 3 | Playbook B starts | 25 taken trades, slippage < 0.15R | forced minimum | −$20…+$20 |
| 4 | Playbook B | 20 closed trades, expectancy > 0 after costs | 0.5% risk | −$20…+$40 |
| 5–6 | Playbook B/C decision | 100-total record; ≤1 breach per 50 | 0.5% risk | $0…$75 |
| 7 | Prop selection + first evaluation | 5 preconditions met | fee from the fee pot (never the risk pot) | −fee…account |
| 8–9 | Evaluation run | 30-day plan followed exactly | 0.25%–0.4% risk | pass or reset |
| 10–12 | Funded account | first payout + buffer | 0.25%–0.4% risk | $100–$500/month at $50k and ~4%/month |
| 12+ | Compound and scale | three positive months | same risk | slow, boring growth |

Note the honest shape of this: **the first six months produce almost no money and
almost all the value.** The people who quit do so in month three, for exactly that
reason, right before the record they had been building became valuable.

## 6.6 Routines

**Pre-session (10 minutes, before your session opens)**

1. Markets: check the trend glyph/ADX bars and volatility for your watchlist.
2. News: any high-impact release inside your session for your symbols? If yes,
   write the blackout window down.
3. Decide: does anything clear the evidence gate? If not, plan to trade nothing —
   and mean it.
4. Plan tool: for each candidate, entry/stop/target in R and position size for your
   balance. Set the alerts. Then close the app until it rings.

**In-session**

1. Trade only the alerts that fire. No "I noticed something".
2. Maximum 2 trades. Journal each one immediately after it closes.
3. Daily stop at −1.5% or −2R; daily cap at +2R (consistency-friendly).
4. If you break a rule, stop for the day and journal the breach.

**Post-session (5 minutes)**

1. Answer every alert, including the ones you skipped (use *settle from candles*).
2. Note one sentence: what was the market doing, and did your plan fit it?
3. Check slate is clean: no open positions beyond your plan, no alerts left
   unanswered.

**Weekly (30 minutes)**

1. Read the journal header: taken, skipped, unanswered, closed, win %, R per trade,
   total R, best, worst, streak, slippage.
2. Read the per-grade and per-market breakdown. Anything you should stop doing?
3. Back up: export the journal CSV and the settings.
4. Write one change for next week — **one**, and only if a metric is out of band.

**Monthly (2 hours, the audit that matters)**

1. Full export; recalculate expectancy by hand from the CSV (the app's numbers are
   correct, but doing the maths yourself is how you learn them).
2. Compare against the Part 6.5 scorecard; decide keep / change / stop on each
   strategy.
3. Decide the size for next month from the rules, never from the P/L.
4. If you are considering a prop purchase, re-check the five preconditions honestly.

## 6.7 Scorecard: the numbers that decide whether to continue

| Metric | Where | Target band | Action if outside |
|---|---|---|---|
| Trades taken per week | Journal | 2–6 | >8 = overtrading; <1 = no opportunity or too strict |
| Expectancy (R/trade, after costs) | Journal + CSV | > 0 after 50 trades | <0 -> stop trading, analyse by grade/market |
| Average slippage | Journal header | < 0.1R | change session, instrument, or execution method |
| Win % on closed trades | Journal header | 33%–55% for a 2R strategy | <30% -> check entries; >60% -> check targets |
| Rule breaches per 50 trades | your notes | ≤1 | any breach -> shrink risk until clean |
| Max drawdown so far | CSV | within your plan's expectation (Part 2.5) | exceed -> halve risk, review |
| Unanswered alerts | Journal badge | 0 | clear them before trading again |
| Untaken "A" grade alerts | Per-grade table | tracked, not zero | if grade A wins big and you never take them, your fear is the problem |

## 6.8 Kill switches (write these down and obey them)

| Trigger | Action |
|---|---|
| 3 losses in one day | stop for the day, journal, no re-entry |
| −5% of the account in a week | stop for 3 sessions, re-read your last 20 journals |
| −10% of the account in a month | halve risk until you reach a new equity high |
| 2 consecutive rule breaches | 1 week of alerts only — no live trades |
| You feel an urge to "make it back" | close the app. The next click is the expensive one |
| A prop account loses 50% of its drawdown allowance | risk drops to 0.25%, no exceptions |
| Life money is in the account | withdraw it today, then continue with the risk pot only |

## 6.9 Anti-patterns: the twenty ways this goes wrong

| Anti-pattern | Why it kills | The app-based fix |
|---|---|---|
| Martingale / doubling after a loss | one streak ends the account | fixed fractional risk; Plan tool size |
| Moving a stop away from price | converts a 1R loss into a 3R disaster | the alert's plan shows your stop before entry |
| Adding to losers | position size becomes unbounded | max 1 position per market, per the journal's "still open" rule |
| Trading all 14 strategies | no sample large enough to learn anything | Playbook A/B: two strategies |
| Ignoring the session filter | trading a strategy in conditions it was not built for | Sessions; Strategies catalogue lists legal hours |
| News gambling | stops taken out by spikes | News screen + 15-minute blackout |
| Chasing after the move | you buy the top of the impulse | Plan tool's "already ran" check |
| Revenge trading | the day's loss becomes the month's | daily kill switch |
| Over-sizing to "get back to even" | exactly how the 71% die | risk % is fixed before the session |
| Backtest overfitting | great curve, dead live | app is deliberately pessimistic; require 100 live trades |
| Trading borrowed money | variance becomes debt | three-pots rule |
| Buying evaluations as lottery tickets | expected fee spend explodes (Part 4.6) | five preconditions before any fee |
| Copying a "VIP" channel | no attribution, no measurement | the app has no signal feed |
| Changing strategy weekly | nothing ever reaches a sample | one change per week, logged |
| Measuring in money | hides the edge (or the lack of it) | journal everything in R |
| Ignoring costs | a 0.05R edge becomes negative | cost table in Part 2.4 |
| Withdrawing profits emotionally | compounding stops | 25% above deposit, monthly, in writing |
| Trading when tired/angry/drunk | rules evaporate | pre-session checklist; quiet hours |
| Hiding losses from the journal | you destroy your only asset | unanswered alerts badge; settle from candles |
| Believing a screenshot | survivorship bias | your CSV is the only evidence that counts |
