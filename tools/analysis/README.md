# Analysis harnesses (not part of the product)

These are the throw-away backtest harnesses behind the reports in `docs/reports/`. They are kept
here so the work can be re-run, but they are **not** in any Gradle source set, so CI never compiles
them.

To run one: copy it into `core/src/test/kotlin/com/kashmoni/radar/core/alert/`, fetch the CSVs it
expects into `~/KashMoniProjects/_logs/edgescan/data/` (see `tools/deriv_fetch.py` and
`_logs/edgescan/fetch*.py`), then

```
GRADLE_OPTS="-Xmx1400m" ./gradlew :core:test --tests "*CycleScanTest*" --no-daemon \
  --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process --rerun-tasks --no-build-cache
```

`CycleScanTest.kt` (Dec 2026) — the structure-cycle rule: BOS/CHoCH → 0.618 discount entry → 2× add
→ stop at the protected low → 2R from the running average, on one chart at a time. 8 variants, 8
markets, 5m–1d. Report: `docs/reports/STRUCTURE_CYCLE_SCAN.md`.
