# Part 3 — The numbers

Everything in this part comes from `tools/pass_sim.py` in this repository:
200,000 simulated evaluation paths per configuration, run on 8 December 2026. You
can re-run it and check every figure.

## 3.1 The model, stated openly

Honesty about the assumptions matters more than the output:

- Each trade risks a **fixed percentage of the starting balance** (no compounding).
- A win pays **R times the risk**, a loss costs exactly the risk. Spread and
  commission are assumed to be already inside the R, which is how the app's
  backtester charges them.
- Win probability is **constant** (the headline case is 42% at 2R), and trades are
  independent. Real edges decay and real results cluster.
- The evaluation ends on the profit target (pass), on a limit breach (bust), or when
  the trade budget runs out (timeout).
- **This is an upper bound, not a forecast.** It assumes you take exactly the
  modelled number of trades every trading day with no missed alerts, no slippage on
  stops and no rule breaches. Real pass rates are lower.

The headline case — 42% wins at 2R — is deliberately modest. It implies a
**+0.26R expectancy**, which is a good but not fantasy result for a trend-following
system with session filters, and it is the level the app's own Ranker is looking for
when it refuses to recommend a negative-expectancy setup.

## 3.2 The app's style under real firm limits

Risk 0.75% of the starting balance, maximum 3 trades a day, win rate 42% at 2R
unless stated.

| Configuration | Pass | Bust | Timeout | Median to pass | Best day <=30% of passes |
|---|---|---|---|---|---|
| FTMO 2-Step Standard ($10k) | **91.8%** | 2.7% | 5.5% | 40 trades / 14 days | 22.7% |
| FTMO 2-Step, 0.5% risk, 60-day budget | **94.9%** | 0.5% | 4.5% | 66 trades / 22 days | **100%** |
| Blueberry Prime 8/6 | 94.4% | 2.6% | 3.0% | 31 trades / 11 days | 32.1% |
| FundingPips 2-Step Pro 6/6 | 93.8% | 5.4% | 0.8% | 21 trades / 7 days | 0.0% |
| Maven 1-Step BNPL (no daily limit) | 91.8% | 2.7% | 5.5% | 40 trades / 14 days | 22.7% |
| FTMO 1-Step (end-of-day trailing) | 89.0% | 8.1% | 2.9% | 39 trades / 13 days | 23.3% |
| Alpha Pro 6% (3% daily) | 88.0% | 11.7% | 0.2% | 19 trades / 7 days | 0.0% |
| **1.0% risk x 5 trades/day** | 67.0% | **33.0%** | 0.0% | 21 trades / 5 days | 0.0% |

Four things fall out of that table:

1. **The daily limit is the biggest lever, and the trade cap controls it.** The
   difference between 0.75% x 3/day and 1.0% x 5/day is a 92% pass rate versus 67%,
   and a 3% bust rate versus 33%. Same edge, same firm, same strategies.
2. **Bigger targets are not harder than small ones.** A 10% target with a 10% buffer
   (FTMO 2-Step) is a *better* proposition than a 6% target with a 6% buffer (Alpha
   Pro), because the pass/bust ratio is what decides outcomes, not the target size.
3. **A no-daily-limit firm does not help this style.** Maven's no-daily-limit
   program produces the same 91.8% as FTMO, because with a 3-trade cap the daily
   rule was never the binding constraint. Do not pay a premium for removing a rule
   you cannot break.
4. **Trailing drawdown costs about 3 percentage points** of pass rate (89.0% vs
   91.8%) — real, but smaller than the effect of position sizing. Prefer static, but
   do not refuse a good firm only because one program trails.

## 3.3 How much does the edge matter?

Same firm and sizing (FTMO 2-Step, 0.75%, 3 trades/day), different assumptions about
your actual edge:

| Win rate / R | Expectancy | Pass | Bust | Timeout | Median trades |
|---|---|---|---|---|---|
| 38% / 2R | +0.14R | 71.7% | 10.5% | 17.9% | 49 |
| **42% / 2R** | **+0.26R** | **91.8%** | 2.7% | 5.5% | 40 |
| 45% / 2R | +0.35R | 97.6% | 0.8% | 1.5% | 34 |
| 50% / 1.5R | +0.25R | 93.6% | 1.0% | 5.4% | 44 |
| 42% / 1.5R | +0.05R | **45.3%** | 18.1% | 36.6% | 61 |

