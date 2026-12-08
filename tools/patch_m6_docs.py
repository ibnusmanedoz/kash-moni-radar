"""Docs patch for M6 (journaling) + S5 (scan scope and cap), v1.9.0."""
from patch import patch

G = "docs/GUIDE.md"
F = "docs/FAQ.md"
R = "README.md"

# ---------------------------------------------------------------- GUIDE: version + Journal screen
patch(G, "Version 1.8.0 (build 10) · December 2026 · Android · alerts only",
      "Version 1.9.0 (build 11) · December 2026 · Android · alerts only")

patch(G, """### 3.5 Journal

Every fired alert is recorded: time, symbol, timeframe, price, direction, grade, and the detail of
which conditions held and which did not. The journal is what makes the app honest later — you can see
what actually fired, not what you remember firing.""",
"""### 3.5 Journal

Every fired alert is recorded: time, symbol, timeframe, price, direction, grade, and the detail of
which conditions held and which did not — and since 1.9.0 you answer each one: *I took it* or
*Skipped it*, with the result in R. The header turns those answers into a record (closed trades, win
%, R per trade, streak), broken down by grade and by market. Section 16 covers it properly.""")

patch(G, """| **Markets** | Default market scope and the extra instruments you have added. |""",
      """| **Markets** | Default market scope and the extra instruments you have added. |
| **Scan** | Most markets one sweep may run over (10–100, default 40) and the manual scan list. |""")

# ---------------------------------------------------------------- GUIDE: scan section
patch(G, """1. **What to scan** — pick the strategy, then the scope: the market classes you care about, filtered
   to the ones the strategy is legal on, capped at 40 markets per run.""",
"""1. **What to scan** — pick the strategy, then where to look. Four scopes:
   - **My alerts** (default) — the markets your enabled alerts watch. Your own watchlist, built by
     using the app rather than by maintaining a second list.
   - **By session** — only the markets actually open in the session you pick (Asian, London, New
     York, Late). Forex and metals only trade London and New York; crypto and synthetics run around
     the clock. Tokyo hours are not offered, because no strategy here is built for them.
   - **Manual list** — a list you keep yourself (Settings › Scan, or *Pick markets* on the screen).
     The sweep always runs in market order whatever order you picked, so two runs compare fairly.
   - **Market class** — one class at a time: metals, forex, crypto spot, crypto perps, synthetics.
   The list is filtered to the classes the strategy is legal on and capped at **40 markets per run by
   default** — the cap is yours to move between 10 and 100 in Settings › Scan.""")

# ---------------------------------------------------------------- GUIDE: new §16, old §16 -> §17
patch(G, "## 16. What is not built yet\n\nKept honest on purpose:\n\n- **\"I took it\" journaling** — the journal records every fired alert today. Marking whether you took\n  the trade, and how it ended, is the next milestone, not a current feature.\n- No order execution, no broker or exchange keys — and that will not change.",
"""## 16. Journaling — what you did about each alert

The journal used to be a fire log. Since 1.9.0 it is a record of your decisions, which is the only
version of it that can teach you anything.

**Where:** the Journal tab in the bottom bar (the badge on it counts alerts waiting for an answer).

1. **Answer every alert.** Each fired alert asks one question — did you take it? *I took it* or
   *Skipped it*, one tap each. An unanswered alert stays at the top under **Needs an answer**, oldest
   first, and is counted in the header as **unanswered**, so it cannot quietly disappear.
2. **Record the result in R.** 1R is what you risked on the trade. Quick buttons cover the usual
   outcomes (−1R stopped, BE, +0.5R, +1R, +1.5R, +2R, +3R), there is a field for anything else
   (+2.35R), and *still open* keeps a running trade counted but unjudged.
3. **Read your record.** The header counts taken, skipped, unanswered, closed trades, win % on closed
   trades, R per trade, total R, best, worst and your current streak.
4. **Break it down.** *What your answers say* lists each grade (A/B/C) with fired / taken / win % / R
   per trade, and your busiest markets with their totals. That is how you find out whether the grade A
   alerts actually deserved their grade.
5. **Export it.** Settings › Tools › Backup › Export journal CSV now carries `taken`, `outcome_r`,
   `note` and `result_at` as well as the fire details, so you can do your own arithmetic.

Two rules the app refuses to break:

- **No invented win rates.** A win rate is only ever shown over *closed* trades you actually took.
  Ten unanswered alerts are not a 0 % record and not a 100 % one — they are a blank.
- **"Too few trades."** Below 20 closed trades the header says so out loud. It is the same bar the
  strategy ranker applies before it calls a strategy validated.

Clearing the journal deletes the fire log and your answers; your alerts and watches stay.

---

## 17. What is not built yet

Kept honest on purpose:

- **Results are typed in by you.** Radar never watches a trade you took and never guesses how it
  ended: it has no order or position data, and it is not going to invent any. A trade you took with no
  recorded result stays counted as *still open*.
- No order execution, no broker or exchange keys — and that will not change.
- No attachments (screenshots or chart images) on journal entries.
- No automatic result tracking from a broker statement or CSV import.""")

# ---------------------------------------------------------------- FAQ: version
patch(F, """Version 1.8.0 · December 2026. Answers are grouped by the kind of question, and every answer is about
the app as shipped — nothing here describes a feature that is still on the roadmap.""",
"""Version 1.9.0 · December 2026. Answers are grouped by the kind of question, and every answer is about
the app as shipped — nothing here describes a feature that is still on the roadmap.""")

patch(F, "Settings › About › Version. The guide in this document describes 1.8.0.",
      "Settings › About › Version. The guide in this document describes 1.9.0.")

