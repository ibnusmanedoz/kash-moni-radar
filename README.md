# Kash Moni Radar

**Know the setup before the move.**

An Android **trade companion** for one trader who trades everything — crypto (spot + futures),
forex, Deriv synthetics and metals (gold, silver), long and short.

It alerts. It does not trade.

- 🔔 **Price and indicator alerts** that fire reliably in the background — candle-close or
  intra-candle, one or many conditions combined (`(RSI < 30 AND %K crosses %D) OR price > 200`).
- 🎯 **Strategy selection** — 14 built-in strategies, long + short, automatically ranked against the
  live market condition (trend · volatility · session · higher-timeframe bias · BTC filter). The app
  tells you *which* strategy fits the symbol in front of you right now, backed by a backtest on that
  exact symbol, and pre-fills an alert for it.
- 🧩 **Manual mode** — never limited to presets: build any indicator combination you'd set on MT5.
- 📏 **MT5 parity** — indicators use MT5's formulas and MT5's default parameters, with a per-symbol
  server-time offset so session logic and day boundaries match your MT5 charts.
- 🚫 **No auto-trading, no order execution, no API keys, no account linking.** Public market data only.

![icon](assets/icon/icon-preview.png)

---

## Documentation

| Document | Contents |
|---|---|
| [`SPEC.md`](SPEC.md) | the full specification: markets, MT5 indicator parity, condition engine, strategy catalog, ranking algorithm, alert engine, screens, data layer, stack, CI, milestones |
| [`spec/strategies.json`](spec/strategies.json) | machine-readable strategy catalog (tags, parameters, rules, exits, meta-rules, ranking weights) |
| [`assets/icon/README.md`](assets/icon/README.md) | icon set + how the Android resources are generated |

## Identity

| Item | Value |
|---|---|
| Name | Kash Moni Radar |
| Tagline | Know the setup before the move. |
| Package | `com.kashmoni.radar` |
| Accents | radar gold `#E8B84B` · signal teal `#2ED3C6` · background `#0E1418` |
| Notification channel | `radar.alerts` · service `RadarService` |

## Repo layout

```
SPEC.md                  full specification
spec/strategies.json     strategy catalog (machine-readable)
assets/icon/             master art + generated icon set
assets/android-res/      ready-to-copy Android mipmap resources
tools/make_icons.py      regenerates every icon asset
tools/icon_preview.py    rebuilds the contact sheet
```

App source (Gradle project, `core` / `data` / `app` modules) lands here at milestone **M1** — see
[`SPEC.md`](SPEC.md) §16.

## Build

Not yet wired up — the Gradle project and CI arrive with M1. The plan: GitHub Actions runs
`./gradlew :core:test` (indicator parity gate) and publishes a debug APK on every push, with signed
releases from GitHub secrets on `v*` tags. No keystore is ever committed.

## Status

| Milestone | Deliverable | State |
|---|---|---|
| M0 | Spec, strategy catalog, identity, icon set | ✅ done |
| M1 | Gradle skeleton + CI building a debug APK | ⏳ next |
| M2 | `core` indicators + MT5 parity tests | ⏳ |
| M3 | Feeds + candles + condition engine | ⏳ |
| M4 | Alerts + notifications + background service | ⏳ |
| M5 | Strategy catalog + backtester + Decide screen | ⏳ |
| M6 | Journal + polish + release | ⏳ |
