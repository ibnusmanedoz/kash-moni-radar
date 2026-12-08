# Part 5 — Passing is not the goal

The evaluation is a test. The payout is the business. Most people who pass lose the
funded account in the first six weeks, for one of three reasons: they keep the
evaluation's position size, they start trading alerts they used to skip, or they
treat the first payout as a signal to buy a bigger evaluation.

## 5.1 What changes on the funded account

| | Evaluation | Funded |
|---|---|---|
| Risk per trade | 0.5%-0.75% | **0.25%-0.5%** |
| Trades per day | up to 3 | up to 2 |
| Core strategies | 4 | 2 (metals-trend + one other) |
| The target | a number | **none** — the only target is the next payout |
| Profit split | — | 80%, rising with scaling |

The funded account has no profit target, which sounds easier and is not: without a
finish line, the only thing that ends the account is a loss limit, and a loss limit
is breached by activity. Halve the risk, halve the trade count, keep two strategies.

## 5.2 Getting to the first payout

| Firm | Payout mechanics | Practical timeline |
|---|---|---|
| FTMO | Every 14 days; fee refunded with the first reward | First payout ~14 days after the first funded trade |
| FundingPips | Weekly on 2-Step Pro; daily on 1-Step Labs and both Lite programs | 7-14 days |
| Blueberry Funded | Every 14 days, minimum $100, after 3-5 trading days of 0.5% profit | ~14-21 days |
| Alpha Capital | On request, via Rise, Wise, bank transfer or crypto | ~14 days |

Do the arithmetic before you commit: on a $100,000 account, an 80% split of a 2%
month means **$1,600** — three or four times the fee of the evaluation that earned
it. That is the whole business case, and it is why the fee is a business expense
rather than a bet.

## 5.3 Scaling, multiple accounts, and the traps

- **Scaling plans** reward consistency, not size: FTMO scales toward $2M on
  sustained profit, FundingPips cycles splits upward with payout history, Alpha
  Capital pays 90% with an add-on. None of them scale a trader who breaches a daily
  limit once every six weeks.
- **Multiple accounts** (Blueberry to $400k allocation, FundingPips similar) look
  like leverage until you read the cross-account rules: hedging between your own
  accounts is prohibited nearly everywhere, and Maven's $10,000-per-30-days payout
  cap plus balance reset applies across all your accounts combined. Two accounts
  under the same cap is not double the income.
- **The reset trap.** If a firm resets the balance to its starting figure after
  every payout, capital never compounds. Prefer firms where profits sit on the
  balance, and treat the split percentage as secondary.

## 5.4 If you fail

**The first question is how you failed, not that you failed.**

| Failure mode | What it means | What to do |
|---|---|---|
| **Bust — daily limit** | A sizing or trade-cap failure | Fix the arithmetic (Part 1.4) and retry immediately; the edge was not the problem |
| **Bust — max loss** | Usually a run of 5+ losers in a losing streak, which is statistically normal | Retry with 0.5% risk, not 0.75% |
| **Bust — rule breach** (news, per-asset exposure, duration) | A process failure | Read the firm's rules as a list, write them into your daily checklist, then retry |
| **Timeout near target** | A trade-count or alert-frequency problem | More instruments, or a longer budget: prefer firms with no time limit |
| **Bust in the first two weeks, twice** | Your edge is not what the Journal claimed | Stop. Go back to the Journal. Do not buy a third. |

**Reset or new account?** Resets are cheaper only if the account is close to
breakeven and you failed on a rule you can actually fix. If you are down 6% and the
limit is 10%, a reset buys a 6% handicap. When in doubt, a fresh 6%/6% program on a
$50k account beats a discounted reset on a $100k you have already damaged.

**The seven-day rule.** After any failed attempt, seven days with no alert-triggered
entries, spent reviewing the Journal instead. Not because of superstition — because
the failure mode of a failed evaluation is a re-entry at double size on the same
day.

## 5.5 The honest expected value

Three numbers have to be true at once for an evaluation to make sense:

1. **Your edge is real**: +0.2R or better over 100+ logged outcomes.
2. **Your sizing respects the rules**: 0.5%-0.75%, 3 trades a day, one position per
   symbol.
3. **Your costs are survivable**: three attempted fees without changing your life.

When all three hold, the arithmetic is good: a $99 attempt at a 90% pass rate costs
about $110 per funded account, and one payout on a $100k account is an order of
magnitude larger. When any one of them fails, the fee is a raffle ticket with better
graphics.

The industry's real numbers — roughly 5%-14% of evaluations funded, about 7% of
buyers ever paid — are not evidence that prop trading cannot work. They are evidence
that most buyers have no measured edge and no written rule set when they pay. The
app exists to give you the first, and this document exists to give you the second.

## 5.6 When to stop buying evaluations

Write these down now, while the decision is free:

- **Three attempts**, then a full re-measurement in the Journal before a fourth.
- Two consecutive busts on a **daily limit** means the risk protocol is wrong, not
  the market.
- A bust in the **first week** of an evaluation at 0.5% risk means the strategy set
  is wrong for the regime; run the app's scan and re-measure for a month before
  paying again.
- If a payout has never arrived and the cumulative fees exceed the size of the
  account you would have funded yourself, stop — that is the point where the prop
  path has to show a return or be replaced by small live trading.
