# Part 2 — The money maths you have to know

## 2.1 R: the only unit that matters

**1R = the money you lose if the stop is hit.** If you risk 0.5% of a $1,000
account, 1R = $5. Every result is then expressed as a multiple of R:

| Trade | Result | In R | In money (1R = $5) |
|---|---|---|---|
| Stop hit | −0.5% | −1.0R | −$5 |
| Time-out at half profit | +0.4% | +0.8R | +$4 |
| Target hit at 2R | +1.0% | +2.0R | +$10 |
| Stop moved to breakeven, then stopped | 0.0% | 0.0R | $0 |

Why this matters: **R is scale-free.** A $50 account and a $100,000 prop account
run the same strategy and produce the same R-series. Dollars make small accounts
feel hopeless and big accounts feel safe; R tells you the truth about the method
in both.

The app writes everything in R: alerts carry a plan with `SL`, `TP`, risk, R:R and
costs; the journal stores R; the Decide ranking is built on expectancy in R.

## 2.2 The breakeven win rate (memorise this table)

A strategy's reward:risk sets the win rate it needs just to break even *before
costs*:

| Reward:risk | Breakeven win rate | Comment |
|---|---|---|
| 1.0R | 50.0% | coin-flip territory — costs make it a loser |
| 1.5R | 40.0% | the realistic zone for continuation setups |
| 2.0R | 33.3% | most Kash Moni Radar strategies target here |
| 2.5R | 28.6% | rarer, needs patience |
| 3.0R | 25.0% | swing-style, low win rate, high variance |

This is the single most useful table in retail trading. If your strategy wins 45%
of the time at 2R, your edge is not "45% wins" — it is a **35% margin over
breakeven**, i.e. +0.35R per trade. If it wins 45% at 1R, it is a loser the moment
you pay spread.

## 2.3 Expectancy: what you actually earn per trade

For a 2R target, expectancy is `E = p × 2 − (1 − p) × 1`:

| Win rate | Expectancy | Growth per 100 trades at 1% risk | Verdict |
|---|---|---|---|
| 35% | +0.05R | ≈ +5% | indistinguishable from noise before costs |
| 40% | +0.20R | ≈ +22% | real, if it survives costs and slippage |
| 45% | +0.35R | ≈ +42% | strong |
| 50% | +0.50R | ≈ +65% | excellent, and rare |
| 55% | +0.65R | ≈ +91% | top-decile |
| 60% | +0.80R | ≈ +122% | almost certainly a backtest artefact — check for look-ahead |

Two warnings that the app's own evidence gate exists to enforce:

- **A 0.05R edge is not tradeable.** After a typical 10%–20% of R in costs, it is
  negative. That is precisely why the Ranker marks thin samples as *not
  recommended* rather than showing you a green arrow.
- **The nice-looking numbers live in backtests.** The app's backtester is
  deliberately pessimistic: one position at a time, stop assumed to hit first when
  a bar touches both stop and target, and every trade charged its class's
  round-trip cost. If a strategy still shows +0.2R there, you have something worth
  paper-trading.

## 2.4 Costs: why the market class you choose decides your edge

The app charges these round-trip costs (% of price) in the backtester, the Ranker
and the Decide ranking:

| Market class | Round-trip cost | What it is |
|---|---|---|
| Precious metals | 0.035% | gold ~30–40 cents spread |
| Deriv synthetics | 0.030% | R_10…R_100 spread |
| Forex majors | 0.012% | ~1–1.5 pip spread |
| Crypto futures | 0.100% | 0.05% taker each way |
| Crypto spot | 0.200% | 0.1% taker each way |

Cost as a share of your R depends only on how wide your stop is:

| Stop distance (% of price) | Crypto spot | Crypto fut | Forex | Metals | Synthetics |
|---|---|---|---|---|---|
| 0.15% | 133% | 67% | 8% | 23% | 20% |
| 0.30% | 67% | 33% | 4% | 12% | 10% |
| 0.50% | 40% | 20% | 2% | 7% | 6% |
| 1.0% | 20% | 10% | 1% | 4% | 3% |
| 2.0% | 10% | 5% | 1% | 2% | 2% |
| 3.0% | 7% | 3% | 0% | 1% | 1% |

Read across row 1 and you have the whole reason most 5-minute crypto scalpers lose:
a tight stop on spot crypto hands more than 100% of your R to the exchange. Read
row 4–6 and you see why swing-style stops on forex or metals leave the fees where
they belong — in the noise.

**Practical rules that fall out of this table:**

