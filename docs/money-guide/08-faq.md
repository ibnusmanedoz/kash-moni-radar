# Part 7 — FAQ, rules of engagement, glossary and sources

## 7.1 FAQ — the money questions

**Can Kash Moni Radar trade for me?**
No. It is alerts only. No broker connection, no API key, no execution of any kind.
Every order is placed by you, in your platform, after a human decision.

**So how does an alerts-only app make me money?**
By making the four inputs in Part 1.4 measurable: it manufactures and ranks setups
(expectancy), gives you a position size (risk), filters noise (trades), and keeps
the record (evidence). It cannot create an edge; it can stop you from destroying one.

**How much can I realistically make with $100?**
$0–$5 a month at a good 3%–5%, because the maths is the maths (Part 3.2). The
realistic value of a $100 account is the *record* it produces, which is what makes
larger capital available to you later (personal savings or a prop firm).

**What about $1,000?**
$30–$50 a month if you are genuinely good and consistent, with losing months
included. Anyone claiming $1,000 a month from $1,000 is claiming 100% a month.

**Can I make $100 a day?**
Only with roughly $60,000–$100,000 of capital (at 3%–5% a month, that is $1,800–$5,000
a month, i.e. ~$60–$165 a day). That is why prop firms exist: they rent you that
capital for a fee. With a $200 personal account, "$100 a day" is not a target; it is
a fantasy that will cost you the account.

**Is a prop firm better than trading my own money?**
Better *if you already have a measured edge*, worse if you do not (Part 4.6). A
$100,000 evaluation costs one fee and can pay $320–$360 a month at a modest 4% —
that capital efficiency is unbeatable. But the rules convert your normal variance
into a total loss of the fee, so an unmeasured trader is simply buying faster
failure.

**How much money do I need to start?**
$200 is the practical floor for MT5 forex/gold at sane risk; $20–$50 works for
crypto derivatives or synthetic indices (Part 3.3). Below $20, stay in Playbook A —
the record is free.

**Which market should I start with?**
One with (a) small minimum size, (b) low cost as a share of R, (c) hours that fit
your life. Usually: forex majors or synthetics for tight-stop strategies, crypto
futures for wide-stop swing entries.

**Should I use high leverage?**
Use enough that margin never binds, and low enough that a bad tick cannot liquidate
you. Leverage does not change your risk per trade — your stop and size do (Part 2.10).

**How many strategies should I run at once?**
Two, for the first 100 taken trades. Fourteen is a catalogue, not a portfolio.

**How many trades a day?**
One or two. Part 2.8 is the reason: four trades a day at 1% risk breaches a 3% daily
limit 31% of the time.

**Is it OK to skip trades?**
Not just OK — it is measured. The journal counts skipped alerts and shows you what
they were worth. Skipping is only a mistake if the grade-A alerts you skipped keep
winning.

**What win rate do I need?**
At a 2R target: 33.3% to break even, 40%+ to have a real business (Part 2.2). Below
your break-even rate, no amount of discipline helps — change the strategy, not the
size.

**My win rate is 60% — am I a genius?**
Probably not yet: at 60% wins with a 2R target, look hard for a backtest artefact or
a lucky sample (Part 2.7 needs 100–200 trades for confidence).

**What if I lose 5 in a row?**
Expected, roughly once every 55 five-trade sequences at a 45% win rate (Part 2.6).
If your risk per trade is 0.5%, five losses is −2.5% and you carry on. If it is 3%,
it is −15% and you have a decision to make.

**Should I trade the news?**
No. The app flags high-impact releases per symbol, firms often ban news trading, and
your edge (if any) was not measured with a 40-pip slippage event in it.

**Do I need a VPS?**
Only if your strategy requires orders to be placed while you sleep — and the app
does not place orders. Alerts can reach you by phone notification and Telegram.

**Can I trust the app's backtests?**
Trust them more than most, because they are pessimistic by construction: one
position at a time, stop assumed first when a bar touches both, round-trip costs
charged per class. Trust them less than your own 100 live trades: that is the
standard the app itself applies.

**What is "positive expectancy after costs"?**
Average R per trade minus the round-trip cost expressed in R. It is the only
profitability test that matters, and it is what the Ranker requires before it will
recommend a setup (Part 2.4).

