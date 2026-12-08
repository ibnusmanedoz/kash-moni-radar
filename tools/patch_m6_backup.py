"""M6: the journal CSV export now carries what you did about each alert."""
from patch import patch

P = "app/src/main/kotlin/com/kashmoni/radar/app/ui/BackupScreen.kt"

patch(
    P,
    """                append("fired_at,bar_time,symbol,timeframe,alert,direction,grade,price,details\\n")""",
    """                append("fired_at,bar_time,symbol,timeframe,alert,direction,grade,price,details,taken,outcome_r,note,result_at\\n")""",
)

patch(
    P,
    """                            quote(e.details.joinToString("; ")),
                        ).joinToString(","),""",
    """                            quote(e.details.joinToString("; ")),
                            // M6: what you did about the alert, and what the trade did, in R.
                            quote(if (e.taken == null) "unanswered" else if (e.taken) "taken" else "skipped"),
                            quote(e.outcomeR?.let { "%+.2f".format(it) } ?: ""),
                            quote(e.note),
                            quote(if (e.closedAt > 0) formatTime(e.closedAt) else ""),
                        ).joinToString(","),""",
)

print("backup patched")
