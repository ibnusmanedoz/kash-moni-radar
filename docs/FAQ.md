# Kash Moni Radar — FAQ

Version 1.10.1 · December 2026. Answers are grouped by the kind of question, and every answer is about
the app as shipped — nothing here describes a feature that is still on the roadmap.

---

## A. Install, update and basics

**What is Radar in one sentence?**
An Android trade companion that alerts you, tells you which of 14 strategies fits a market right now,
and screens one strategy across many markets — it never trades and never asks for keys.

**Does Radar place trades or connect to my account?**
No. No orders, no API keys, no account linking, no balances. All data is public market data. The only
credentials the app can hold are your optional Telegram bot token and chat id, and those stay on the
phone.

**How do I install it?**
Open `https://github.com/ibnusmanedoz/kash-moni-radar/releases/latest/download/KashMoniRadar.apk` on
the phone, download, install. Allow "install from this source" the first time — normal for a personal
build.

**How do I update?**
Download the same link again and install over the old version. Alerts, journal and settings are kept.

**How do I know which version I have?**
Settings › About › Version. The guide in this document describes 1.9.0.

**Will updating wipe my alerts?**
No. Updates keep app data. A full uninstall does clear it, so export a backup first (Settings › Tools ›
Backup).

**Do I need an internet connection?**
For prices, news and Telegram, yes. Without internet the app shows the last cached data and says what
it could not get; Decide loses its backtest part and says so.

**Is it on the Play Store?**
No — it is a personal build published as an APK on GitHub Releases.

**Does it work on iOS?**
No. It is an Android app (Kotlin + Jetpack Compose).

---

## B. Permissions, battery and why alerts do or don't fire

**My alerts stopped firing. What do I check first?**
Settings › Phone setup. Three things, in this order:

1. **Notifications allowed** — without it, nothing is shown.
2. **Battery: unrestricted** — tap *Fix* and choose *Unrestricted* / *Don't optimise*. This is the
   most common cause of silent alerts.
3. **Full-screen alarms allowed** — only needed for alarm-style alerts, but set it once and forget it.

**Why does Radar need a permanent notification?**
It is a foreground service. That notification is what keeps monitoring alive when the phone is in your
pocket; Android otherwise kills background work. Do not "swipe away" the app from recents if you want
alerts to keep firing — or rely on the service notification staying.

**Why does Radar ask for unrestricted battery?**
Because Doze and per-app battery optimisation delay or drop the checks that make alerts fire on time.
Radar is not doing heavy work — it is asking not to be put to sleep.

**Will it drain my battery?**
Modestly. Expect a few percent a day; less if your alerts are on 15m/1h timeframes, more if you have
many 1m alerts. Monitoring is a network check per bar, not a continuous computation.

**My alarm did not take over the screen.**
Android needs the full-screen alarm permission for that. Settings › Phone setup › *Full-screen alarms
are blocked on this phone* › Allow.

**Alerts fire late by a minute or two.**
That is Doze and network jitter. Candle-close alerts are evaluated when the bar closes; if the phone
was asleep, the check happens as soon as it is allowed to run. Alarm-style alerts ring for
`ringSeconds` and re-ring after `reRingMinutes` so you do not miss them.

**Quiet hours made my alarms silent — is that a bug?**
No. Between the quiet-hours times, alarm-style alerts become silent notifications by design. Set from
= to (or 0/0) to turn quiet hours off.

**An alert fired many times in a row.**
Use a **cooldown** (minutes between fires), or turn **repeat** off so it disables itself after the
first fire. Also check whether you are on intra-candle evaluation, which re-arms every bar.

**Can I test an alert without waiting for the market?**
Yes — the alert builder shows a live check: it tells you whether the conditions hold right now and
which of them passed. It is a status read, not a fake notification.

---

## C. Data, feeds and markets

**Where do the prices come from?**
Crypto: Binance spot (two hosts), Binance futures, Bybit spot, Bybit perpetuals, OKX spot, OKX
perpetuals. Forex, gold, silver and synthetics: Deriv.

**A market shows no data. What do I do?**
Settings › Data feeds › **Check data feeds**. It tests every source individually and shows exactly
which one failed and why. Then check that your internet is working and that the symbol exists on the
source for that market class.

**What are the little bars next to the trend tag on the Markets tab? (v1.10.1)**
A trend glyph: four ascending bars and the raw reading, `ADX 31` for example. How many bars stand up is
how hard the market is moving, the colour is which way it is going (green up, red down, amber ranging).