The last two rows are the most important in this document. **A 1.5R target with a
42% win rate is nearly a coin flip on the evaluation** (45% pass, 18% bust). Move the
same trader to a 2R target and the pass rate doubles. This is why Part 1.3 parks
every 1R-1.5R strategy during an evaluation: they are not "safer", they are
lower-expectancy, and the app can tell you the difference if you let the Journal
accumulate 100+ trades.

Practical rule: **do not buy an evaluation until your own logged R-series shows
+0.2R or better over 100+ trades.** At +0.14R you still pass 72% of the time, but
one bad month at +0.05R turns the fee into a lottery ticket.

## 3.4 Why three trades a day

The arithmetic from Part 1.4 again, now with the simulation behind it:

| Risk | Worst day at 3 trades | Reachable daily limit | Comment |
|---|---|---|---|
| 0.50% | 1.50% | 2% and above | Consistency-safe; slowest to target |
| **0.75%** | **2.25%** | 3% and above | The recommended balance |
| 1.00% | 3.00% | exactly 3%, at risk above | Do not, unless the limit is 4%+ |
| 1.50% | 4.50% | 5% and above | Only on a personal account you can lose |

Simulated breach probability for a 3% daily limit at 0.75% risk with 3 trades/day:
**zero** — the worst case is 2.25%. With 4 trades/day it stops being zero, and with
5 trades/day at 1.0% the bust rate over an evaluation is 33%. The cap is the single
highest-value rule in this playbook.

## 3.5 The consistency trap

For each configuration, the share of *passing* paths that would also satisfy a
best-day rule — the percentage of successful evaluations that a consistency rule
would have invalidated:

| Configuration | Passes that satisfy best day <=30% | best day <=50% |
|---|---|---|
| FTMO 2-Step, 0.75% x 3/day | 22.7% | 100% |
| FTMO 2-Step, 0.50% x 3/day | **100%** | 100% |
| Blueberry Prime 8/6, 0.75% | 32.1% | 60.1% |
| FundingPips 2-Step Pro 6/6, 0.75% | 0.0% | 45.9% |
| Alpha Pro 6%, 0.75% | 0.0% | 47.5% |

Two conclusions, both counter-intuitive:

- **Lower risk per trade makes consistency rules easier, not harder.** At 0.5% risk
  the equity curve is smoother and no single day dominates the total, so *every*
  passing path survives a 30% rule. At 0.75% only 23% do.
- **Small targets with tight buffers are the worst combination for a consistency
  rule.** On a 6% target with a 3% daily limit, a trader who passes usually did it
  in two or three good days — so 0% of passing paths satisfied a 30% best-day rule.

If your firm has a consistency rule: risk 0.5%, expect roughly 66 trades and 22
trading days to a 10% target, and treat every day that reaches +1.5% as a day to
stop.

## 3.6 What a funded account costs

`Cost per funded account = fee / pass rate`, with the listed $100k entry prices from
Part 2.6 and the pass rates from 3.2:

| Firm | Fee | Pass rate (modelled) | Cost per funded account | At the industry's 5-14% |
|---|---|---|---|---|
| FundingPips | $99 | 93.8% | **$106** | $707 - $1,980 |
| FTMO | $463 | 91.8% | **$504** | $3,307 - $9,260 |

And with a thinner edge (0.14R, 71.7% pass): FundingPips $138, FTMO $646. The gap
between the left and right columns of that table is the entire value of having a
measured edge, and it is measurable *before* you pay a fee — in the app's Journal,
on your own outcomes, for free.

Budget for **three attempts** at whatever number you land on, and only with money
you can lose three times without changing your life.

## 3.7 What would invalidate these numbers

- **Alert count varies.** The model assumes a fixed 3 trades a day. The app fires
  whatever the market gives — some days zero, some days five. Fewer trades means
  proportionally longer to target: at 1.5 trades/day, double the median days.
- **Correlated alerts.** Two gold strategies firing together are close to one trade
  with double risk. The 3-trade cap should be read as 3 *independent* trades.
- **Slippage and weekend gaps.** A stop is not a guarantee, especially on gold over
  a weekend. Costs are in the R, gaps are not.
- **Edge decay.** A strategy measured over three months may simply stop working. The
  Journal's rolling expectancy, not the all-time number, is the one to watch.
- **Rule breaches.** This simulation cannot model the news window you ignored, the
  fourth trade you took because it looked perfect, or the two positions you stacked
  on one symbol.
