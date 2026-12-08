# Part 4 (continued) — Choosing a firm, surviving it, and what comes after

## 4.7 Firm selection: 16 questions, in order

Work down this list and write the answers down. Any "I don't know" is a reason to
wait, not a reason to trust the marketing page.

1. **Does it accept traders from Nigeria**, and with which documents for KYC? (Most
   international firms do; the ones that do not usually say so in the FAQ.)
2. **How do payouts reach you?** Local bank transfer, crypto, or mobile money.
   Confirm the payout rail *before* you pay a fee, and prefer firms with documented
   payouts to your region.
3. **What is the drawdown model — static, EOD, or trailing?** (Part 4.2.) Static or
   EOD, always, unless you are being paid to accept trailing.
4. **Is the max drawdown measured on balance or equity**, and does it include open
   positions?
5. **What is the daily loss limit, and at what hour does it reset** — in your local
   time (WAT)? A limit that resets at midnight CET is 11:00 pm in Lagos.
6. **Is there a consistency rule, and what percentage?** Under 40% is a hard
   constraint on your style; 50% is workable.
7. **Are news trades allowed in evaluation and in the funded phase?** Some firms
   restrict one and not the other.
8. **Are weekend holds allowed?**
9. **Minimum trading days, and is there a time limit on the evaluation?**
10. **What are the payout conditions** (winning days, minimum buffer, cap per
    request, waiting period between payouts)?
11. **Do the evaluation rules match the funded rules?** Differences between the two
    are a common source of shock.
12. **Is the fee refunded on first payout**, and what does a reset cost?
13. **How long has the firm been paying, and is there public payout evidence** —
    not affiliate review pages? (Remember: 40%–50% of the industry's new customers
    arrive via paid affiliates, at $40–$80 a sign-up. Assume every "top 10 prop
    firms" listicle is advertising until proved otherwise.)
14. **Has the firm ever been the subject of regulatory action?** The sector has
    real precedents: the CFTC's 2023 action against MyForexFunds alleged $310M in
    fees from ~135,000 customers; MetaQuotes withdrew MT4/MT5 access from prop
    firms serving US clients from February 2024; and enforcement continued through
    2026 (including NFA notice I-26-12 on prop-firm affiliate marketing and SEC
    actions over simulated-trading claims).
15. **What is the firm's platform and feed?** If the feed is unusual, your journal
    and the app's candles will disagree — keep one source of truth.
16. **What is the total cost of your plan**, including activation fees, data fees,
    reset fees and any add-on you would actually buy?

Two red lines: never pay a **reseller or a "naira prop" middleman** rather than the
firm itself, and never accept an offer whose worst case is more than the fee.

## 4.8 Prop risk management: the numbers that keep you inside the rules

The rules turn good habits into requirements. If you take one configuration from
this manual, take this one:

| Parameter | Setting | Why |
|---|---|---|
| Risk per trade | 0.25%–0.5% of account | at 0.25%, a 3% daily limit needs 12 losses to breach (Part 2.8) |
| Max trades per day | 2, ideally 1–2 | fewer trades = fewer chances to breach the daily limit |
| Daily stop | −1.5% or −2R, whichever comes first | you stop while still alive to try tomorrow |
| Daily target (for consistency) | +1.5% to +2R | flattens the daily distribution, protects payout eligibility |
| Weekly stop | −3% or −4R | a bad week is data, not a verdict |
| News | no new positions 15 minutes either side of high-impact releases for your symbol | the app's News screen flags these |
| Weekend | flat, if the firm requires it — and anyway | no gap risk you cannot manage |
| Slippage watch | record actual fill vs plan on every trade | under 0.1R average; above that, change instrument or session |
| Automation | none | most firms ban EAs/copy trading; do not find out the hard way |
| Account symmetry | run the same setup on a small personal account | keeps your instincts honest when the prop account is on the line |

## 4.9 A 30-trading-day evaluation plan

Designed for a 10%-target, 3% daily-limit, 10%-max-loss style challenge (i.e.
FTMO-shaped), at 0.4% risk per trade. Adjust the numbers to your firm's rules, keep
the structure.

| Phase | Days | Risk/trade | R target by end | Hard rules | Journal duty |
|---|---|---|---|---|---|
| Familiarisation | 1–5 | 0.25% | +1R to +3R | max 1 trade/day; no news trades | settle every alert from candles too |
| Build | 6–15 | 0.4% | +8R to +12R | max 2 trades/day; daily stop −1.5% | log slippage on every fill |
| Cover | 16–25 | 0.4% | +18R to +24R | same; skip days with no A-setup | count skipped alerts and their outcomes |
| Close | 26–30 | 0.3% | reach target | never add size to finish faster | full audit against the firm's rules |

Notes that matter more than the table:

- **The "close" phase is where evaluations die.** Traders who are 8R from target
  double their risk to get there. That is precisely the sequence Part 2.8 models as
  a 31%-a-day breach probability.
- **Days with no setup are part of the plan.** The Ranker refusing to recommend
  anything (because evidence is thin or expectancy is negative after costs) is your
  cue to close the laptop. A 30-day evaluation does not require 30 days of trading —
  and most firms require only a handful of trading days to pass.
- **If you breach a rule, stop trading immediately** and journal what happened. If
  the firm allows resets and your evidence says the plan works, a reset is a
  legitimate cost. If you breach twice on the same rule, the problem is the rule in
  your head, not in the firm's terms.

## 4.10 After you pass: keep it, then scale it

1. **Do not change your risk.** The most common post-pass failure is trading the
   "real" account like a lottery ticket. The rules did not change; your habits are
   the asset.
2. **Build a buffer first, withdraw second.** Aim for a buffer of one month's
   realistic profit above the starting balance before the first withdrawal. At 4% a
   month, that is a month of work — and it buys you the ability to have a losing
   month without losing the account.
3. **Respect the consistency clock.** Several firms reset total-profit (and thus
   best-day ratio) after a withdrawal. Read the payout page again after your first
   payout; the rules you learned in month one may not be the rules you are being
   judged on in month three.
4. **Keep the personal account running.** It is your control group, your sanity
   check, and your fallback if the firm changes its terms. Review both monthly in
   the same R-space.
5. **Scale with the firm's rules, not with your confidence.** If the firm offers
   account scaling, the path is almost always steady monthly profit — the same
   behaviour that keeps the account alive.
6. **Tax and records.** Keep the app's journal CSV export, your payout statements
   and your fee receipts. Prop income is income; ask a local accountant what that
   means where you live, before the first payout, not after.
