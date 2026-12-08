"""M7: fired alerts carry the levels their strategy's exit rules produce."""
import sys
sys.path.insert(0, "tools")
from patch import patch

P = "data/src/main/kotlin/com/kashmoni/radar/data/engine/AlertEngine.kt"

patch(P, "import com.kashmoni.radar.core.model.CandleSeries\n",
         "import com.kashmoni.radar.core.model.CandleSeries\nimport com.kashmoni.radar.core.plan.Levels\n")

# 1. condition alerts: levels straight off the judged series when a strategy stands behind the rule
patch(P, """        val grade = Grader.grade(judged, buy, htf, btc)""",
"""        // M7 — the levels this alert is worth. A rule built from a strategy carries that strategy's
        // own exits (stop = stopAtr × ATR(14), target = targetR × risk); a hand-built condition alert
        // has no exit rule, so it carries none rather than a made-up one.
        val levels = rule.strategyId
            ?.let { id -> Strategies.byId(id) }
            ?.let { st -> Levels.fromStrategy(st, buy, judged, instrument.market) }
        val grade = Grader.grade(judged, buy, htf, btc)""")

patch(P, """            grade = grade?.grade,
            gradeNotes = grade?.let { g -> g.ok.map { "✓ $it" } + g.missing.map { "✗ $it" } }.orEmpty(),
        )
        log.add(event)
        onFire(updated, event)
    }

    /**
     * Strategy watches (SPEC §17.2)""",
"""            grade = grade?.grade,
            gradeNotes = grade?.let { g -> g.ok.map { "✓ $it" } + g.missing.map { "✗ $it" } }.orEmpty(),
            levels = levels,
        )
        log.add(event)
        onFire(updated, event)
    }

    /**
     * Strategy watches (SPEC §17.2)""")

# 2. watches: the levels of the strategy that just became available, off its own entry timeframe
patch(P, """            val available = ScanEngine.availability(instrument, bag, strategies, watch.bars)
            val hit = available.qualifies(watch) ?: continue
            val bt = hit.backtest""",
"""            val available = ScanEngine.availability(instrument, bag, strategies, watch.bars)
            val hit = available.qualifies(watch) ?: continue
            val bt = hit.backtest
            // M7 — levels from the strategy that just became available, on its own entry timeframe.
            val levels = bag[hit.strategy.entryTf.first().minutes]
                ?.let { Levels.fromStrategy(hit.strategy, hit.direction == Direction.LONG, it, instrument.market) }""")

patch(P, """                details = why,
                grade = null,
            )""",
"""                details = why,
                grade = null,
                levels = levels,
            )""")
print("engine patched")
