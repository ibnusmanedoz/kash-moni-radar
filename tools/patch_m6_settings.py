"""S5: append the Settings › Scan section and make sure its imports exist."""
import io
from patch import patch

P = "app/src/main/kotlin/com/kashmoni/radar/app/ui/SettingsScreen.kt"

SECTION = '''
/**
 * S5 — the two Scan inputs that belong in Settings rather than on the screen: how many markets one
 * sweep may run over, and the manual list itself. The cap is a real trade-off, not a hidden default
 * — a cold sweep is one request per market, so the app says so instead of deciding for you.
 */
@Composable
private fun ScanSection() {
    val st by Radar.settings.settings.collectAsState()
    SectionCard(title = "Scan") {
        IntField(
            label = "Most markets in one sweep",
            value = st.marketCap,
            onValue = { v -> Radar.settings.update { it.copy(marketCap = ScanEngine.cap(v)) } },
            min = ScanEngine.MARKET_CAP_MIN,
        )
        Hint(
            "Allowed range ${ScanEngine.MARKET_CAP_MIN}\\u2013${ScanEngine.MARKET_CAP_MAX}; ${ScanEngine.MARKET_CAP} is the default. " +
                "Every market is one request, one after another, so a sweep of 60 takes roughly half as long again as 40.",
        )
        Text(
            "Manual list: " + if (st.scanManualSymbols.isEmpty()) "empty" else st.scanManualSymbols.joinToString(", "),
            fontSize = 12.sp,
            color = TextMid,
        )
        Hint("The manual list is what the Scan screen\\u2019s \\"Manual list\\" scope runs over. Pick it there, or clear it here.")
        if (st.scanManualSymbols.isNotEmpty()) {
            TextButton(onClick = { Radar.settings.update { it.copy(scanManualSymbols = emptyList()) } }) {
                Text("Clear the manual list")
            }
        }
    }
}
'''

with io.open(P, encoding="utf-8") as fh:
    src = fh.read()
if "private fun ScanSection()" not in src:
    src = src.rstrip("\n") + "\n" + SECTION
    with io.open(P, "w", encoding="utf-8") as fh:
        fh.write(src)
    print("OK %s: ScanSection appended" % P)
else:
    print("ScanSection already present")

if "import com.kashmoni.radar.core.strategy.ScanEngine" not in src:
    patch(P, "import com.kashmoni.radar.app.Radar\n",
          "import com.kashmoni.radar.app.Radar\nimport com.kashmoni.radar.core.strategy.ScanEngine\n")
if "import androidx.compose.material3.TextButton" not in src:
    patch(P, "import androidx.compose.material3.Switch\n",
          "import androidx.compose.material3.Switch\nimport androidx.compose.material3.TextButton\n")
print("settings patched")
