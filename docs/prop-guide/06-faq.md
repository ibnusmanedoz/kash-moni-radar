# Part 6 — FAQ, sources, formulas, glossary

## 6.1 FAQ

### Choosing a firm

**Which single firm should I start with?**
FTMO 2-Step Standard for the rule set, FundingPips 2-Step Pro for the price. If you
want the most forgiving rulebook and a broker behind the firm, Blueberry Funded
Prime. Pick one and stop researching — the firm choice is worth a couple of
percentage points of pass rate; the sizing rule is worth thirty.

**Why are there no futures firms in the shortlist?**
The app has no futures coverage. It watches MT5-style FX, metals, crypto CFDs and
synthetics. Evaluation or not, it cannot alert on ES or NQ.

**What about firms not mentioned here?**
The four picks are the ones where the *program you can buy* satisfies all five
criteria in Part 2.1 at once. Plenty of other firms are acceptable; read the
16-point checklist (Part 2.5) instead of trusting any list, including this one.

**Is a 1-Step or a 2-Step better for this style?**
2-Step, for one reason: the daily loss limit is usually more generous and the target
is smaller relative to the buffer. 1-Step programs need roughly 10% profit before you
have a funded account, which strains the trade cap.

**Can I pass with a 1%-risk, 5-trades-a-day style?**
You can, and the simulation says your bust rate is about one in three. The same edge
at 0.75% and 3 trades a day passes 92% of the time. Same strategies, same firm.

### Rules and breaches

**What actually kills evaluations?**
In order: sizing that makes the daily limit reachable, taking more than 3 trades,
holding through news, and stacking positions on one symbol during a per-asset risk
regime. The profit target is rarely the problem.

**What is a consistency rule and do I care?**
It caps how much of your total profit may come from one day (20%-50% depending on the
firm). You care if you use 0.75% risk with correlated alerts: only 23% of simulated
passing paths satisfied a 30% rule at that risk, and 100% did at 0.5%.

**Is news trading really prohibited?**
Not trading around news — *entering or exiting* inside a defined window, usually 2-5
minutes before and after a high-impact release. FTMO 2 minutes on funded Standard,
Blueberry 2 minutes, FundingPips 5 minutes, BrightFunded 5+5. The app's news pause
plus your own 5-minute buffer covers all of them.

**Can I hold over the weekend?**
At most firms yes, and it is often better than closing on Friday's spread. Check the
funded-stage rules on the specific program, and remember a weekend gap can jump a
stop.

**Do expert advisors matter to me?**
Only as a proxy for how strict a firm is. The app does not place orders, so an EA ban
does not affect it — but a firm banning EAs, hedging and gap trading usually has the
tightest discretionary rules too.

**What is a soft breach?**
A rule breach where the firm removes the offending profit or trade instead of
closing the account — BrightFunded's news rule and some minimum-hold rules work this
way. A hard breach ends the evaluation.

**Can I trade two accounts at once?**
Usually yes, if you do not hedge between them and, at some firms, if the accounts are
not run by different people. Read the cross-account section before you buy a second.

### The maths

**Where do these pass rates come from?**
`tools/pass_sim.py` in this repository: 200,000 Monte Carlo paths per configuration,
run 8 December 2026. Assumptions are stated in Part 3.1 — constant win rate, fixed
fractional risk, costs inside R.

**Why is 92% so much higher than the 10% pass rates I read about?**
Because the 10% figure describes everyone who buys a challenge, including people with
no edge and no rule set. The 92% is conditional on a +0.26R expectancy and strict
sizing. With a thin edge (+0.05R) the same protocol passes 45% of the time.

**How many trades does it take?**
Median 40 trades at 0.75% risk on a 10% target, about 14 trading days at 3 trades a
day, or 66 trades / 22 days at 0.5%.

**What if the app only fires one alert a day?**
Then the timeline roughly doubles — the median trade count is unchanged. The
simulation's fixed 3-a-day assumption is the optimistic end.

