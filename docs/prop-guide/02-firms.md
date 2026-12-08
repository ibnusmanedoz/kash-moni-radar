# Part 2 — The shortlist

## 2.1 How this list was built

Five criteria, in order of how much damage they do when they are wrong:

1. **MT5 (or an MT5-equivalent symbol set)** — the app mirrors MT5 names, digits and
   pip conventions. A firm whose only platform is a proprietary web terminal means
   manual re-entry of every level.
2. **Static drawdown** on the program you actually buy — trailing drawdown turns a
   normal pullback into a breach.
3. **No consistency rule**, or the willingness to halve risk to satisfy one.
4. **A news blackout narrow enough to respect with the app's news pause** (2-10
   minutes), not a blanket ban.
5. **Minimum hold time of 1-2 minutes or less**, so that a fast stop-out is not a
   rule breach.

For context on how much of the market survives that: of the 40 forex firms in the
rules reference used here (updated 7 December 2026), 35 have at least one program
with no consistency rule, 22 allow news trading with no blackout, 39 allow weekend
holding on some program and 35 allow expert advisors. The criteria are not exotic —
they are just rarely satisfied *together* on the program that is also cheap and
offers MT5.

## 2.2 The four picks

### Pick 1 — FTMO, 2-Step Standard (the default)

| Item | Detail |
|---|---|
| Targets | 10% then 5% |
| Max loss | 10% static |
| Daily loss | 5% |
| Minimum days | 4 trading days per phase |
| Consistency | **None on the 2-Step** (50% on 1-Step, 30% on Instant) |
| News | Allowed during the challenge; 2-minute window once funded on Standard |
| Other rules | Scalping, hedging and martingale allowed; EAs allowed up to 2,000 server requests/day |
| Platforms | MT4, MT5, cTrader, DXtrade, TradingView |
| Sizes / split | $5,000-$200,000, scaling to $2M; 80% (90% after scaling) |
| Payouts | Every 14 days; the fee is refunded with the first reward |
| Why it fits | The oldest firm in the market (founded 2015, Prague), static drawdown, no consistency rule, and a 5% daily limit that a 3-trade day cannot reach |

FTMO's weakness for this app is only the funded-stage news window — 2 minutes either
side of a high-impact release. With the app's news pause enabled that is a
non-event; without it, it is the most common way a funded account dies.

### Pick 2 — FundingPips, 2-Step Pro (the cheapest attempt)

| Item | Detail |
|---|---|
| Targets | 6% then 6% |
| Daily loss | 3%-4% depending on the tier |
| Consistency | None on Pro and Flex (15% on Zero, 35% on 2-Step Standard on-demand) |
| News | Allowed in the evaluation; 5-minute window once funded (10 on Zero) |
| Other rules | Scalping and martingale allowed; hedging, tick scalping, HFT, gap trading and arbitrage not allowed |
| Platforms | MT5, cTrader, Match Trader |
| Entry | Around $23-$99 depending on size and discount |
| Payouts | Daily on 1-Step Labs and both Lite programs, weekly on 2-Step Pro |
| Why it fits | Lowest fee per attempt for a 6% target, MT5, and a firm with tens of thousands of public reviews (founded November 2022, UAE) |

At a 3% daily limit, respect the three-trade cap strictly: 3 x 0.75% = 2.25% is
inside it, but 4 x 0.75% = 3.00% is exactly the limit.

### Pick 3 — Blueberry Funded, Prime 2-Step (the most rule-friendly)

| Item | Detail |
|---|---|
| Targets | 8% then 6% |
| Max loss | 10% static on the evaluation |
| Daily loss | 4% |
| Consistency | **None on any program** |
| News | No opening or closing trades within 2 minutes either side of high-impact news; trades opened more than 6 hours earlier with a stop-loss hit are allowed |
| Other rules | Max 1.5% risk per trade idea on funded accounts; max 4 open positions per pair and 7 in total; no excessive scalping, no one-sided bets |
| Platforms | MT5 and TradeLocker |
| Sizes / split | $1,250-$200,000 (allocation to $400k); 80% |
| Payouts | Every 14 days from $100, after 3-5 trading days of 0.5% profit |
| Why it fits | Broker-backed by Blueberry Markets, static evaluations, no consistency rule anywhere in the line-up, and a news window narrow enough to ignore with the pause on |

