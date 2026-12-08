"""M6: an unanswered-alert badge on the Journal tab + v1.9.0 version bump."""
from patch import patch

M = "app/src/main/kotlin/com/kashmoni/radar/app/MainActivity.kt"

patch(M, "import androidx.compose.material3.ExperimentalMaterial3Api\n",
      "import androidx.compose.material3.Badge\nimport androidx.compose.material3.BadgedBox\nimport androidx.compose.material3.ExperimentalMaterial3Api\n")
patch(M, "import androidx.compose.runtime.Composable\n",
      "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.collectAsState\n")

patch(M, """    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }""",
      """    // M6 — a quiet nudge: how many fired alerts still have no answer from you.
    val fired by Radar.log.events.collectAsState()
    val unanswered = remember(fired) { fired.count { it.taken == null } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }""")

patch(M, """                            icon = { Icon(entry.icon, contentDescription = entry.label) },""",
      """                            icon = {
                                if (entry == Tab.Journal && unanswered > 0) {
                                    BadgedBox(badge = { Badge { Text("$unanswered") } }) {
                                        Icon(entry.icon, contentDescription = entry.label)
                                    }
                                } else {
                                    Icon(entry.icon, contentDescription = entry.label)
                                }
                            },""")

patch("app/build.gradle.kts", "        versionCode = 10\n        versionName = \"1.8.0\"",
      "        versionCode = 11\n        versionName = \"1.9.0\"")

print("main + version patched")
