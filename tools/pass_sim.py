#!/usr/bin/env python3
"""pass_sim.py - Monte Carlo of a prop-firm evaluation for the Kash Moni Radar style.

Model (deliberately simple and stated openly):
  - one trade at a time is NOT assumed; we model a fixed number of trades per day
  - each trade risks r% of the STARTING balance (fixed fractional, no compounding)
  - a win pays R multiple of the risk, a loss costs exactly the risk (costs included in R)
  - static max drawdown from the starting balance (trailing is modelled separately below)
  - a daily loss limit is a hard bust; with T trades/day the worst day is T*r
  - the evaluation ends when the profit target is hit (pass) or a limit is breached (bust)
    or the trade budget runs out (timeout)

Reported per configuration:
  pass / bust / timeout, median trades and days to pass, expected cost per pass,
  and - for consistency-rule firms - what share of the passing paths keep the best day
  below 30% and 50% of total profit.
"""
import random

def simulate(p_win, R, risk, target, dd, daily_limit, trades_per_day, max_days,
             paths=200000, trailing=False, seed=7):
    rnd = random.Random(seed)
    risk = risk / 100.0
    target = target / 100.0
    dd = dd / 100.0
    dl = None if daily_limit is None else daily_limit / 100.0

    passed = bust = timeout = 0
    trades_to_pass = []
    days_to_pass = []
    ok30 = ok50 = 0          # passing paths that would also survive a best-day rule
    pass_profit = []

    for _ in range(paths):
        eq = 0.0             # profit/loss as a fraction of the starting balance
        peak = 0.0
        floor = -dd          # static floor; for trailing this moves up
        good = True
        days = 0
        trades = 0
        daily = []           # profit per day, for the best-day rule
        while days < max_days:
            days += 1
            day_pnl = 0.0
            for _t in range(trades_per_day):
                trades += 1
                if rnd.random() < p_win:
                    pnl = risk * R
                else:
                    pnl = -risk
                eq += pnl
                day_pnl += pnl
                peak = max(peak, eq)
                if trailing:
                    # EOD trailing that locks once it reaches the start balance
                    floor = min(0.0, peak - dd) if peak < dd else 0.0
                if eq <= floor:
                    bust += 1
                    good = False
                    break
                if dl is not None and day_pnl <= -dl:
                    bust += 1
                    good = False
                    break
                if eq >= target:
                    passed += 1
                    trades_to_pass.append(trades)
                    days_to_pass.append(days)
                    daily.append(day_pnl)
                    prof = eq
                    best = max(daily)
                    pass_profit.append(prof)
                    if best <= 0.30 * prof:
                        ok30 += 1
                    if best <= 0.50 * prof:
                        ok50 += 1
                    good = False
                    break
            if not good:
                break
            daily.append(day_pnl)
        else:
            timeout += 1

    med = lambda a: sorted(a)[len(a) // 2] if a else None
    return {
        "pass": passed / paths,
        "bust": bust / paths,
        "timeout": timeout / paths,
        "trades_to_pass": med(trades_to_pass),
        "days_to_pass": med(days_to_pass),
        "bestday30": (ok30 / passed) if passed else 0.0,
        "bestday50": (ok50 / passed) if passed else 0.0,
    }


CONFIGS = [
    # label,                 p_win, R,   risk, target, dd,  daily, tpd, max_days, trailing
    ("FTMO 2-Step Std 10k",  0.42, 2.0, 0.75, 10.0, 10.0, 5.0, 3, 40, False),
    ("FTMO 2-Step Std 10k (slow)", 0.42, 2.0, 0.50, 10.0, 10.0, 5.0, 3, 60, False),
    ("Alpha Pro 6% 50k",     0.42, 2.0, 0.75,  6.0,  6.0, 3.0, 3, 40, False),
    ("FundingPips 2-Step Pro 6/6", 0.42, 2.0, 0.75, 6.0, 8.0, 4.0, 3, 40, False),
    ("Blueberry Prime 8/6",  0.42, 2.0, 0.75,  8.0, 10.0, 4.0, 3, 40, False),
    ("FTMO 1-Step 10% (trail)", 0.42, 2.0, 0.75, 10.0, 10.0, 3.0, 3, 40, True),
    ("Maven 1-Step BNPL (no daily)", 0.42, 2.0, 0.75, 10.0, 10.0, None, 3, 40, False),
    ("RISKY: 1.0% x 5/day, FTMO 2-Step", 0.42, 2.0, 1.00, 10.0, 10.0, 5.0, 5, 40, False),
]

SENS = [(0.38, 2.0), (0.42, 2.0), (0.45, 2.0), (0.42, 1.5), (0.50, 1.5)]

if __name__ == "__main__":
    print("=" * 100)
    print("A. FIRM CONFIGS  (p_win=42%, R=2.0, risk fixed on starting balance)")
    print("=" * 100)
    hdr = f"{'config':34} {'pass%':>6} {'bust%':>6} {'time%':>6} {'medTrades':>9} {'medDays':>7} {'bestday<=30%':>12} {'bestday<=50%':>12}"
    print(hdr)
    for label, p, R, risk, tgt, dd, dl, tpd, md, tr in CONFIGS:
        s = simulate(p, R, risk, tgt, dd, dl, tpd, md, trailing=tr)
        print(f"{label:34} {s['pass']*100:6.1f} {s['bust']*100:6.1f} {s['timeout']*100:6.1f} "
              f"{str(s['trades_to_pass']):>9} {str(s['days_to_pass']):>7} "
              f"{s['bestday30']*100:11.1f}% {s['bestday50']*100:11.1f}%")

    print()
    print("=" * 100)
    print("B. EDGE SENSITIVITY  (FTMO 2-Step Standard, 0.75% risk, 3 trades/day)")
    print("=" * 100)
    print(f"{'p_win / R':18} {'expectancy R':>13} {'pass%':>6} {'bust%':>6} {'time%':>6} {'medTrades':>9}")
    for p, R in SENS:
        exp_r = p * R - (1 - p)
        s = simulate(p, R, 0.75, 10.0, 10.0, 5.0, 3, 40)
        print(f"{p:.2f} / {R:.1f}R{'':8} {exp_r:13.3f} {s['pass']*100:6.1f} {s['bust']*100:6.1f} "
              f"{s['timeout']*100:6.1f} {str(s['trades_to_pass']):>9}")

    print()
    print("=" * 100)
    print("C. WHY THE TRADE CAP MATTERS  (daily loss limit breach risk)")
    print("=" * 100)
    print("worst case day = trades_per_day x risk_per_trade")
    for risk in (0.5, 0.75, 1.0, 1.5):
        row = [f"risk {risk:.2f}%"]
        for tpd in (2, 3, 4, 5, 6):
            row.append(f"{tpd}/day={tpd*risk:.2f}%")
        print("  " + "  ".join(row))
    print("  -> any daily limit above the worst-case day cannot be breached at all.")