**Why does the app sometimes recommend nothing?**
Because nothing cleared the evidence gate — under 20 backtested trades, negative
expectancy after costs, or no backtest at all. That is a feature. The most expensive
habit in retail trading is needing to trade.

**How do I know if the app is helping?**
Compare three things monthly: expectancy in R from your journal, average slippage,
and the count of rule breaches. If expectancy is positive and slippage is small, it
is working — regardless of what the P/L did that month.

**Do I need to be at the screen all day?**
No. Set the alerts in the pre-session routine, then walk away. A phone buzzes; you
decide; you journal. That is the whole loop.

**What about time zones and the daily loss reset?**
Prop firms usually reset daily loss at a fixed hour in their time zone (FTMO:
00:00 CE(S)T), which is late evening in Lagos. Confirm the reset hour, convert it,
and write it in your notes — it silently decides many evaluations.

**Can I use this in Nigeria with local brokers?**
Yes — the app only needs price data (Deriv and Binance feeds are built in) and it
mirrors MT5 symbol names so your journal matches your platform. For prop firms,
most international firms accept Nigerian traders; check payout rails and KYC first
(Part 4.7).

**Does the app work offline / without a Binance or Deriv account?**
It uses public websocket feeds; the mapping table covers forex, metals, crypto and
synthetic indices. It does not need your broker login, and it should never be given
one.

**Is this gambling?**
Trading with no measured edge, no position sizing and no record is gambling with
extra steps. The entire content of this manual is the difference: an edge you can
measure, a size that cannot kill you, and a written record of both.

**What should I do in a losing month?**
Check whether the loss is inside the expected drawdown distribution for your win
rate and risk (Part 2.5). If yes, change nothing. If your drawdown exceeds the 90th
percentile, halve risk and audit the journal before continuing.

**When should I quit?**
When 300+ trades across at least two market conditions show no positive expectancy
after costs, and every rule was followed. That is a real answer to a real question —
and it is much better than quitting after 20 trades of noise.

**How much of my income should be trading capital?**
The risk pot holds money you can lose entirely. Prop fees come from a separate,
capped fee pot. Nothing comes from the life pot. Ever (Part 3.4).

**Do I pay tax on prop payouts?**
Almost certainly income where you live. Keep the journal CSV, payout statements and
fee receipts, and ask a local accountant — before the first payout.

**What is the single most important thing in this whole document?**
Risk per trade. Everything else is strategy; that one number decides whether you are
still trading in a year.

## 7.2 Rules of engagement (print this, sign it)

1. I risk a fixed fraction per trade: ____% (personal) / ____% (prop). It does not change mid-session.
2. My maximum is ___ trades per day, ___ losses per day, ___ losses per week.
3. My session is ____________ (one session), my class is ____________, my two strategies are ____________.
4. I trade only alerts that fire on a closed bar. No improvised entries.
5. Every stop is set before entry, and never moved away from price.
6. Every alert is answered in the journal, including skips.
7. I measure in R, not in money.
8. I run the weekly review every week, and back up the journal.
9. Size increases require 100 taken trades and positive expectancy after costs.
10. A prop fee requires all five preconditions in Part 4.6 and money I can lose three times.
11. Progress is judged on process first, money second.
12. If I break a rule, I stop, journal the breach, and shrink risk until I am clean again.

Signed: ____________________  Date: ____________  Next review: ____________

## 7.3 Glossary

| Term | Meaning |
|---|---|
| R | The money risked on one trade; everything is measured in multiples of it |
| Expectancy | Average R per trade, after costs |
| Positive expectancy after costs | The app's bar for recommending a setup |
| Slippage | Difference between your planned entry and your actual fill |
| Drawdown | Fall from an equity peak, in % or R |
| Static drawdown | A fixed maximum-loss line |
| EOD drawdown | A maximum-loss line recalculated at the end of each day |
| Trailing drawdown | A maximum-loss line that follows your peak upward |
| Consistency rule | Cap on how much of total profit may come from your best day |
| Evaluation / challenge | The paid test phase before a funded prop account |
| Funded account | The account a firm gives you after you pass (usually still simulated) |
| Profit split | Your share of the profit (70%–90% typically) |
| Forced risk | The minimum risk implied by your venue's minimum position size |
| ADX | Trend-strength indicator; the app's trend meter uses 20 and 25 as thresholds |
| ATR | Average true range; the app uses it for stop distance |
| Session | London / New York / Asian trading hours, DST-correct in the app |
| Compression | Quiet volatility inside a narrow range — often pre-breakout |
| Evidence gate | The Ranker's rule: ≥20 trades and positive expectancy after costs |
| Settle from candles | Journal action that replays bars through the backtest rules to score an alert |
| Kill switch | A pre-agreed rule that stops you trading for the day/week |

