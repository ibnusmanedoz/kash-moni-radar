# Part 4 — Prop firms: how they work, and whether they are better

## 4.1 What a prop firm actually is

A retail "prop firm" is not a trading house. It is a **capital-rental business**:

```
You pay a fee  ->  you trade a simulated account under strict rules
               ->  if you hit the profit target without breaking the rules,
                  you get a "funded" (still usually simulated) account
               ->  you keep 70%–90% of the profit, paid out monthly
```

Industry numbers for 2026, so you know the machine you are walking into:

| Fact | Figure |
|---|---|
| Retail prop trading revenue | ~$850M in 2026 (+45% year on year) |
| Challenge purchases per year | ~12 million, average fee ~$250 |
| Active funded traders | ~2.1 million |
| Firms still operating | ~120–150, down from a peak of 220+ in 2023 |
| Firms that closed Feb 2024 – late 2025 | 80–100 |
| Top five firms' share of new traders | ~62% (FTMO, FundedNext, The5%ers, Apex, Topstep) |
| New customers arriving via affiliates | 40%–50%, at $40–$80 per sign-up |
| Evaluations ending in a funded account | 5%–14% |
| Challenge buyers who ever get a payout | ~7% |
| Funded traders who get at least one payout | ~45% |

Two things follow immediately. First, **the fees are the business model**, not your
losses — which is why so much prop marketing reads like a lottery advert. Second,
**most firms are honest and most customers still fail**, which means the failing is
being done by the customers' risk management, not by rigged rules. That is
encouraging: it is fixable.

## 4.2 Rule anatomy: the nine rules that decide everything

| Rule | What it means | Typical values | How it kills you |
|---|---|---|---|
| Profit target | profit needed to pass the phase | 6%–10% | rarely the killer |
| Maximum loss (DD) | the floor the account can never touch | 6%–12%; **static**, **EOD** or **trailing** | death by a slow bleed, or by a drawdown peak |
| Maximum daily loss | loss allowed in one day, measured on **equity incl. open P/L** | 3%–5%, reset at a fixed hour | the #1 killer; most failures happen here, in week one |
| Minimum trading days | days you must trade before payout | 0–10 days | harmless |
| Consistency rule | no single day may be more than X% of total profit | 30%–50% | a great day can block your payout indefinitely |
| News restrictions | no opening/closing positions around high-impact releases | often minutes either side | an invisible stop-out |
| Weekend/holding rules | positions must be flat over the weekend | varies | forced exit at the worst moment |
| Automation / copy rules | EAs, copy trading, account sharing limits | often banned | instant termination |
| Payout conditions | winning days, buffers, caps, waiting periods | e.g. 5 winning days of $150+, min payout $125–$1,000 | delays the money you already earned |

Three drawdown models, because the differences cost real money:

- **Static** — a fixed line that never moves (e.g. 50K account: never below
  $48,000). Simplest and fairest. Prefer it.
- **End-of-day (EOD)** — the line recalculates once a day from your closing balance.
  Intraday swings below it do not kill you. Reasonable.
- **Trailing** — the line follows your peak balance upward. Example: a 50K account
  with a $2,500 trailing drawdown; you reach $52,000 so the line trails to $49,500,
  and a normal pullback from there closes the account even though you are still
  $1,500 up on the month. **The most dangerous model for a giveaway back your
  profits style.**

## 4.3 The two families of firms