**Why is my glyph dashed and empty?**
Because Radar has no reading for that market yet — it has not warmed up (not enough candles for the
indicators). A *flat* market draws empty bars with a hairline outline; an unreadable one draws dashed
ones, so you can tell "nothing is happening" apart from "I cannot tell yet".

**The bar is only half full even though the tag says "trending up" — is it broken?**
No. The bar is drawn through a curve, not a straight `adx / 100`: 0 → nothing, 20 (Radar's "a trend
exists" line) → just under half, 25 ("strong") → about two thirds, 45 or more → full. ADX rarely goes
above 45, so a straight scale would leave every bar in the bottom third and look dead. Read the number
beside it (`ADX 31`) if you want the reading itself.

**Is there a rule of thumb for reading the bars?**
Two of them, and Radar holds itself to both: **below ADX 20 the glyph never shows more than two bars**,
and **at ADX 25 or above it never shows fewer than three**. So two bars with a "trending" tag reads as
*early* — the direction is there, the push has not proven itself; three or four bars is a trend that
has earned the word.

**Does four full green bars mean the next trade is more likely to win?**
No — it means the market is moving hard in one direction, nothing more. The glyph is a reading, never a
probability: it is not labelled "signal strength" or "confidence", it is not part of the ranking or the
evidence gate, and no alert is ever built from it. A strong trend that is exhausted is still a strong
trend, and the strategies still have to show evidence on that exact symbol before they are recommended.

**Can I have the same bars on Decide, the scan or the symbol sheet?**
Not yet — v1.10.1 put them in the Markets list only, on purpose, so the idea can be judged in one place
before it spreads. Ask for it and it can move.

**Is there a chart?**
No — and that is on purpose since **2.5.0**. The Chart tab and every in-app chart were removed at the
user's request: charting happens in MT5, and Radar does the part MT5 cannot — watching many markets at
once, grading setups, ringing when a rule is true, and journalling what happened. Radar still shows the
*bars it read* as numbers (close, band, trend bars, the level lines behind each alert), and every
backtest still draws its equity curve in R. What it never does is pretend to be a charting terminal.

**What does Radar show me instead of a chart?**
The numbers behind the decision, stated plainly: the trend reading and its trend bars, the zone or
level in price terms, the plan line (entry / stop / target in R and in pips), the grade and the
evidence behind a recommendation, and — after an alert — what the closed bars since then did to that
plan. Charting stays in MT5; Radar's job is to tell you *where to look*, not to replace the chart.

Also since **2.5.0** there is a **3-minute** timeframe (1m, 3m, 5m, 15m, 30m, 1h, 4h, 1d) wherever
Radar asks you to pick one, and **Decide remembers the last market you chose** instead of always
opening on XAUUSD.

**I see a market moving on the Markets tab — how do I get straight to its strategies?**
Tap the market row, then tap **Pick a strategy** in the sheet that opens. Radar switches to the
**Decide** tab already pointed at that market and works out which strategy fits it right now, with the
evidence behind the pick. It also becomes the market Decide remembers, so the tab opens there again
next time. The same sheet still has **New alert** (build an alert on it) and **Plan a trade** (entry,
stop and position size).

**How do I delete all my alerts at once?**
On the Alerts tab tap the **three-dot menu** at the end of the status line and choose **Delete all *n* alerts**. It
asks you to confirm and tells you what is kept: fired-alert history, journal entries and the scoreboard
stay, and your watchlist and settings are untouched. The server stops running them too. To remove one
alert, use the delete icon on its row. To keep a copy before clearing, use **Settings → Backup** first — the
export file can be imported again later.

**Can I add a market that is not in the list?**
Yes — any Binance pair, Bybit or OKX instrument, or Deriv symbol Radar maps. Use the search field on
the Markets tab. Unknown symbols simply have no strategy that is legal on them yet.

**Why is a strategy missing for my market?**
Because it is not legal there: the direction, the timeframe pair and the market class must all agree.
The Strategies tab shows each strategy's legal markets and timeframes.

**Are Deriv synthetics supported?**
Yes (R_50 and the other synthetics Radar maps), with their own cost assumption. Note that a synthetic
is not an MT5 symbol, so parity comparisons do not apply to it. Boom and Crash are covered at every
published size — **150, 300, 500, 600, 900 and 1000** (v2.5.1 added the 150-tick pair) — plus the
1-second Volatility indices, Jump and Step.

**Can I watch the new Crash Boom Flip indices?**
No, and not because of a missing setting: Deriv's newer **Crash Boom Flip 150 / 300 / 500 / 1000**
indices are not on the data feed Radar reads. The feed's live symbol list (95 symbols) contains no
Flip at all, and price requests for `FLIP150` and its variants are rejected. They are tradeable on
Deriv's MT5 and cTrader platforms only, so there are no prices for Radar to alert on. If you want the
same behaviour — one large spike every N ticks — use **Boom** and **Crash** at that size (for example
Boom 150 / Crash 150), which Radar can watch. Flip alternates direction; Boom and Crash are fixed, so
the two are close but not identical.

**How much history does Radar load?**
Roughly 1,000 bars on entry timeframes, 2,000 when scanning, and about 300 bars of trend context. If
a market has less than a strategy needs, the app says so instead of guessing.

**Does Radar use my broker's spread?**
No. It uses a per-market-class round-trip cost: crypto spot 0.20 %, crypto futures 0.10 %, forex
0.012 %, metals 0.035 %, synthetics 0.03 %. If your costs are higher, treat the R figures as a best
case.

---

## D. Strategies, Decide and the evidence gate

**How many strategies are built in?**
14, long and short where shorting is legal for that market class.

**What does the Decide screen actually do?**
It scores every strategy that is legal on that symbol (market fit, conditions it likes, conditions it
avoids, backtest edge on that exact symbol, timeframe match), applies soft guards, then applies the
evidence gate — and shows you the winner, its backtest numbers and the reasons.

**Why does Decide say "nothing available" or "thin evidence"?**
Because the backtest on that symbol has fewer than **20 trades**, or its expectancy is not positive, or
no legal strategy fits the current condition. The app refuses to recommend a setup it cannot evidence.
That is the point of the screen.

**Why does Decide offer to watch a market that already has a pick?**
Because the pick is today's, not a subscription — the watch is for the *next* one. On a market with
set-ups on offer the card says how many are there and asks about the next one ("Notify me about the
next CRASH500 set-up"); on a market with nothing to take it reads "Nothing worth taking on CRASH500
yet?". The card sits below the picks so the two can never contradict each other.

**What is the evidence gate exactly?**
At least 20 trades and a positive expectancy before a setup can be called the pick. Backtest edge below
45 (0–100 scale) counts as no edge. Below the gate you get a "thin evidence" reading instead.

**Why does it say the market is UNKNOWN rather than ranging?**
Because they are different. Unknown means there is not enough history or a required input is missing —
Radar names what is missing instead of guessing. Ranging means it can see the market and it is
directionless.

**The backtest says one thing, my chart says another.**
Check the sample size, the timeframe the strategy enters on, and the cost assumption. If the trade
count is small, the backtest is a weak statement by definition — the app shows the count for exactly
that reason.

**Why does the backtest assume the stop hit when both stop and target were touched in one bar?**
Because it is the conservative assumption. Radar would rather understate an edge than flatter it.

**Why do the runner-up strategies have lower scores?**
The Decide screen lists them with their score and the reason — usually a condition the strategy
avoids, a wrong session, a BTC conflict, or a weak backtest on that symbol.

**Do I have to use the app's strategy list?**
No. Manual combo alerts (§E) let you build any condition set you like. The catalogue is there to save
you the work when you agree with it.

**Can I create my own strategy?**
Not as a first-class entry in the catalogue. You can express any of its conditions as a manual alert,
which is what most users do for their own edge.

---

## E. Alerts in detail

**What is the difference between "on candle close" and "intra-candle"?**
On close matches MT5's "new bar" behaviour: the alert is judged on the bar that just closed, so it
cannot repaint or flicker. Intra-candle fires as soon as the condition happens on the forming bar, at
most once per bar — earlier, but noisier.

**How do AND and OR work?**
You choose **all conditions (AND)** or **any condition (OR)** for the condition list as a whole. For
mixed logic ("(RSI < 30 AND %K crosses %D) OR price > 200"), build the tighter half as an alert with
AND, and use a second alert for the other half — or use a step-2 sequence.

**What is a step-2 alert?**
A sequence. Step 1 fires normally; then Radar waits for step 2 to hold within N bars (default 12). If
step 2 never comes, nothing fires. Use it for "breakout, then retest" or "signal, then confirmation".

**What are confirmations?**
Conditions that must also hold on the last closed bar of another timeframe — for example "5m RSI turns
up, but only if 4h is still above its EMA". They are shown in the alert summary as [4h] … .

**What is a grade, and should I filter on it?**
The grade counts how many independent confirmations agree with the signal's direction: higher-TF
trend, candle pattern, strong trend (ADX ≥ 25), volume spike, and BTC-relative strength for crypto.
Grade A = at least 75 % of available confirmations agree with at least two available; B = at least
50 %; C = fewer. Filtering on A gives you fewer, better-context alerts — not guaranteed winners.

**What does "Just alert" vs "Buy"/"Sell" change?**
Only the alarm's title and vibration. Radar never suggests a size or executes anything.

**How many conditions can one alert have?**
As many as you can keep track of. There are 33 condition types with editable parameters, including
price crosses, SMA/EMA/WMA and crossovers, RSI, MACD, Stochastic, Bollinger, ATR, ADX/DMI, Supertrend,
volume, candle patterns, session and higher-timeframe bias.

**Can I get alerts on my desktop or another phone?**
Yes — set up Telegram copies in Settings › Telegram. Every alert is also sent to that chat.

**What is the Bitcoin flip alert?**
A single toggle in Settings that notifies you when BTC's 4h trend flips (EMA20 crossing EMA50). It is
context for crypto alerts, not a strategy.

**What is the news pause?**
A per-alert switch that keeps that alert silent around high-impact ForexFactory events for the
symbol's currencies. The window is set in Settings (default 15 minutes before and after).

**Do alerts work when the app is closed?**
The monitoring service keeps running, which is why it has a permanent notification. If you force-stop
the app or the phone kills it after a reboot, reopen the app once. Starting on boot is handled by the
app, subject to the same battery rules.

**Can I back up my alerts?**
Yes — Settings › Tools › Backup exports alerts, watches and settings to a file; Import restores them.

---

## F. Scan markets

**What is Scan for?**
The inverse of Decide. You name one strategy and Radar tells you which markets suit it right now, and
how the strategy has actually behaved on each one.

**How is the table sorted?**
By measured behaviour — trades, win %, expectancy in R, total R, profit factor, maximum drawdown in R —
then by how well the market fits the strategy right now.

**Is the top row the best market?**
No, and the app refuses to imply it. It is the market with the best measured history *in the sample
available*. Always read the trade count before the win rate; a 100 % win rate on four trades means
nothing.

**What does `—*` mean in the profit-factor column?**
There is not enough data to compute a profit factor honestly. The app shows a dash rather than a
flattering number.

**What is the coin-flip count (luckExpected)?**
The number of winning trades a coin flip would have produced given the same sample. If it is most of
the wins, the edge is not demonstrated.

**How do I choose which markets a scan runs over?**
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
list.

**Why are some markets skipped?**
Not enough history, an unreachable feed, or the strategy is not legal there. The skipped list is always
shown so a scan never looks more complete than it was.

**Can I scan a strategy that is not in the catalogue?**
No. Scan runs catalogue strategies. Your own logic lives in manual alerts.

---

## G. Strategy watches

**What is a watch?**
An alert with no conditions. It re-asks the Decide question on every close of a timeframe: is any
strategy on this market past the evidence bar, and is the market set up for it?

**When should I use one?**
Whenever Decide says "nothing yet" and you would otherwise keep checking back. Save a watch and let the
phone do the checking.

**What is the difference between "Fits now" and "Has enough evidence"?**
*Fits now* requires evidence **and** that the current market state fits the strategy — the same rule
Decide uses, so it fires less often and later. *Has enough evidence* fires as soon as the strategy has
enough backtest evidence on that market, whatever the market is doing right now: earlier, and noisier.

**Can I watch one specific strategy?**
Yes — pick a strategy in the watch, or leave it as *any strategy legal on that market*.

**A watch fired once and went quiet.**
If repeat is off, it disables itself after the first fire. Use **Re-arm it** in the watch dialog to arm
it again, or turn repeat on.

**Why is a watch cheaper than a big indicator alert?**
Because it loads history once per bar instead of fetching conditions for every alert on every bar.

**Do watches appear in the Journal?**
Yes — a fire is a fire. The journal entry names the strategy that became available.

---

## H. Plan, News, Journal and backup

**What does the Plan tool do?**
Entry (price now or a level), stop (1.5 × ATR, 2 × ATR or a 10-bar swing), target in R, and position
size from your balance and risk per trade. Plus a chase check: if price has already run past the
signal, it says so.

**Where do balance and risk come from?**
Settings. Set your balance and risk per trade (default 1 %) once and the calculator uses them. With
balance at 0 the calculator asks you first.

**Is the position size a recommendation?**
It is arithmetic from your own numbers: (balance × risk %) ÷ stop distance. Your risk, your call.

**What is in the News tool?**
Upcoming ForexFactory events, optionally filtered to high impact, with a per-symbol relevance view.

**What is in the Journal?**
Every fired alert — time, symbol, timeframe, price, direction, grade, and which conditions held and
which did not — plus, since 1.9.0, what you did about it: taken, skipped, or still unanswered, with
the result in R if you recorded one.

**Does the Journal track whether I took the trade?**
Yes. Each fired alert asks *I took it* or *Skipped it*, and you can add the result in R. It is one tap
per alert and it is reversible.

**How do I record the result of a trade I took?**
Tap **I took it**, then either type your exit price — R is computed from your fill and the stop the
alert carried — or tap **Settle it from the candles** and Radar replays the bars after the alert
through the same rules the backtest uses. The quick buttons (−1R stopped, BE, +0.5R … +3R) are still
there for the trades you did not follow the plan on, and *still open* keeps a running trade counted but
unjudged.

**Where do the stop and target in an alert come from?**
From the strategy's own exit rules — the ones Radar backtests with: stop = `stopAtr` × ATR(14) from the
entry, target = `targetR` × that risk, time-out after the strategy's bar count. A test in the source
fails the build if an alert's levels and a backtest of the same bar ever disagree.

**Why does the dialog ask for my fill price?**
Because the plan is quoted from the signal bar's close and you rarely get that price. The levels are
redrawn from your entry — risk, R:R, and how much worse (or better) your fill was than the signal bar,
in R and in points. Fill the field with the quoted price if that is where you got in.

**What is "re-anchor stop and target to my fill"?**
An optional toggle that moves the stop to `stopAtr` × ATR(14) from *your* entry, so every trade risks
the same distance — what the backtest assumed. It is off by default because the strategy's stop is a
structural level: moving it changes the idea, not just the arithmetic.

**Are the points and pips right for my symbol?**
Radar knows each symbol's quoted step (EURUSD 5 decimals, USDJPY 3, gold 2, silver 3, Step Index 1) and
shows FX in pips (10 points) and everything else in points, with the risk also given as a % of price.

**Is the settled result as good as a typed one?**
It is measured rather than remembered, which is why the journal counts those separately. But it is
approximate by construction: public-feed candles, not your broker's, and it assumes your stop and
target were resting orders that filled at their level. If you entered later than the alert bar, moved
the stop or bailed early, type your own exit.

**Do manual alerts carry levels too?**
No. An alert you build by hand has no strategy behind it and therefore no exit rule to draw levels
from, so the card says so instead of inventing a stop. The next step, if you want it, is two optional
fields on the rule.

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
It can now measure it from the candles after the alert bar — but only if you ask it to settle the trade,
and only as a close approximation of the public feed. It still has no order or position data, and a
taken trade with no result stays counted as *still open*.

**What happens when I clear the journal?**
Fired-alert history is deleted. Your alerts and watches stay.

**How do I move to a new phone?**
Settings › Tools › Backup › export, then install on the new phone and import the file.

---

## I. Honesty, limits and expectations

**Will Radar make me profitable?**
No tool will. Radar's contribution is discipline: it does not recommend a setup without evidence, it
shows sample sizes instead of hiding them, it subtracts costs, and it assumes the stop was hit when a
bar is ambiguous. What it cannot do is make a small sample big or an edge exist.

**Why does it say "thin evidence" so often?**
Because on a single symbol, most strategies do not accumulate 20 trades quickly. That is information,
not a malfunction. Scan markets is the answer: find where the strategy has more history.

**Does it use AI?**
No model decides anything in the app. Everything is explicit rules, indicator maths and backtests you
can inspect in the repo.

**Does it use walk-forward or out-of-sample testing?**
No — that was deliberately ruled out of scope. Every figure comes from a single backtest sample on
that symbol, which is exactly why the trade count is always on screen next to it.

**Can Radar lose my data?**
Alerts and settings live in the app's private storage. Clearing app data, uninstalling, or a factory
reset removes them — export a backup if that matters to you.

**Is any of my data sent anywhere?**
No accounts, no analytics, no cloud. The only outbound traffic is public price data, the public news
calendar, and Telegram if you enable it.

---

**The glyph shows four strong bars but Decide still says "not enough evidence" — is that a bug?**
No, and the two things are not related on purpose. The glyph says **how hard the market is moving right
now**; the evidence gate says **how this particular strategy has actually performed on this particular
symbol** in the backtest sample. A market can be trending hard and the strategy that fits it can still
have too few trades behind it to trust — that is the gate doing its job, and the glyph is not allowed to
talk it out of it.

**I can't separate the green from the red — is the glyph useless to me?**
No. The colour is the least of it: direction is written out in the tag beside the glyph ("trending up",
"trending down", "ranging"), and how many bars stand up is pure shape — a count, not a hue. You lose
nothing by reading the count and the `ADX nn` number; Radar never relies on colour alone for anything,
not even the colours it uses for price change.

**Why does the glyph not appear on the symbol sheet or in Decide?**
Because it was added to the Markets list only in 1.10.1, on purpose — one place to judge it. Decide
already states strength in words and numbers (and the symbol sheet shows ADX), so nothing is hidden by
its absence; if you want the bars there too, that is a change worth asking for.

## J. Troubleshooting quick reference

| Symptom | Most likely cause | Fix |
|---|---|---|
| No notifications at all | Notification permission off | Settings › Phone setup › Allow |
| Alerts fire late, or only when the app is open | Battery optimisation | Settings › Phone setup › battery Fix › Unrestricted |
| Alarm rings but no full screen | Full-screen alarm permission blocked | Settings › Phone setup › Allow |
| One market shows no price | That feed is blocked or unreachable | Settings › Data feeds › Check data feeds, read which source failed |
| Everything shows no price | No internet, or the whole network is blocking the exchanges | Check connectivity; try mobile data vs Wi-Fi |
| Decide says "nothing available" | Evidence gate, or no legal strategy fits | Check the reading; save a watch instead of re-checking |
| Decide shows a pick but no backtest | Offline, so the backtest part is unavailable | Reconnect; the score redistributed across the other weights |
| Alert fires constantly | Intra-candle trigger, no cooldown | Switch to candle close, set a cooldown, or turn repeat off |
| Watch went silent | Once-only watch already fired | Re-arm it, or turn repeat on |
| Scan shows `—*` everywhere | Sample too small on those markets | Read the trade counts; scan fewer, more liquid markets |
| Scan runs over 0 markets | "My alerts" scope with no enabled alerts, or an empty manual list | Create an alert, pick markets, or switch to Market class |
| Scan is slow | Cap set high, cold sweep | Lower "Most markets in one sweep" in Settings › Scan |
| Journal badge shows a number but nothing looks new | Alerts waiting for an answer, not new fires | Open Journal › Needs an answer, answer them |
| Win % in the Journal looks odd | Only *closed* trades you took are counted | Record the results of taken trades, or answer the unanswered ones |
| An alert fired with no SL/TP line | Manual condition alert — it has no strategy exits to draw them from | Use a strategy pick or a watch if you want levels on the alert |
| Trend glyph looks empty on a market that is clearly moving | Not warmed up — no reading yet | Wait for more candles; dashes mean "no reading", not "flat" |
| Trend glyph looks half full on a strong trend | The bar is a curve, not `adx/100` | Read the `ADX nn` number beside it — 45+ is what fills the bar |
| Settlement says "Stopped out" but you never entered there | It replays from the alert bar; your fill was later | Type your own exit price instead — the app cannot know your fill time |
| Settle button says it couldn't load candles | Feed blocked or offline at that moment | Try again, or type the exit price |
| Telegram copies missing | Token or chat id wrong | Re-copy both from @BotFather / @userinfobot; leave no spaces |
| Market missing from a list | Not supported on that source, or not added yet | Add it on the Markets tab; check the market class |
| App updated but version looks old | Install did not replace the app | Re-download the release APK and install again; check Settings › About |

---

*If a question is not answered here, it is either in the User Guide or it is not a feature yet — and
section 18 of the guide lists what is not built.*