- On **crypto spot**, never scalp with a stop tighter than ~1% of price.
- On **crypto futures**, anything under 0.5% stop is paying a 20% tax.
- **Forex and synthetics** survive tight stops best; that is why the scalping
  strategies in the app (5m entries) are pointed at them.
- **Wider stop is not "more risk"** — it is the same risk with a smaller position.
  It costs you *less* in fees per R. What it costs is opportunities.

## 2.5 Drawdown: the arithmetic of getting back to even

| Drawdown | Gain needed to recover |
|---|---|
| −5% | +5.3% |
| −10% | +11.1% |
| −20% | +25.0% |
| −30% | +42.9% |
| −50% | +100.0% |
| −75% | +300.0% |

This is why "small loss" and "capital preservation" are not cliches. A 30% drawdown
does not just hurt — it forces you to make 43% back to be where you were.

And drawdowns of that size are *normal*, not exceptional. Simulating 100 trades of a
genuine 2R strategy at 1% risk per trade (20,000 paths):

| True win rate | P(max drawdown ≥ 5%) | ≥ 10% | ≥ 20% | Median max DD | 90th-percentile DD |
|---|---|---|---|---|---|
| 35% | 99% | 70% | 13% | 12.5% | 20.9% |
| 40% | 96% | 42% | 2% | 9.6% | 15.2% |
| 45% | 86% | 20% | 0% | 7.7% | 11.6% |
| 50% | 68% | 7% | 0% | 5.9% | 9.6% |
| 55% | 46% | 2% | 0% | 5.0% | 7.8% |
| 60% | 27% | 1% | 0% | 4.9% | 6.8% |

Consequences you should design around:

- At a 40% win rate, **a 10% drawdown happens in about 42% of 100-trade runs.** If
  you cannot emotionally survive that, you are over-sized, not unlucky.
- The 90th-percentile column is what you must *plan* for, not the median.
- On a prop account with a 10% **maximum** loss rule, the 45%–50% rows are the only
  honest operating zone at 1% risk. Below that, you need 0.25%–0.5% risk.

## 2.6 Losing streaks are not bad luck

With a 2R target, consecutive losses scale with risk per trade:

| Risk per trade | Losses that breach a 3% daily limit | a 5% limit | a 10% max-loss rule |
|---|---|---|---|
| 0.25% | 12 | 20 | 40 |
| 0.50% | 6 | 10 | 20 |
| 1.00% | 3 | 5 | 10 |
| 2.00% | 2 | 2 | 5 |
| 3.00% | 1 | 2 | 3 |

A 45%-win-rate strategy loses **five in a row** roughly once every 55 sequences of
five trades — i.e. it will happen to you in the first couple of months, whatever
you do. You cannot prevent streaks. You can only choose, in advance, the risk that
makes them survivable.

## 2.7 How many trades before you can believe your own results?

Statistically, the number of trades needed for a 95% confidence read on an edge of
E R per trade, when single-trade results have a standard deviation of σ R:

```
n = (1.96 × σ / E)²
```

| σ (typical: 1.0–1.5R for a 2R strategy) | Edge 0.10R | 0.15R | 0.20R | 0.30R | 0.50R |
|---|---|---|---|---|---|
| 1.0R | 385 | 171 | 97 | 43 | 16 |
| 1.2R | 554 | 246 | 139 | 62 | 23 |
| 1.5R | 865 | 385 | 217 | 97 | 35 |

Sit with that table for a moment. **To be statistically confident that a 0.2R edge
is real, you need roughly 100–220 measured trades.** Twenty winners in a row prove
nothing; thirty trades of anything prove nothing.

This is exactly why the app's Ranker demands 20 backtested trades before it will
even *mention* a setup (a floor, not proof), why the journal counts unanswered
alerts, and why the honest answer to "how long until I know?" is *months of
record-keeping, not weeks of screenshots*.

Corollary: never change a strategy on the strength of 10 trades. And never
celebrate a 10-trade hot streak — at 100:1 odds you would expect one somewhere in a
200-trade run.

## 2.8 Daily loss limits: the rule that ends most evaluations

If you risk r% per trade and take k trades in a day, a breach of a daily limit L
needs ceil(L/r) losses. Assuming a 50/50 outcome per trade, the probability a day
breaches the limit is:

| Trades per day | Risk 0.25% (L=3%) | 0.5% | 1% | 2% |
|---|---|---|---|---|
| 2 | 0% | 0% | 0% | 25% |
| 3 | 0% | 0% | 12% | 50% |
| 4 | 0% | 0% | 31% | 69% |
| 5 | 0% | 0% | 50% | 81% |
| 6 | 0% | 2% | 66% | 89% |
| 8 | 0% | 14% | 86% | 96% |