| | Forex/CFD style (e.g. FTMO-shaped) | Futures style (e.g. Apex/Topstep-shaped) |
|---|---|---|
| Profit target | 10% (1-step) or 10% then 5% (2-step) | ~6% of account size |
| Max loss examples | 10% of initial capital, EOD trailing | $1,500 on 25K · $2,500 on 50K · $3,000 on 100K · $4,500 on 150K |
| Daily loss | 3%–5%, recalculated at a fixed hour (FTMO: 00:00 CE(S)T) | often no separate daily limit, or one based on profits |
| Consistency | yes — e.g. FTMO: best day ≤ 50% of total profit (1-step) or ≤ 30% (2-step) on accounts opened after Oct 2026 | often 40% |
| Time limit | frequently none on 1-step (FTMO: no time limit) | usually none or long |
| Payout split | 80%–90% | 80%–100% (often 100% up to $10,000, then 90%) |
| Payout conditions | first payout after a set period; fee refunded on first payout at some firms | e.g. 5 profitable days of $150+, min payout $125–$1,000 per cycle |
| Entry fee | from about €89 for the smallest account | from a few tens of dollars, promotions are constant |
| Instrument fit | forex, indices, metals, crypto CFDs | index futures (ES, NQ, CL, GC) |

Plus a third, newer product: **instant funding**. You skip the evaluation and pay
more for a live-rule account. It is usually the worst value per dollar of capital
(you pay for access, not for proof) — treat it as a fee-for-capital product and
price it accordingly.

## 4.4 The maths of a challenge

Convert the target into R, using the risk-per-trade you actually intend to use:

| Account | Target | At 0.25% risk | At 0.5% risk | At 1% risk |
|---|---|---|---|---|
| $10,000 | 6% | 24R | 12R | 6R |
| $10,000 | 10% | 40R | 20R | 10R |
| $50,000 | 6% | 24R | 12R | 6R |
| $50,000 | 10% | 40R | 20R | 10R |
| $100,000 | 10% | 40R | 20R | 10R |

And the same target expressed as **trades**, at two honest levels of edge:

| Target | At 0.25R per trade | At 0.50R per trade |
|---|---|---|
| 6R | 24 trades | 12 trades |
| 10R | 40 trades | 20 trades |
| 20R | 80 trades | 40 trades |
| 40R | 160 trades | 80 trades |

So a $100,000 FTMO-style 1-step (10% target) at 0.5% risk and a genuine 0.5R edge
is **20 trades** of work. That is not an impossible task. That is a fortnight.

Now the same maths with the failure modes included. Monte Carlo, 20,000 paths of a
2R strategy, "pass" = reach the target before touching the maximum loss:

| True win rate | Edge/trade | Target | Max DD | P(pass) | P(fail) | P(still open after 80 trades) | Median trades to pass |
|---|---|---|---|---|---|---|---|
| 40% | +0.20R | +10R | 6R | 69% | 28% | 3% | 25 |
| 45% | +0.35R | +10R | 6R | 86% | 13% | 1% | 20 |
| 50% | +0.50R | +10R | 6R | 94% | 6% | 0% | 16 |
| 40% | +0.20R | +10R | 10R | 80% | 11% | 9% | 28 |
| 45% | +0.35R | +10R | 10R | 94% | 3% | 2% | 22 |
| 50% | +0.50R | +10R | 10R | 99% | 1% | 0% | 17 |
| 45% | +0.35R | +20R | 16.7R | 80% | 0% | 19% | 45 |
| 50% | +0.50R | +20R | 16.7R | 96% | 0% | 4% | 36 |

**Read the gap.** With a real, measured, cost-aware edge, evaluations pass most of
the time. The industry's 5%–14% pass rate is a statement about the *population
buying evaluations*, not about the difficulty of the rules. Most buyers have no
measured edge, and Part 2.8 shows exactly how they die: four trades a day at 1%
risk breaches a 3% daily limit 31% of the time.

Two more useful numbers:

- **P(open after 80 trades) is not failure.** At +20R targets, 19% of 45%-win-rate
  paths were neither passed nor busted — they were still grinding. Patience is a
  position.
- **The drawdown limit is the binding constraint, not the target.** Doubling the
  DD from 6R to 10R raises a 40% win-rate pass probability from 69% to 80%. That is
  the single most valuable thing to shop for in a firm's rulebook.

## 4.5 The consistency rule is the real trap

FTMO's current wording is a good illustration: to pass a 1-step evaluation, or to be
eligible for a reward, **your best day may not be more than 50% of your total
profit** (30% on 2-step accounts opened after 12 October 2026). Exceeding it is not
a breach — you just have to keep trading until the ratio normalises.