# ---------------------------------------------------------------- FAQ: scan scope + cap
patch(F, """**How many markets does one scan cover?**
Up to 40, filtered to the market classes where the strategy is legal. Markets that could not be read
are listed with the reason.""",
"""**How do I choose which markets a scan runs over?**
Four scopes, chosen on the screen: **My alerts** (the markets your enabled alerts watch — your own
watchlist), **By session** (only markets open in the session you pick), **Manual list** (a list you
keep yourself), and **Market class** (one class at a time).

**What is the "My alerts" scope built from?**
The symbols your *enabled* alerts watch. Nothing else — no hidden default list. Create an alert on a
market and it joins the watchlist; turn the alert off and it leaves.

**What does "By session" actually filter?**
It keeps the market classes that trade in the session you chose. Forex and metals only trade London
and New York; crypto spot, crypto perps and synthetics run around the clock, so they are in every
session. The screen also tells you which session is open right now. Tokyo hours are not offered
because no strategy in the catalogue is built for them.

**Can I choose the markets myself?**
Yes — the **Manual list** scope. Pick them with *Pick markets* (or in Settings › Scan), and the list
is remembered for next time.

**How many markets does one scan cover?**
Up to your cap: **40 by default, adjustable between 10 and 100 in Settings › Scan**, and filtered to
the market classes where the strategy is legal. Markets that could not be read are listed with the
reason.

**Why would I lower the cap?**
Because every market is one request, one after another. A cold sweep of 60 takes roughly half as long
again as 40. Raising it is fine on a good connection; lowering it is how you keep a scan quick on
mobile data.

**My scan found nothing with "My alerts".**
That scope is empty when you have no enabled alerts. Create one, or switch to Market class or Manual
list.""")

# ---------------------------------------------------------------- FAQ: journaling
patch(F, """**What is in the Journal?**
Every fired alert: time, symbol, timeframe, price, direction, grade, and which conditions held and
which did not. It is your record of what actually fired.

**Does the Journal track whether I took the trade?**
Not yet. Marking \"I took it\" and the outcome is the next milestone. Today the journal is a fire log.""",
"""**What is in the Journal?**
Every fired alert — time, symbol, timeframe, price, direction, grade, and which conditions held and
which did not — plus, since 1.9.0, what you did about it: taken, skipped, or still unanswered, with
the result in R if you recorded one.

**Does the Journal track whether I took the trade?**
Yes. Each fired alert asks *I took it* or *Skipped it*, and you can add the result in R. It is one tap
per alert and it is reversible.

**How do I record the result of a trade I took?**
Tap **I took it** on the alert, then pick a quick result (−1R stopped, BE, +0.5R, +1R, +1.5R, +2R,
+3R), type your own (+2.35), or choose *still open* if the trade is running. Add a note if you want to
remember why you took it.

**What does R mean here?**
R is your risk on that trade. A trade that made twice what you risked is +2R; a trade stopped out is
−1R. It is used instead of money because it compares a gold trade with a crypto trade honestly, and
because your account size is not the interesting part.

**What does "unanswered" mean in the header?**
Alerts that fired and that you never answered. They are counted on purpose: an unanswered alert is not
a skipped trade, it is a blank — and blanks are what make a record look better than it is.

**Why does the header say "too few trades"?**
Because fewer than 20 of your taken trades have a recorded result. The numbers are real, but they are
not evidence yet — the same bar the app applies before it calls a strategy validated.

**Can I undo an answer?**
Yes. Every entry has *Change result* (or *Change*), which reopens the dialog. Setting it back to
*still open* clears the result, and the entry returns to *Needs an answer* if it has no answer either.
A mis-tap can never become a fake trade record.

**What is the number on the Journal tab?**
How many fired alerts are still waiting for an answer.

**Does the journal show my win rate by grade?**
Yes — *What your answers say* breaks your closed trades down by the A/B/C grade the app gave at fire
time, and lists your busiest markets with their totals.

**Is my journal export the same as before?**
The CSV now has extra columns: `taken`, `outcome_r`, `note` and `result_at`. Nothing was removed, so
an old spreadsheet still lines up.

**Does Radar know how my trade ended by itself?**
No, and it never will without order data, which it deliberately does not have. You type the result; a
taken trade with no result stays counted as *still open*.""")

# ---------------------------------------------------------------- FAQ: troubleshooting rows
patch(F, """| Scan shows `—*` everywhere | Sample too small on those markets | Read the trade counts; scan fewer, more liquid markets |""",
"""| Scan shows `—*` everywhere | Sample too small on those markets | Read the trade counts; scan fewer, more liquid markets |
| Scan runs over 0 markets | "My alerts" scope with no enabled alerts, or an empty manual list | Create an alert, pick markets, or switch to Market class |
| Scan is slow | Cap set high, cold sweep | Lower "Most markets in one sweep" in Settings › Scan |
| Journal badge shows a number but nothing looks new | Alerts waiting for an answer, not new fires | Open Journal › Needs an answer, answer them |
| Win % in the Journal looks odd | Only *closed* trades you took are counted | Record the results of taken trades, or answer the unanswered ones |""")

patch(F, """*If a question is not answered here, it is either in the User Guide or it is not a feature yet — and
section 16 of the guide lists what is not built.*""",
"""*If a question is not answered here, it is either in the User Guide or it is not a feature yet — and
section 17 of the guide lists what is not built.*""")

# ---------------------------------------------------------------- README
patch(R, "2. Download **KashMoniRadar.apk** (≈7 MB, currently v1.8.0)",
      "2. Download **KashMoniRadar.apk** (≈7.5 MB, currently v1.9.0)")
patch(R, '    --version "1.8.0 (build 10)" --date "December 2026"',
      '    --version "1.9.0 (build 11)" --date "December 2026"')

print("docs patched")
