# The Prop Firm Playbook

Which firms fit Kash Moni Radar, why most of them do not, and the exact
evaluation protocol that the app's own numbers support.

This is the fourth Kash Moni Radar document. **GUIDE.md** explains the screens.
**FAQ.md** answers "what does this button do". **How to Make Money With Kash Moni
Radar** is the general money manual — small accounts, risk maths, prop firms in
theory. This one is narrower and more operational: *of the ~90 prop firms in the
market, which ones can this app actually trade, and what exactly do you do on day
one of an evaluation?*

---

## Read this first

**This is not financial advice.** It is a rules-and-process document written by the
people who built the tool, for one user. It is not a promise, a signal service or a
forecast.

**Nothing here guarantees a funded account.** Every simulation in Part 3 is
conditional on you having a real edge and the discipline to size correctly. The
industry baseline is unchanged: roughly **5% to 14% of purchased evaluations end in
a funded account**, and about **7% of everyone who ever buys a challenge ever
receives a payout**. Those numbers include every buyer, edge or no edge.

**Rules change constantly and firms change them quietly.** Every firm fact in this
document carries the date it was read and the page it came from (Part 6.2). Prices,
discounts, drawdown models and news windows move month to month. Verify on the
firm's own site before you pay, every single time.

**A prop account is a business expense, not an investment.** You buy an
opportunity to prove a process. Budget for three attempts, not one.

---

## The one-page answer

If you read nothing else, this table is the conclusion.

| Decision | Answer | Why |
|---|---|---|
| Best overall fit | **FTMO — 2-Step Standard** | No consistency rule on the 2-Step, static 10% max loss, 5% daily, scalping allowed, MT5, fee refunded with the first payout, oldest firm in the market (2015) |
| Cheapest attempts | **FundingPips — 2-Step Pro** | 6%/6% targets, no consistency rule on Pro/Flex, scalping allowed, entry around $99 for a $100k account |
| Most rule-friendly | **Blueberry Funded — Prime 2-Step** | No consistency rule on *any* program, static evaluations, 8%/6% targets, broker-backed (Blueberry Markets) |
| Best if you want no daily limit | **Maven — 1-Step BNPL** | 10% static max loss, no daily loss limit, $5 upfront |
| Account size to start with | **$50,000 or $100,000** | Below $50k the targets are the same but the fee-to-target ratio is worse; above $100k the cost per attempt jumps |
| Instruments | **XAUUSD, EURUSD, GBPUSD, USDJPY** | Metals and majors — the classes where the app's cost model matches reality |
| Strategies to enable | **metals-trend, breakout-adx, pullback-ema** | The 2R-and-above targets; park the 1R-1.5R scalps for the evaluation |
| Timeframes | **15m entry, 1h trend** | The 5m/1m entries add trade count and cost without adding edge |
| Risk per trade | **0.5% with a consistency rule, 0.75% without** | Part 3.5: at 0.75% only 23% of passes satisfy a 30% best-day rule; at 0.5%, 100% do |
| Trades per day | **Hard cap 3** | 3 x 0.75% = 2.25% worst-case day, so no daily limit of 3% or more is reachable |
| Positions | **One per symbol, two open maximum** | Alpha Capital's per-asset risk rule and Blueberry's position limits both punish stacking |
| Expected pass rate (if your edge is real) | **92% at 0.26R; 72% at 0.14R** | Part 3.3 — the whole plan collapses without a measured edge |
| Do not buy an evaluation until | **The app's Journal shows 100+ logged trades at 0.2R or better** | The app's own Ranker refuses to recommend under 20 trades and negative expectancy; hold yourself to a higher bar |

---

## How to read this document

**Path 1 — "Just tell me which firm."** Read Part 2 (the shortlist and the
verification checklist). Then Part 4 (the protocol). Skip the maths if you must,
but understand that Part 3 is the reason the protocol looks the way it does.

**Path 2 — "Why these firms?"** Read Part 1 first. It shows the three filters that
removed futures firms, synthetic indices and news trading from consideration — which
is most of the market.

**Path 3 — "I already have a firm in mind."** Read Part 3 (does the maths work under
their limits?) and Part 4.7 (their specific rules mapped to what you must change).

---

## What is in this document

| Part | Topic | Read it when |
|---|---|---|
| 1 | Why the field collapses: three filters and a strategy-by-strategy legality table | before you look at any firm |
| 2 | The shortlist: four picks, side-by-side rules, Nigeria eligibility, 16-point verification checklist | before you pay |
| 3 | The numbers: Monte Carlo of the app's style under real firm limits | before you choose risk per trade |
| 4 | The protocol: settings, sizing, daily routine, firm-specific compliance | every trading day of the evaluation |
| 5 | After: first payout, scaling, failure and reset economics, when to stop buying | the day you pass, and the day you fail |
| 6 | FAQ, sources with dates, formulas, glossary | when in doubt |

All simulations were produced by `tools/pass_sim.py` in this repository, 200,000
paths per configuration, so you can re-run them and check every claim.
