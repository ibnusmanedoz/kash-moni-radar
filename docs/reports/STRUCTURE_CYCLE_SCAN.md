# Kash Moni Radar — structure-cycle scan: BOS/CHoCH → discount → 2× add → 2R

**Dec 12 2026 · 63,519 simulated cycles · 8 markets · 6 timeframes · 8 variants**
Source: `~/KashMoniProjects/_logs/edgescan/CycleScanTest.kt` (harness), raw tables `cycle_detail.txt`,
`cycle_pooled.txt`, `cycle_ab.txt`, `cycle_best.txt`, `cycle_retest.txt`.

---

## 1. The rule that was tested

Everything on **one chart**. You pick the timeframe and nothing is borrowed from a higher one:

1. **Bullish BOS/CHoCH** = a close above the last confirmed swing high (5-bar fractal).
2. **Entry 1** at the **0.618 discount** of that impulse leg.
3. **Entry 2** = **2× size** at the deeper level — the 0.79 fib, or the order block.
4. **Stop** = the protected low (the leg's origin) — the "trend flip".
5. **Target** = **2R from the current average**, so it drops after the add.
6. No new cycle until this one closes, and a fresh structure point must print first.

Worst-case same-bar rule: if one bar reaches the add level and the stop, the add filled first.

**Variants:** `single` · `add@0.79` · `add@OB` · `single/ride` (no target, hold to the flip) ·
`add/ride` · `retest` (buy the broken high instead of the 0.618) · `retest+add` · `retest/tight`
(retest entry, stop at the pullback low).

**Data.** BTC, ETH, SOL, XRP (Binance spot: 1 year of 5m, 2 years of 15m–4h, 2.7 years of 1d);
gold, silver, RB100, RB200 (Deriv: 278 days of 5m, 1 year of 15m–4h). Costs are the app's own
model per class (crypto 0.10%, metals 0.035%, synthetics 0.03% round trip), charged on every leg.

**Units.** `1R` = the money risk of leg 1 (entry 1 → the protected low, one unit).
`expR` is P&L in those units; `expRrisk` is the same P&L divided by the cycle's **full** money risk
at the stop (≈1.9× leg-1 risk once the add is on). **`expRrisk` is the honest one** — it charges the
add for the extra money it puts at risk, so both variants are compared at the same $ risk.

---

## 2. The answer: it loses on every chart

Best cell per class (risk-normalised, $5 risk per cycle, ≥25 cycles):

| class | chart | variant | n | win% | expRrisk | cycles/wk | $/wk |
|---|---|---|---|---|---|---|---|
| crypto | 1h | add@0.79 | 237 | 45.1 | **+0.171** | 0.6 | +0.5 |
| crypto | 4h | add@0.79 | 74 | 41.9 | **+0.173** | 0.1 | +0.1 |
| crypto | 4h | retest+add | 275 | 41.1 | +0.167 | 0.5 | +0.4 |
| crypto | 1h | retest+add | 870 | 41.3 | +0.104 | 2.0 | +1.1 |
| crypto | 30m | add@0.79 | 512 | 43.9 | +0.040 | 1.2 | +0.2 |
| metals | 30m | retest+add | 269 | 40.9 | +0.142 | 2.6 | +1.8 |
| metals | 15m | add@0.79 | 132 | 41.7 | +0.052 | 1.6 | +0.4 |
| synthetics | 30m | retest+add | 186 | 38.7 | −0.010 | 1.8 | −0.1 |
| synthetics | 5m | single | 337 | 27.0 | −1.176 | 4.2 | −25.0 |

**Every other cell is negative, and the positive ones are noise-level.** The whole rule family — with
the discount entry, with the order-block add, with the retest entry, on every timeframe from 5
minutes to daily — does not beat its own costs. The only cells that clear zero by more than noise are
**crypto on 1h/4h with the 2× add** (+0.17R per cycle ≈ $0.5/week per market at $5 risk) and
**metals 30m retest+add** (+0.14R, 269 cycles, 2 markets, 1 year — the kind of number that moves when
you change the sample).

---

## 3. Why — three measured reasons

### 3.1 The 0.618 entry almost never fills

Of every BOS/CHoCH the structure engine found, this is how many ever gave a 0.618 pullback within
200 bars (all markets in the class, `single` variant):

| class | chart | setups | filled | ran away | fill% |
|---|---|---|---|---|---|
| crypto | 5m | 60,673 | 1,626 | 58,363 | 3% |
| crypto | 1h | 10,047 | 236 | 9,664 | 2% |
| crypto | 4h | 3,352 | 74 | 3,250 | 2% |
| crypto | 1d | 555 | 11 | 538 | 2% |
| metals | 1h | 1,135 | 21 | 1,101 | 2% |
| synthetics | 15m | 11,949 | 77 | 11,712 | 1% |

**97–99% of the signals run away from you.** The rule as written is mostly a no-trade generator:
0.1–0.6 cycles per week per market on 1h/4h, and **2–3 cycles per market in 2.7 years on the daily**.

### 3.2 The spread costs more than the edge on fast charts

Cost of **one leg**, measured, in leg-1 R units (stop distance shrinks as the chart speeds up, so the
same spread eats more of the trade):

| class | 5m | 15m | 30m | 1h | 4h | 1d |
|---|---|---|---|---|---|---|
| crypto | 0.704 | 0.403 | 0.244 | 0.170 | 0.071 | 0.027 |
| metals | 0.305 | 0.164 | 0.107 | 0.091 | 0.032 | — |
| synthetics | 1.056 | 0.383 | 0.197 | 0.081 | 0.065 | — |

At 5m the spread alone is **0.7R (crypto) to 1.1R (synthetics) per trade** — the entire risk of the
position, every time you enter. Nothing survives that, and it is not specific to this rule: it is
why no structure system can be traded on 1m/3m/5m at these costs. On 1m and 3m (not simulated —
the data volume is pointless given the result) the cost scales roughly as 1/√tf: about **0.9R on 3m
and 1.6R on 1m for crypto**, i.e. more than the whole trade.

### 3.3 The geometry needs a win rate it doesn't get

Entry at the 0.618 with the stop at the origin means the stop is 0.382 of the leg away and the 2R
target sits **above the swing high you just broke** (H + 0.146 × leg). A 2:1 payoff needs
**33.3% + costs** — roughly 40–45% at 1h. The measured win rates are 30–45%, and after costs the
expectancy lands at zero minus the spread. The retest entry (buying the broken high) trades 3–4×
more often but at a *lower* win rate, because its stop is the full leg wide and its 2R target is two
legs away — more trades, same dead expectancy. The tight version (stop at the pullback low) dies of
cost: the stop is a fraction of a percent away, so the spread *is* the R.

---

## 4. What did work: the 2× add

Risk-normalised, the add does what it is supposed to. Lowering the target to 2R from the new average
lifts the win rate by 4–10 points, and that beats the extra risk it puts on:

| class | chart | single | add@0.79 | add@OB |
|---|---|---|---|---|
| crypto | 1h | +0.042 | **+0.171** | +0.065 |
| crypto | 4h | −0.088 | **+0.173** | −0.089 |
| crypto | 30m | −0.127 | **+0.040** | −0.118 |
| metals | 15m | −0.108 | **+0.052** | −0.056 |
| synthetics | 30m | −0.237 | **−0.156** | −0.113 |
| metals | 1h | −0.092 | −0.123 | — |

Of the 12 class/timeframe rows with a usable sample, the 0.79 add improves the risk-normalised
expectancy in **9** — including every crypto row from 15m to 4h. It is a real mechanic: **averaging in deeper, with the target
re-anchored to the new average, buys win rate faster than it buys risk.** It just cannot rescue a
system whose base edge is zero.

The **order-block add as literally specified** ("the block at the base of the leg") is worth nothing:
it sits on top of the stop, so it almost never fills before the stop does (riskX ≈ 1.05–1.10, i.e.
it is the single-entry version). The 0.79 fib is the version that actually fills.

---

## 5. Riding to the flip (no fixed target): worse

Holding until the protected low breaks, with no 2R target, is negative everywhere except one cell —
synthetics 15m/30m at +5 to +8R per cycle. That cell is **one market, one trend**: RB200 alone,
n = 47–48 cycles, 3–4 winning trades, average winner 285–857R. RB100 on the same chart is −0.78R.
It is an outlier, not a result, and I would not trade it. For everything else, a 2R target beats
holding: the wide structural stop means "hold to the flip" gives back most of every winner.

---

## 6. Verdict per timeframe

| chart | cost per leg (crypto/metals/syn) | best measured cell | usable? |
|---|---|---|---|
| 1m | ~1.6 / ~0.7 / ~2.4 R (est.) | not simulated | no — spread > trade |
| 3m | ~0.9 / ~0.4 / ~1.4 R (est.) | not simulated | no |
| 5m | 0.70 / 0.31 / 1.06 | −0.28R (crypto retest) | no |
| 15m | 0.40 / 0.16 / 0.38 | −0.15R (crypto add) | no |
| 30m | 0.24 / 0.11 / 0.20 | +0.04R (crypto add) | no |
| 1h | 0.17 / 0.09 / 0.08 | +0.17R (crypto add, 0.6 cyc/wk) | marginal |
| 4h | 0.07 / 0.03 / 0.07 | +0.17R (crypto add, 0.1 cyc/wk) | marginal, too few trades |
| 1d | 0.03 / — / — | 11 trades in 2.7 years | no — no sample |

The pattern is monotone and it is not about this rule: **the slower the chart, the smaller the cost
in R, and the only charts where any structure system has room to breathe are 1h and up.** 4h is
better on costs but the 0.618 entry starves it of trades.

---

## 7. What I would do with this

1. **Don't build this into Radar as an alert strategy.** As specified it would fire ~0.2 times a
   week per market and lose money on the ones it fires. It fails the evidence gate the app already
   has.
2. **Keep the one transferable piece: the add.** Averaging a second, larger unit into a deeper level
   and re-anchoring the target to the new average is a measured improvement per unit of risk. That is
   worth testing on the thing that *does* measure positive — the 4h Donchian basket (crypto dev
   +0.34R / holdout +0.21R, gold +0.48R, silver +0.64R) — as a pullback add on the runner, not as a
   new entry rule.
3. **If you want structure entries at all, the retest is the tradable one**, not the 0.618 discount:
   it fills 3–4× more often. Its problem is the stop placement (origin = a full leg wide), which is
   the same problem the Donchian basket already solves with a 1.5×ATR stop. That combination —
   retest entry, ATR stop, 2R target — is the next thing worth simulating.
4. **Stop looking below 1h.** Measured, not assumed: one leg at 5m costs 0.31R (metals) to 1.06R
   (synthetics) in spread alone.

---

## 8. Method and caveats

- Swings are 5-bar fractals, confirmed 2 bars late — everything is computed on closed bars only.
- The fill is the exact level (limit order), never better; a cycle that would need price to gap to
  the target on the entry bar is not credited.
- Ambiguous bars are resolved against the trade: add fills before the stop, stop fills before the
  target.
- A setup expires 200 bars after the break; a cycle is force-closed at 60 days (or 500 bars,
  whichever is longer) and counted separately (timeouts are 0–2% of cycles).
- R is defined by the structural stop, not by a fixed ATR multiple, so `expRrisk` is the only number
  that compares fairly across variants.
- The stop never trails. That is the rule you specified ("exit only on a flip") and it is what makes
  the R so wide; a trailing structural stop is a different, untested system.
- One market per class can dominate a pooled number when n is small — the per-market table
  (`cycle_detail.txt`) is there for that. Anything with n < 25 is not quoted above.
- This is a simulation of one mechanical reading of the idea. It is evidence that this version has no
  edge, not proof that structure trading cannot work.