The two things to watch: it is a young firm (founded August 2024), and the
1.5%-per-trade-idea cap means the app must never be allowed to stack one symbol.

### Pick 4 — Alpha Capital, Alpha Pro 6% (good rules, two awkward constraints)

| Item | Detail |
|---|---|
| Targets | 6% then 6% |
| Max loss | 6% static (Alpha Pro tiers go to 8% and 10%) |
| Daily loss | 3%-5% depending on the tier |
| Minimum days | 3 trading days per phase |
| Consistency | None on the standard 2-step structure |
| News | Restricted on some plans — check the plan, not the firm |
| Other rules | **Average trade duration over 2 minutes** with at least 50% of profit from trades longer than 2 minutes; **max risk per asset** 3% up to $25k, 2% from $50k, measured as open drawdown per instrument and chaining same-direction trades within 10 minutes |
| Platforms | MT5, cTrader, DXtrade, TradeLocker |
| Split | 80% standard, 90% with the add-on or on Alpha Direct |
| Why it fits | UK-registered (company number 13719951), available in 202 countries, static drawdown on Alpha Pro, and the cheapest of the 6%-target structures |

Alpha Capital is the clearest example of a firm whose rules reward a *different*
app than the one you have: the 2-minute average duration rule and the per-asset
exposure cap both assume a discretionary trader watching one instrument. A
14-strategy alert app pointed at four instruments can break both without noticing.
If you pick Alpha, run one strategy per symbol and keep a minimum hold of five
minutes as a personal rule.

## 2.3 Side by side

| | FTMO 2-Step Std | FundingPips 2-Step Pro | Blueberry Prime 2-Step | Alpha Pro 6% |
|---|---|---|---|---|
| Targets | 10% / 5% | 6% / 6% | 8% / 6% | 6% / 6% |
| Max loss | 10% static | 8% static | 10% static | 6% static |
| Daily loss | 5% | 3%-4% | 4% | 3% |
| Min days | 4 per phase | none | 3-5 total | 3 per phase |
| Consistency | none | none | none | none |
| News (funded) | 2 min | 5 min | 2 min | some plans |
| Min hold | none stated | none stated | none stated | 2 min average |
| Platform | MT5 + 4 more | MT5 + 2 more | MT5 + TradeLocker | MT5 + 3 more |
| Split | 80% (90% scaled) | 60%-100% by cycle | 80% | 80% (90% add-on) |
| Payout cycle | 14 days | weekly (daily on some) | 14 days | on request |
| Firm age | 2015 | 2022 | 2024 | 2021 |
| **App fit** | **A** | **A-** | **A-** | **B+** |

Two more firms worth knowing about, without being picks:

- **Maven Trading — 1-Step BNPL.** 10% static max loss with **no daily loss limit at
  all**, and a $5 upfront fee with the balance deferred until you pass. The catch is
  on the payout side: withdrawals are capped at $10,000 per 30-day cycle across all
  your accounts, the balance resets to its starting figure after each payout so
  capital never compounds, and past $5,000 in payouts a 50% best-day rule plus an
  analyst interview apply. Good rule set, poor economics.
- **BrightFunded.** No consistency rule, but a strict prohibited-strategy list and a
  funded-stage news window of 5 minutes before to 5 minutes after, with the profit
  on a trade taken inside the window deducted as a soft breach.

**Explicitly not recommended for this app:** FundedNext (expert advisors not
permitted under any circumstances, and nothing the other four do not offer better)
and every futures firm in the market, for the reasons in Part 1.2.

## 2.4 Can you actually buy it from Nigeria?

