# Part 4 — The protocol

The rules, in the order you will need them. Nothing here is optional, and nothing
here is original: every number comes from Part 3.

## 4.1 The protocol on one page

1. **Risk 0.5% per trade** if the firm has a consistency rule, **0.75%** if it does
   not. Never a dollar amount, never a feeling.
2. **Maximum 3 trades a day.** Not 3 alerts — 3 *entries*. If the third trade is
   running, you are done for the day.
3. **One position per symbol, two open at once.** No exceptions, no "it is a
   different strategy".
4. **Only the four core strategies**, on 15m entries with the 1h+ trend filter
   (metals-trend, breakout-adx, pullback-ema, ny-continuation).
5. **News pause on**, and no new entries within 5 minutes of a high-impact release
   even where the firm allows 2.
6. **Everything logged, including the alerts you skip.** The journal is the reason
   you know whether to buy the next evaluation.
7. **Two losses in a day and you stop for the day.** Three is the legal maximum, two
   is the actual limit.
8. **The account is finished the moment the target is hit.** Stop trading and
   request the pass, even if it is 10:00.

## 4.2 App setup checklist

| Setting | Value | Why |
|---|---|---|
| Strategies | metals-trend, breakout-adx, pullback-ema, ny-continuation | The 2R+ targets from Part 1.3 |
| Timeframes | 15m entry, 1h/4h trend | The 5m/1m entries add count, cost and duration-rule risk |
| Instruments | XAUUSD, EURUSD, GBPUSD, USDJPY | Metals plus the three liquid majors with the app's cost model |
| Session filter | London and New York | Funded firms are indifferent; your edge is not |
| News pause | On, plus a 5-minute personal buffer | Beats arguing about whether a window is 2 or 5 minutes |
| Alerts | Whole-symbol watch on the four instruments | Four symbols is ~90% of the alert quality with none of the noise |
| Telegram copies | On | Alerts you can see without holding the phone |
| Journal | "I took it" on every alert, taken or not | The record that gates the next fee |

Leave the scan running across the watchlist, but treat its output as *information*
about regime, not as a list of trades to take. During an evaluation the four symbols
above are your entire universe.

## 4.3 Sizing, worked out

The app's Plan tool does this arithmetic for you — check it against these numbers
until you trust your eye.

**0.5% risk on a $100,000 account = $500 per trade**

| Instrument | Stop | Size | Check |
|---|---|---|---|
| EURUSD | 25 pips | 2.00 lots | 25 x $10 x 2.00 = $500 |
| GBPUSD | 30 pips | 1.66 lots | 30 x $10 x 1.67 = $501 |
| USDJPY | 20 pips | 2.50 lots | verify pip value in JPY terms in the app's Plan |
| XAUUSD | $8.00 | 0.62 lots | $8 x 100 oz x 0.62 = $496 |

**0.75% risk on a $100,000 account = $750 per trade**

| Instrument | Stop | Size | Check |
|---|---|---|---|
| EURUSD | 30 pips | 2.50 lots | 30 x $10 x 2.50 = $750 |
| XAUUSD | $10.00 | 0.75 lots | $10 x 100 x 0.75 = $750 |

On a $10,000 evaluation the same 0.5% is **$50 per trade** — a 25-pip EURUSD stop is
0.2 lots, which is the reason small evaluations are harder: the granularity is
coarse and one extra 0.1 lot is a 50% sizing error. Prefer $50k and up.

Two hard rules on top of the arithmetic: **round down**, never up; and **if the
computed size looks exciting, you have made an error.**

## 4.4 The daily routine

**Before the session (5 minutes).** Check the calendar for high-impact releases on
your four symbols. Pick today's first allowed entry window (London 08:00, New York
08:00-17:00 Europe/London, per the app's session logic). Note the day's risk budget:
3 trades x 0.75% = 2.25% of the account, and no more.

**During the session.** When an alert arrives on a core strategy: open the plan,
confirm the stop is where the strategy says, take the size the Plan tool computes,
and place the order with both stop and target. Then close the app. The next alert is
not a reason to add to a position or to reverse one.

**The three-line log, every alert, taken or skipped.** Strategy, take or skip, and
one sentence of why. Over 100 alerts that log is worth more than any indicator.

**After the session.** Log the outcomes; export nothing, fix nothing. If you took
two losses, you are done. If you took three, stop looking at charts for the rest of
the day.

**The 5-minute end-of-day check.** (1) Is the day's risk inside the limit? (2) Is
best-day profit inside the consistency rule? (3) Are all positions either closed or
inside the news window? (4) Did anything get taken that was not a core strategy?
If yes to the last one, note it and expect it to cost you the evaluation if it
becomes a habit.

## 4.5 The weekly review

Once a week, 30 minutes, no charts open:

- Rolling expectancy from the Journal in R. Below +0.2R over the last 30 trades?
  Reduce risk or stop and re-measure.
- Trades taken outside the four core strategies. Target: zero.
- Alerts skipped, and whether the skips were right. This proves the filters work.
- Days the daily limit or the trade cap were approached. If the cap binds often,
  the alert set is too wide, not the cap too small.
- Worst single day as a percentage of profit so far, if a consistency rule applies.

## 4.6 Firm-specific compliance

| Firm | The one extra thing you must do |
|---|---|
| FTMO | Enable the news pause and respect the 2-minute funded window; take at least one trade every 30 days |
| FundingPips | At a 3% daily limit, never exceed 3 trades at 0.75%; check the risk-per-idea cap on Flex and Zero before choosing the program |
| Blueberry Funded | Cap risk at 1.5% per trade idea, 4 positions per pair, 7 total; keep a 0.5% profit run of 3-5 days before the first payout |
| Alpha Capital | Keep the average trade duration above 2 minutes (15m entries only) and watch the 2%-3% per-asset rule: no second position on a symbol that is already drawn down |

## 4.7 Anti-patterns that fail evaluations

- **Taking every alert.** Fourteen strategies across dozens of symbols is a research
  tool. Three a day is a trading plan.
- **Both directions on one symbol.** Hedging is prohibited at several firms and is
  double the cost with half the information.
- **Re-entering after a stop.** The strategy has fired and failed; a second entry is
  a new trade, and it will usually be the fourth of the day.
- **Holding through news because the position is in profit.** The window is measured
  in minutes and the breach is not appealable.
- **Adding to a loser "at a better price".** On a per-asset risk rule this is how a
  0.75% loss becomes a 3% exposure.
- **Sizing up after two losses.** The classic. Two losses at 0.75% is 1.5%; the third
  trade is still 0.75%.
- **Watching the equity instead of the Journal.** The Journal is the only thing that
  tells you whether the fee was worth spending.