**Does the R:R of a strategy matter more than the win rate?**
For this app, yes: 42% at 2R passes 92%, while 42% at 1.5R passes 45%. Target you
can reach beats win rate you have to pray for.

**Should I use compounding?**
Not on an evaluation — fixed risk on the starting balance. Compounding a drawdown
compounds the breach.

### Using the app

**Which strategies do I enable?**
metals-trend, breakout-adx, pullback-ema, ny-continuation. Everything under 1.5R
target stays parked until the evaluation is funded.

**Which symbols?**
XAUUSD plus two or three majors. The app's cost model is realistic for FX and metals;
crypto CFDs have wider spreads at most firms and synthetics are not available at all.

**What is the Plan tool for?**
It turns entry, stop and target into a position size from your balance and risk%.
Use it on every single alert — it is also the fastest way to notice a stop that is
twice as wide as usual.

**How do I know the alerts are any good?**
The Journal. Log every alert, taken or skipped, and read the rolling expectancy in R
after 30 and 100 outcomes.

**Do I need the scan if I only trade four symbols?**
The scan tells you which *markets* suit which strategy right now, which is regime
information. It is useful in week one and optional afterwards.

**Can I use Telegram alerts?**
Yes, and you should. It is the only way to see an alert without holding the phone,
and it keeps a copy of every alert off the device.

**Does the app enforce the trade cap or the one-position-per-symbol rule?**
No. Neither exists as a feature. They are written rules in Part 4 and your job to
follow.

### Payouts and after

**When is the first payout?**
14 days at FTMO and Blueberry, 7-14 at FundingPips (daily on some programs), on
request at Alpha Capital. The fee is refunded with the first reward at FTMO.

**How much is a payout worth?**
On a $100k account at an 80% split, a 2% month pays $1,600 — several times the fee of
the evaluation that produced it. That ratio is the entire reason to do this properly.

**Should I increase size once funded?**
No — reduce it (0.25%-0.5%) and cut to two strategies. The funded account has no
target, so the only thing you can do is breach it.

**What if I fail?**
Part 5.4. Diagnose the failure mode first: daily limit, max loss, rule breach or
timeout. Fix the one thing that caused it, then retry once.

**When do I stop?**
Three attempts, then a re-measurement before a fourth. If cumulative fees exceed the
account size you could fund yourself, the prop path has to start paying or be
dropped.

### Practicalities from Nigeria

**Will they pay a Nigerian trader?**
FTMO, FundingPips, The5ers, Funded Trading Plus and Next Level Funded all accept
Nigerian traders on their published lists, and payouts are made in USD via crypto,
Rise/Riseworks or bank transfer. Confirm in the signup dropdown before paying.

**Is any of this legal in Nigeria?**
"Not legal advice": the SEC has issued circulars about unregulated FX platforms and
the ISA 2025 moved parts of this perimeter. The firms accept Nigerian clients; where
that sits against local rules is a question for a Nigerian professional, not a trading
manual.

**Can I use a VPN?**
Prefer not to. Several firms restrict IP regions and Maven explicitly requires your
IP to stay in one region. A hopping VPN is a rule breach waiting to happen.

## 6.2 Sources