Eligibility is the first question, not the last, because the firms with the biggest
advertised splits are often the ones that exclude African traders. Among firms that
publish restricted-country lists, 16 of 23 accept Nigerian traders; several futures
firms explicitly do not (Topstep, Apex, Lucid Trading, MyFundedFutures, Earn2Trade,
Futureify, BluSky and Phidias all restrict Nigeria) — another reason the futures
half of the market is irrelevant here.

For the forex firms in this shortlist: **FTMO, FundingPips, The5ers, Funded Trading
Plus and Next Level Funded** are the ones that accept Nigerian traders on their
published lists (checked December 2026). FTMO and FundingPips, the two picks above,
are both in that group. Blueberry Funded and Alpha Capital publish very broad
country coverage (Alpha Capital's checkout accepts 202 countries and territories) —
confirm your country in the signup dropdown before paying, because lists change
without notice.

Two practical notes:

- **Payouts** arrive in USD, usually by crypto, Rise/Riseworks or international bank
  transfer, and crypto is normally the cheapest route to local currency.
- **The legal position is a grey zone, not an approval.** Nigeria's SEC has issued
  circulars on unregulated FX platforms and the ISA 2025 changed the perimeter for
  investment services. Nothing in this document is legal or tax advice; the point is
  only that "the firm accepts my country" and "this is regulated where I live" are
  two different questions.

## 2.5 The 16-point verification checklist

Run this against the firm's own pages on the day you pay — not against a review, and
not against this document.

| # | Question | Why it matters |
|---|---|---|
| 1 | Is MT5 available in my country, for this account size? | Some firms exclude MT5 in the US only, others by plan |
| 2 | Is the max-loss static, end-of-day trailing, or intraday trailing? | Trailing turns normal pullbacks into breaches |
| 3 | Is there a daily loss limit, and does it count equity or balance? | Equity-based limits catch open positions |
| 4 | Is there a consistency / best-day rule on *this* program? | Determines whether you trade 0.5% or 0.75% risk |
| 5 | What is the funded-stage news window, in minutes? | Determines whether the app's news pause is enough |
| 6 | Is there a minimum hold time or an average-duration rule? | Kills 1m/5m strategies if it is above ~2 minutes |
| 7 | Is there a per-trade or per-asset risk cap? | Determines whether you can stack one symbol |
| 8 | Are there position-count limits per pair or in total? | Same |
| 9 | Is hedging prohibited across *your own* accounts? | Matters if you ever run two accounts |
| 10 | Are EAs allowed? Is copy trading between your own accounts allowed? | Not needed for this app, but a signal of rule strictness |
| 11 | Minimum trading days per phase | Determines how fast you can finish |
| 12 | Time limit on the evaluation | Prefer none |
| 13 | Is the fee refunded with the first payout? | Changes the true cost by 100% |
| 14 | Activation fee, reset fee, and payout minimum | The real cost of an attempt |
| 15 | Payout cap per cycle, and does the balance reset after a payout? | Maven's cap and reset are the cautionary example |
| 16 | IP / VPN / dormancy rules | A hopping VPN or 30 idle days can breach an account |

## 2.6 What an attempt actually costs

Listed entry prices for a $100,000 account, December 2026, before discount codes:

| Firm | Entry | Program | Split |
|---|---|---|---|
| Next Level Funded | $87.30 | 100k route | 100% |
| FundingPips | $99.00 | $100k, 85% split, daily payouts | 85% |
| The5ers | $134.10 | 100k | 80% |
| FTMO | $463.00 | $100k, 90% split, 14-day payouts | 90% |
| Funded Trading Plus | $439.20 | 100k | up to 90% |

Combine that with the pass rates in Part 3 and you get the only number that matters:
**cost per funded account = fee / pass rate**, multiplied by how many attempts you
realistically need. At a 92% pass rate (Part 3.2) a $99 FundingPips attempt costs
about $108 per funded account. At the industry's actual pass rate of 5%-14%, the
same $99 attempt costs $700-$2,000 per funded account — and that gap is not the
firm's fault, it is the difference between having a measured edge and hoping.