## 7.4 Appendix — the formulas behind every table

- Breakeven win rate at reward:risk n: `p = 1 / (1 + n)`
- Expectancy: `E = p × n − (1 − p)` for a full-stop loser and a target winner
- Sample size for 95% confidence: `n = (1.96 × σ / E)²`, σ = standard deviation of
  single-trade R (1.0–1.5R for a 2R strategy)
- Drawdown recovery: `gain needed = d / (1 − d)`
- Cost in R: `cost% of price ÷ stop distance as % of price`
- Position size: `(account × risk%) ÷ (stop distance × value per point)`
- Losses to breach a limit: `ceil(limit ÷ risk per trade)`
- Expected cost of a prop attempt: `fee ÷ true pass probability`

Every drawdown, streak and pass-probability table in this document was produced by
Monte Carlo simulation (20,000 paths per row) of a 2R strategy with a fully
independent outcome per trade, stops assumed hit first when a bar touches both, and
no compounding of risk (fixed fractional). You can reproduce it: for each path,
iterate trades, multiplying equity by `(1 + risk × 2)` on a win and `(1 − risk)` on a
loss, then record whether the path ever touched your drawdown limit before reaching
the target. Results are rounded; they are illustrative, not a forecast.

## 7.5 Sources

| Source | Used for | Dated |
|---|---|---|
| Broker risk disclosures (ESMA/FCA style), 49-broker collation | 74%–89% of retail accounts lose; average 71% | 2026 |
| SEBI study of individual F&O traders | 91% lost money | 2025 |
| Track360 prop-trading statistics | $850M revenue, ~12M challenge purchases, 5%–14% pass, ~7% ever paid, ~45% of funded get paid, 120–150 firms, 80–100 closures | July 2026 |
| QuantVPS prop statistics | Topstep 16.8% of 2025 Combines; Earn2Trade 8.89% | 2026 |
| FTMO Trading Objectives (ftmo.com) | 10% target, 3% daily loss, 10% EOD-trailing max loss, consistency 50%/30% (accounts after 12 Oct 2026), no time limit, from €89 | 2026 |
| Prop Firm Compared rules guide | Futures-family targets and drawdowns ($1,500/25K, $2,500/50K, $3,000/100K, $4,500/150K), EOD/trailing/static definitions, payout conditions | December 2026 |
| Trade press / industry studies | Most evaluations fail in week one on the daily-loss rule | 2026 |
| CFTC, NFA and SEC enforcement notices | Regulatory history: MyForexFunds ($310M alleged), MetaQuotes MT4/MT5 withdrawal for US-facing firms, NFA notice I-26-12 | 2023–2026 |
| BrokerAnalysis Nigeria prop-firm review | International firms accepting Nigerian traders; payout rails; FTMO leading shortlists | August 2026 |

Rules, fees and pass rates in this sector change constantly. **Verify every rule
with the firm itself before paying anything.** Figures here are attributed to the
sources above, not to the app.

## 7.6 The one-page version

1. You do not need a better strategy. You need a measured edge, survivable size, and patience.
2. Measure everything in R. Answer every alert, even the skips.
3. Risk 0.25%–0.5% per trade. Four trades a day at 1% is a 31% chance of breaching a 3% daily limit — daily.
4. Expect a 10% drawdown in about 40% of 100-trade runs at a 40% win rate. Plan for the 90th percentile.
5. You need 100–200 trades before you can believe your own edge. Twenty prove nothing.
6. Costs are a strategy filter: crypto spot on a 0.3% stop loses ~67% of R to fees.
7. Under $200, use venues that scale down (crypto derivatives, synthetics) — or stay in Playbook A.
8. A prop firm is the cheapest capital on earth for a trader with a proven edge, and the most expensive tuition for one without. Five preconditions before any fee.
9. Buy the rules, not the size. Prefer static/EOD drawdown, consistency ≤50%, news allowed, verified Nigerian payout rails.
10. Judge yourself on process first. The money is a by-product of a record you can trust.