Look at the 1%-risk column: **take four trades a day at 1% risk and you have a 31%
chance of blowing a 3% daily limit — every single day.** Do that for a week and
failing is the base case, not bad luck. Drop to 0.25% risk and even an eight-trade
day is harmless.

That single paragraph explains the industry statistic from Part 1: most evaluations
die in the first week on a daily loss limit. It was not the strategy. It was the
risk-per-trade dial.

## 2.9 Position sizing: the same formula on every account

```
Position size = (Account × Risk %) ÷ (Stop distance × Value per point)
```

Worked examples (for sanity-checking what the app's **Plan** tool gives you):

| Account | Risk | Stop | Value per point | Position | Forced minimum? |
|---|---|---|---|---|---|
| $200 | 0.5% = $1.00 | EURUSD 20 pips | $0.10 per micro lot | 0.005 lots | **below the 0.01 minimum** -> your real risk is 1% |
| $400 | 0.5% = $2.00 | EURUSD 20 pips | $0.10 per micro lot | 0.01 lots | exactly at the minimum yes |
| $1,000 | 0.5% = $5.00 | EURUSD 20 pips | $0.10 per micro lot | 0.025 lots | yes |
| $600 | 0.5% = $3.00 | XAUUSD $3.00 (300 points) | $1.00 per 0.01 lot | 0.01 lots | at the minimum yes |
| $50,000 (prop) | 0.4% = $200 | GBPJPY 45 pips | ~$0.068 per 0.01 lot | 0.65 lots | yes |
| $100,000 (prop) | 0.3% = $300 | BTCUSDT 1.8% | contract-sized | see Plan tool | yes |

The important column is the last one. **Every venue has a minimum position, and
that minimum sets a floor on the risk your account is *forced* to take:**

| Market class | Typical minimum | Implied risk on a normal stop | Account needed for 0.5% risk |
|---|---|---|---|
| Forex micro lot | 0.01 lot | ~$2 (20 pips) | ~$400 |
| Gold | 0.01 lot (1 oz) | ~$3 ($3 move) | ~$600 |
| Crypto futures | ~$5 notional | ~$0.10 (2% stop) | ~$20 |
| Crypto spot | ~$5 notional | ~$0.10 (2% stop) | ~$20 |
| Synthetics | small fixed stake | check contract spec | a few $ |

Minimums differ per broker and change; **verify in your platform's contract
specifications before your first trade.** But the shape of the answer is stable:
*crypto derivatives and synthetics scale down to tiny accounts; classic MT5 forex
and gold do not.* On a $200 account, trading forex majors forces you to 1% risk per
trade simply because 0.01 lots is the smallest thing that exists.

## 2.10 Leverage is not the dial you think it is

You will hear "use 1:500 leverage and turn $100 into $1,000". Understand what
leverage does and does not do:

- Your **risk per trade is set by your stop distance and position size**, not by the
  leverage ratio. A 1% risk trade is a 1% risk trade at 1:10 or 1:500.
- What high leverage changes is your **distance to liquidation**. At 1:500, an
  adverse move of about 0.2% wipes the margin on a full-size position. You will be
  closed out before your stop is reached — the worst possible outcome, because you
  pay the loss *and* lose the chance to be right.
- The app never sizes from leverage. It sizes from **balance + risk %**, which is
  the only honest way to do it.

Rule: choose leverage high enough that margin never binds (so your stop, not your
broker, decides your exit), and low enough that a bad tick cannot liquidate you.
For most small accounts that means using well under 20% of available margin per
trade.

## 2.11 Compounding: what is actually achievable

| Monthly return | ×1 year | ×2 years | ×3 years |
|---|---|---|---|
| 2% | 1.27 | 1.61 | 2.04 |
| 3% | 1.43 | 2.03 | 2.90 |
| 5% | 1.80 | 3.23 | 5.79 |
| 8% | 2.52 | 6.34 | 15.97 |
| 10% | 3.14 | 9.85 | 30.91 |

Two lessons:

- **3%–5% a month is a genuinely good result** and it doubles to nearly triples an
  account in two to three years. It is also roughly the ceiling of what a
  disciplined retail trader sustains.
- **8%–10% a month sustained is top-decile**, and even then the failure mode is not
  the maths — it is the drawdown along the way (see 2.5) and the lifestyle
  temptation to withdraw the compounding.

The honest conclusion for a small account: **$100 at 5% a month is $5.** Compounding
cannot manufacture income from a small base in a useful timeframe — which is the
entire economic argument for prop capital, and the subject of the next two parts.