| # | Source | What it provided | Read |
|---|---|---|---|
| 1 | thepropfirmguide.com/prop-firm-rules-comparison/ — rules hub covering 28 futures, 40 forex, 13 crypto and 7 perps firms; page last updated 7 Dec 2026 | Drawdown models, news windows, weekend/overnight/session rules, EA and copy-trading policies, consistency rules by program | 8 Dec 2026 |
| 2 | thepropfirmguide.com — firm review pages for FTMO, FundingPips, Blueberry Funded and Maven Trading | Targets, daily and max loss, minimum days, splits, platforms, firm history, payout cycles | 8 Dec 2026 |
| 3 | thepropfirmguide.com — best prop firms for African traders | Nigeria, South Africa and Kenya eligibility; the list of futures firms restricting Nigeria | 8 Dec 2026 |
| 4 | alphacapitalgroup.uk and help.alphacapitalgroup.uk — Max Risk Rule (updated 4 Nov 2026), prohibited strategies (23 Jun 2026), country availability (30 Jun 2026) | Per-asset risk caps, the 2-minute average duration rule, prohibited strategies, 202-country coverage, company number 13719951 | 8 Dec 2026 |
| 5 | BrightFunded help centre — trading news; prohibited strategies (24 Sep 2025) | The 5-minutes-before/5-after funded window and the soft-breach treatment | 8 Dec 2026 |
| 6 | maventrading.com — program rules | No daily loss limit, 10% static max, BNPL fee, $10k payout cap per 30 days, balance reset, 20% best-day rule, IP and dormancy rules | 8 Dec 2026 |
| 7 | `tools/pass_sim.py` in this repository | Every pass, bust and consistency figure in Part 3 | 8 Dec 2026 |
| 8 | `docs/KashMoniRadar-Money-Guide.pdf`, Parts 2 and 4 | Risk maths, expectancy, the 0.25%-0.5% prop sizing band this document refines | Dec 2026 |
| 9 | propnavi (SEC Nigeria circular, ISA 2025 commentary) | The regulatory grey zone referenced in Part 2.4 | Dec 2026 |
| 10 | atlasfunded.com blog — "firms with no daily drawdown" | A lead only: it is a firm's own marketing page, so every claim taken from it was re-checked against sources 1-6 before use | 8 Dec 2026 |

Unverified claims were excluded rather than repeated. Where this document states a
number, it is either in the table above or computed by `pass_sim.py`.

## 6.3 Formulas

```
Expectancy per trade   E = p x R - (1 - p)          p = win rate, R = reward:risk
Breakeven win rate     p* = 1 / (1 + R)
Worst-case day         = risk_per_trade x trades_per_day     (must be < daily limit)
Cost per funded acct   = fee / pass_rate
Days to target         ~ target% / (E x risk% x trades_per_day)
Consistency check      best_day_profit / total_profit <= rule%
```

Worked example of the last one, for the FTMO 2-Step case that passed: 40 trades to a
10% target at +0.26R expectancy and 0.75% risk implies roughly 10.4% of profit, so a
single day producing 3.1% of that account would be 30% of total profit — which is why
0.75% risk with clustered wins fails a 30% rule and 0.5% risk does not.

## 6.4 Glossary

**Allocation** — the total capital a firm will put behind one client across multiple
accounts.
**BNPL (buy now, pay later)** — a challenge where a token fee is paid upfront and the
balance is charged only if you pass.
**Consistency / best-day rule** — a cap on the share of total profit that may come
from one day, one trade or one symbol.
**Daily loss limit** — the maximum loss allowed in a single trading day, usually
measured on equity, so open positions count.
**Drawdown (static vs trailing)** — static is measured from the starting balance;
trailing follows the equity high, or the end-of-day high, upward.
**Dormancy** — an inactivity period (often 30 days) after which an account is
breached.
**HFT / tick scalping** — strategies that profit from execution speed or sub-second
price movement; prohibited almost everywhere.
**One-sided bet** — concentrating a portfolio in a single direction or instrument;
prohibited at some firms, and the reason for per-asset risk caps elsewhere.
**Per-asset max risk** — a limit on total open risk in one instrument, which counts
re-entries in the same direction within a time window.
**Profit split** — the share of profits paid to the trader, typically 80%, rising to
90% with scaling or add-ons.
**Reset** — paying to restore a breached evaluation to its starting balance.
**Soft breach** — a rule violation that forfeits the offending trade or profit
instead of the account.
**Synthetics** — Deriv's proprietary index products (R_10, R_25, Boom/Crash). Not
available at any prop firm.