Worked example: you make $6,000 on day 1, lose $2,000 on day 2, make $4,000 on day 3
and $2,000 on day 4. Total profit $10,000. Your best day is 60% of that, so under a
30% rule you would need **$20,000 of total profit** before that first day stops
blocking you.

Consequences for how you trade, not just how you report:

- A "one big day" style (news spikes, high-volatility breakouts with a big size) is
  structurally penalised. Spread the profit: cap your day.
- The app helps here more than it looks: alerts arrive as a plan, the journal
  records each outcome separately, and the per-alert workflow naturally produces
  many *small* results rather than one heroic day.
- Practical rule: **stop for the day at +1.5R to +2R, and at −1.5R.** Capping both
  ends flattens the daily distribution, which is exactly what consistency rules
  reward — and it also keeps you inside the daily loss limit.

## 4.6 So is a prop firm better? The honest verdict

**Compared to trading your own $200: yes, dramatically — if you already trade
well.** Compared to trading your own $2,000: usually yes. Compared to *learning* on
your own $200: no.

| | Personal account | Prop evaluation | Funded prop account |
|---|---|---|---|
| Capital you control | what you saved | $10k–$200k simulated | $10k–$200k simulated |
| Cost of that capital | 0 (it is your money) | one fee (~$15–$500) | share of profit (10%–20%) |
| Worst case | you lose your capital | you lose the fee | you lose the account + the fee already paid |
| Drawdown rules | yours | strict daily + max DD | strict daily + max DD, reset on payout |
| Time pressure | none | usually none on 1-step | payout schedule, consistency per cycle |
| Realistic income at 4%/mo | $8 on $200 · $80 on $2,000 | – | $400 on $100k, 80–90% split ≈ $320–$360 |
| Failure mode | slow bleed, no record | daily-limit breach in week 1 | consistency rule, news rule, tilting |

The verdict, in one paragraph:

> **A prop evaluation is the cheapest capital on earth for a trader who has already
> proved they can trade — and the most expensive tuition on earth for one who has
> not.** With a measured +0.35R edge, a $100,000 evaluation costs ~€89–€500 once and
> pays $320–$360 a month at a modest 4%. Without a measured edge, you are paying
> $250 a month to convert normal trading variance into a guaranteed loss. The rules
> do not create the difficulty; they only make your existing difficulty faster and
> more final.

**The precondition to buy one** (these are the Part 1.3 gates, restated as an
entry fee filter):

1. 100+ taken trades journaled in the app, positive expectancy **after costs**.
2. Average slippage under 0.1R (you execute your plans, roughly, in the real
   market).
3. No more than one rule breach per 50 trades, on your *own* rules.
4. A maximum drawdown on your personal account that you have personally sat
   through without changing size.
5. The fee is money you could lose three times without it affecting your life.

If any of those is missing, the correct next step is Playbook A or B — not a
purchase. That is not a sales pitch to keep you on a personal account; it is what
the pass-rate statistics are telling you.

**Expected cost of your attempts** — this is the number nobody quotes you, and it
is simply the fee divided by your true pass probability:

| Fee | You pass 5% of the time | 12% | 25% | 40% |
|---|---|---|---|---|
| $15 | $300 | $125 | $60 | $38 |
| $50 | $1,000 | $417 | $200 | $125 |
| $89 | $1,780 | $742 | $356 | $222 |
| $130 | $2,600 | $1,083 | $520 | $325 |
| $250 | $5,000 | $2,083 | $1,000 | $625 |
| $500 | $10,000 | $4,167 | $2,000 | $1,250 |

If your true pass probability is 12% (the industry average), a $500 fee means an
expected $4,167 of fees to get funded once. If your probability is 40% — which is
where a person with 100 logged trades and a +0.3R edge should be — the same fee
costs $1,250 expected, and the honest play is the **smallest account that carries
the same percentage rules**, because the target and the drawdown are both
percentages. You are buying the *rules*, not the size; size is what you scale into
after you pass.
