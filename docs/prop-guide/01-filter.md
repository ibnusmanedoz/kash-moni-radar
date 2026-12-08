# Part 1 — Why the field collapses

There are around 90 prop firms. Almost none of them can be traded with this app,
and the reasons are structural rather than a matter of taste. This part removes
them, so that Part 2 is a shortlist instead of a catalogue.

## 1.1 What the app can and cannot see

Kash Moni Radar watches five market classes, all through MT5-style symbol names:

| Class | Examples | Prop-firm availability |
|---|---|---|
| forex | EURUSD, GBPUSD, USDJPY, crosses | Universal — every CFD firm |
| metals | XAUUSD, XAGUSD | Universal |
| crypto_fut | BTCUSDT-style perps | Sometimes, as a CFD |
| crypto_spot | Binance spot pairs | Not offered by prop firms |
| synthetics | Deriv R_10, R_25, Boom/Crash | **Never** — Deriv-exclusive products |

What is *missing* is as important: **the app has no futures coverage.** It cannot
watch ES, NQ, GC or CL — the CME contracts that futures prop firms trade.

## 1.2 The three filters

**Filter 1 — futures firms are out.** Topstep, Apex, Lucid, Elite Trader Funding,
MyFundedFutures, FundedHero Futures, Tradeify, Bulenox and every other futures
evaluation is built on CME index and commodity contracts. The app cannot monitor
them, cannot mirror their tick values, and cannot alert on them. Separately, several
of those firms also restrict Nigeria (see Part 2.4). This single filter removes the
entire futures half of the industry — and with it the firms with the highest profit
splits.

**Filter 2 — synthetic indices do not exist at prop firms.** Deriv's synthetics are
proprietary products available only on Deriv accounts. Two of the app's fourteen
strategies trade them and nothing else, so they are unusable on any funded account.

**Filter 3 — news trading is a breach almost everywhere.** A news-straddle entry is
the one thing every risk desk agrees on banning. The windows differ (FTMO 2 minutes
on funded Standard and Instant, Blueberry 2 minutes either side, BrightFunded 5
minutes before and 5 after, FundingPips 5 minutes once funded) but the conclusion
does not: the `news-straddle` strategy stays on your own money.

## 1.3 Strategy legality, one by one

All fourteen, with the facts that decide whether they belong on an evaluation.
"Park" means legal but not worth the trade count, cost or rule exposure during an
evaluation.

| # | Strategy | Entry / trend | Target | Prop verdict |
|---|---|---|---|---|
| 1 | metals-trend (Gold/Silver Trend) | 15m / 1h-1d | 2R-3R | **Core** — gold is the best-fitting instrument in the app |
| 2 | vol-breakout (Volatility Breakout) | 5m / 1h | 2R-3R | **Core** — high R, but 5m entries; watch costs |
| 3 | breakout-adx (Breakout + ADX) | 15m / 1h | 2R | **Core** — clean, mechanical, one trade per break |
| 4 | ny-continuation | 5m-15m / 4h | 2R | **Core** — session-filtered, fits funded hours |
| 5 | pullback-ema | 5m-15m / 1h-4h | 1.5R-2R | **Core** — use the 15m entry version |
| 6 | fvg-retrace (FVG Retracement) | 5m-15m / 1h-4h | 1.5R-2R | Use — good R, needs patience |
| 7 | vwap-reclaim | 5m / 1h | 1.5R-2R | Use — intraday only, closes flat |
| 8 | london-breakout | 5m / 1h | 1.5x range height | Use with care — some firms prohibit "gap trading" wording |
| 9 | asian-fade | 15m / 1h | opposite edge | Park — thin session, range targets are small in R |
| 10 | range-mean-revert | 5m-15m / 1h | band mid | Park — small R, fights the trend filter |
| 11 | stoch-trend-scalp | 1m-5m / 15m | 1R-1.5R | Park — lowest R in the catalogue, maximum rule exposure |
| 12 | r-range-scalp | 1m / 15m | 0.75R-1R | **Unusable** — synthetics only, and sub-1R targets |
| 13 | synth-momentum | 1m-5m / 15m-1h | 1.5R | **Unusable** — synthetics only |
| 14 | news-straddle | 1m-5m / 1h | 2R | **Unusable** — prohibited by every firm reviewed |

Eleven of fourteen are legal. Three are not. The four "core" picks all target 2R or
better, which is where the maths in Part 3 works.

