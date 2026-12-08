# Part 1 — The reality check

## 1.1 The numbers nobody puts on a landing page

| What | Number | Source |
|---|---|---|
| Retail CFD/forex accounts that lose money | 74%–89%; average 71% across 49 brokers (range 51%–81%) | ESMA/FCA-style mandatory disclosures, collated 2026 |
| Indian individual F&O traders who lost money | 91% | SEBI study, 2025 |
| Prop evaluations that end in a funded account | 5%–14% (12.3% across tracked programs; Topstep 16.8% of 2025 Combines; Earn2Trade 8.89%) | industry data, 2026 |
| Prop challenge buyers who ever receive a payout | about 7% | industry disclosures, 2025–2026 |
| Funded traders who get at least one payout | about 45% | industry disclosures, 2025 |
| Average challenge fee | about $250 | industry estimate, 2026 |
| Firms that shut down between Feb 2024 and late 2025 | 80–100 | trade-press reporting |
| Where most evaluations die | the first week, by breaching the daily loss limit — not by missing the profit target | industry studies, 2026 |

Read that last row twice. It is the most useful line in this document. The people
who fail prop evaluations mostly do not fail because the target was too far. They
fail because they risked too much per trade, took too many trades in one day, and
tripped a daily loss limit inside five sessions.

## 1.2 Why the majority lose — and what the app does about each cause

| Cause | What it looks like | Kash Moni Radar's countermeasure |
|---|---|---|
| Over-sizing | one bad trade undoes twenty good ones | **Plan tool**: position size from balance + risk %, stop from swing/ATR, "already ran" chase check |
| No measurement | "I think I'm doing OK" | **Journal**: every alert, taken or skipped, plus R, slippage, outcome, CSV export |
| Costs ignored | scalping an instrument whose spread is half your stop | **Backtester/Ranker charge round-trip costs per market class**; net-of-cost expectancy is the only number ranked |
| Overtrading | 40 alerts a day, none reviewed | **Two-step alerts**, **Strategy Watch** and the evidence gate bias the app towards fewer, better setups — it is designed to go quiet |
| Trading the wrong hour | London breakout attempted at 02:00 UTC | **Session engine** (London/NY/Asian, DST-correct) filters setups, per strategy |
| Chasing | entering after the move already happened | Plan tool marks the setup as "already ran" instead of inviting you in |
| News gambling | stop taken out by a spike you did not know about | **News screen** (ForexFactory calendar, high-impact filter, per-symbol relevance) and the news pause |
| Survivorship fantasy | copying a Telegram "VIP" who screenshots wins | The app has **no signal feed and no social features**. There is nobody to copy. |

## 1.3 The app's own gate is the gate you should copy

The Ranker — the thing that decides what appears at the top of **Decide** — refuses
to *recommend* a setup unless the backtest has **at least 20 trades** and a
**positive expectancy after costs**. Below that it labels the setup thin,
negative, or unknown, and prints the reason. A screen full of "ranked but not
recommended" is not a bug. It is the tool telling you the truth about a quiet,
unhelpful market.

Now do the same to yourself:

| Your milestone | Gate |
|---|---|
| Start logging | 25 logged alerts (any result) |
| Form a first suspicion | 50 logged alerts, one market class, one session |
| Real money at 0.25%–0.5% risk | 50 **taken** trades with measured fills |
| Increase size, or buy a prop evaluation | 100+ taken trades, positive expectancy after costs, avg slippage under 0.1R |
| Consider this an income | 300+ taken trades across at least two market conditions (trend + range) |

Most people who blow an account broke a gate, not a strategy.

## 1.4 What "making money" actually requires

Profit is not a feeling or a strategy. It is an equation with four inputs:

```
Money made = Expectancy per trade (R) × Risk per trade (% of account)
             × Number of trades × Account size
```

Every one of those four is real, and three of them are under your control.

- **Expectancy** is the only one that is genuinely hard. It is your edge. It takes
  a *true* win rate that beats the breakeven win rate for your reward:risk.
- **Risk per trade** is a dial you set and never move. It decides whether you
  survive the losing streak that statistics guarantees you will meet.
- **Number of trades** is quality × patience. More trades with a smaller edge is
  not progress; it is more chances to pay costs.
- **Account size** is the only lever that needs outside money — which is exactly
  what a prop firm sells, and why Part 4 matters.

Part 2 is the arithmetic of those four inputs. Nothing in retail trading matters
more, and nothing is explained less often.

## 1.5 Two definitions of success (use both, in this order)

**Process success** — did you follow your rules today? Did every alert get
journaled? Was risk per trade inside your band? Was the day's loss under your cap?
This is fully under your control and can be 100% achieved from today.

**Money success** — did the account grow this month? This is partly chance. With a
real edge, a *negative* month is completely normal (see Part 2.5: at a 40% win
rate, a 10% drawdown happens in about 42% of 100-trade runs).

Judge yourself on the first. Let the second be a by-product. Traders who invert
that order are the 71%.