## 1.4 The three rule types that actually breach app-style traders

A prop evaluation is not hard because of the profit target. It is hard because the
app generates *several alerts a day* and every one of them is a chance to break a
rule you have not read.

### (a) Daily loss limit x trades per day

The worst day is not a probability, it is arithmetic: `trades per day x risk per
trade`. If that number is below the firm's daily loss limit, **the daily rule cannot
be breached at all**, no matter how bad the day is.

| Risk per trade | 2/day | 3/day | 4/day | 5/day | 6/day |
|---|---|---|---|---|---|
| 0.50% | 1.00% | 1.50% | 2.00% | 2.50% | 3.00% |
| 0.75% | 1.50% | **2.25%** | 3.00% | 3.75% | 4.50% |
| 1.00% | 2.00% | 3.00% | 4.00% | 5.00% | 6.00% |
| 1.50% | 3.00% | 4.50% | 6.00% | 7.50% | 9.00% |

Read the 0.75% row: at three trades a day the worst possible day is **2.25%**, which
is inside a 3% limit, inside FTMO's 5%, inside Blueberry's 4%. At four trades a day
it is exactly 3.00% — dead on the limit, with slippage on top. **The cap of three
trades a day is not caution, it is the difference between a rule you can break and
one you cannot.**

### (b) Consistency (best-day) rules

A consistency rule says no single day may produce more than X% of your total profit
— 20%, 30%, 35% or 50% depending on the firm and program. It exists to stop
gamblers, but it punishes any style that fires two or three correlated alerts on the
same day and wins them together, which is exactly what a scan-driven alert app does.

Part 3.5 quantifies it: at 0.75% risk per trade, only 23% of simulated *passing*
paths would also satisfy a 30% best-day rule. At 0.5% risk, 100% do. If your firm
has a consistency rule, **halve your risk** — not because of drawdown, but because
of the shape of your equity curve.

Firms reviewed here without a consistency rule on the relevant program: FTMO
2-Step, FundingPips 2-Step Pro and Flex, Blueberry Funded (every program), Maven
Standard 2-Step and Omo. FTMO 1-Step (50%), FTMO Instant (30%), FundingPips Zero
(15%) and 2-Step Standard on-demand (35%), Maven Instant and funded 1-Step BNPL
(20%) all have one.

### (c) Per-trade, per-asset and duration limits

These are the quiet ones, and they are firm-specific:

| Firm | Limit | What it means for the app |
|---|---|---|
| Alpha Capital | Max risk per asset: 3% up to $25k, 2% from $50k (Qualified accounts) | Two alerts on the same symbol, or a re-entry within 10 minutes, chain together into one exposure |
| Alpha Capital | Average trade duration over 2 minutes; at least 50% of profit from trades longer than 2 minutes | The 1m/5m scalps are the danger; 15m entries are comfortable |
| Blueberry Funded | Max 1.5% risk per trade idea; 4 open positions per pair, 7 total | Never stack one symbol; the app's default sizing already complies |
| Maven | Minimum hold 1 minute (150 seconds on some programs); no gap trading; IP must stay in one region; 30 days dormant breaches the account | Do not run the app from a VPN that hops countries; do not let the account sit idle |
| FundingPips | Risk-per-idea caps on Zero and 2-Step Flex | Check the cap before choosing the program, not the firm |
| FTMO | One trade every 30 days minimum | Dormancy is a rule, not a suggestion |

## 1.5 What the app gives you, and what it does not

Already built in, and directly useful here:

- **News pause** — respects the blackout window for you, per market.
- **Session filter** — London and New York only, which is where funded accounts are
  allowed to be interesting.
- **Plan levels on every alert** — entry, stop, target, size from balance and risk%.
- **Journal ("I took it")** — the evidence record that decides whether you buy an
  evaluation at all, and the CSV you export for review.
- **Evidence gate in the Ranker** — no recommendation under 20 trades or negative
  expectancy after costs.
- **Telegram copies** — so you can watch alerts without holding the phone.

Not built in, and therefore your job:

- No trades-per-day cap and no hard stop after N losses.
- No one-position-per-symbol lock, so the app will happily show you two alerts on
  gold in opposite directions.
- No per-asset exposure total, which is what Alpha Capital's rule measures.

Those three gaps are why Part 4 exists as a written protocol rather than a settings
screen.
