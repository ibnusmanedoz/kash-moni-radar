package com.kashmoni.radar.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.AlertBuilderScreen
import com.kashmoni.radar.app.ui.AlertsScreen
import com.kashmoni.radar.app.ui.BackupScreen
import com.kashmoni.radar.app.ui.DecideScreen
import com.kashmoni.radar.app.ui.JournalScreen
import com.kashmoni.radar.app.ui.MarketsScreen
import com.kashmoni.radar.app.ui.NewsScreen
import com.kashmoni.radar.app.ui.PlanSeed
import com.kashmoni.radar.app.ui.PlanScreen
import com.kashmoni.radar.app.ui.RadarTool
import com.kashmoni.radar.app.ui.ScanScreen
import com.kashmoni.radar.app.ui.Onboarding
import com.kashmoni.radar.app.ui.SettingsScreen
import com.kashmoni.radar.app.ui.StrategiesScreen
import com.kashmoni.radar.app.ui.newAlert
import com.kashmoni.radar.app.ui.theme.Hairline
import com.kashmoni.radar.app.ui.theme.KashMoniRadarTheme
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.alert.AlertRule

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Radar.init(this)
        enableEdgeToEdge()
        setContent {
            KashMoniRadarTheme { RadarApp() }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Markets("Markets", Icons.Outlined.Search),
    Decide("Decide", Icons.Outlined.Star),
    Strategies("Strategies", Icons.Outlined.List),
    Alerts("Alerts", Icons.Outlined.Notifications),
    Journal("Journal", Icons.Outlined.DateRange),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarApp() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.Markets) }
    var editing by remember { mutableStateOf<AlertRule?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var tool by rememberSaveable { mutableStateOf<RadarTool?>(null) }
    // v1.13: tools open from where they're used, with what you were looking at already filled in.
    var planSeed by remember { mutableStateOf<PlanSeed?>(null) }
    var scanStrategy by remember { mutableStateOf<String?>(null) }
    // v2.5.3 — a market handed over from the Markets list to the Decide tab (one-shot).
    var decideFor by remember { mutableStateOf<String?>(null) }
    val openPlan: (PlanSeed) -> Unit = { planSeed = it; tool = RadarTool.PLAN }
    val openScan: (String?) -> Unit = { scanStrategy = it; tool = RadarTool.SCAN }
    val openNews: () -> Unit = { tool = RadarTool.NEWS }

    // M6 — a quiet nudge: how many fired alerts still have no answer from you.
    val fired by Radar.log.events.collectAsState()
    val unanswered = remember(fired) { fired.count { it.taken == null } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // First launch: ask for notifications once, and resume monitoring if alerts are on.
    LaunchedEffect(Unit) {
        if (!Notifications.canNotify(context)) askNotifications()
        RadarService.start(context)
    }

    // v2.0 — first run: notice + three questions. Existing users (who already have alerts) skip it.
    val st by Radar.settings.settings.collectAsState()
    if (!st.onboarded) {
        if (Radar.alerts.rules.value.isNotEmpty()) {
            LaunchedEffect(Unit) { Radar.settings.update { it.copy(onboarded = true) } }
        } else {
            Scaffold { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) { Onboarding(onDone = { tab = Tab.Strategies }) }
            }
            return
        }
    }
    // v2.1 — no Pro sheet / paywall any more
    val current = editing
    if (current != null) {
        BackHandler { editing = null }
        Scaffold { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                AlertBuilderScreen(initial = current, onClose = { editing = null; tab = Tab.Alerts })
            }
        }
        return
    }
    if (settings) {
        BackHandler { settings = false }
        Scaffold { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                SettingsScreen(
                    onBack = { settings = false },
                    onAskNotifications = askNotifications,
                    // Close Settings as the tool opens: Settings is drawn before tools, so leaving it
                    // open hid every tool behind it ("tapping a tool does nothing").
                    onOpenTool = { settings = false; tool = it },
                )
            }
        }
        return
    }
    val openTool = tool
    if (openTool != null) {
        BackHandler { tool = null }
        Scaffold { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (openTool) {
                    RadarTool.PLAN -> PlanScreen(
                        onBack = { tool = null },
                        onSetAlert = { tool = null; editing = it },
                        seed = planSeed,
                    )
                    RadarTool.NEWS -> NewsScreen(onBack = { tool = null })
                    RadarTool.SCAN -> ScanScreen(onBack = { tool = null }, initialStrategyId = scanStrategy)
                    RadarTool.BACKUP -> BackupScreen(onBack = { tool = null })
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(tab.label, style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { settings = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = TextMid)
                    }
                },
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = Hairline)
                NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                    Tab.entries.forEach { entry ->
                        NavigationBarItem(
                            selected = tab == entry,
                            onClick = { tab = entry },
                            icon = {
                                if (entry == Tab.Journal && unanswered > 0) {
                                    BadgedBox(badge = { Badge { Text("$unanswered") } }) {
                                        Icon(entry.icon, contentDescription = entry.label)
                                    }
                                } else {
                                    Icon(entry.icon, contentDescription = entry.label)
                                }
                            },
                            label = { Text(entry.label, fontSize = 10.sp) },
                            // Five tabs on a phone: show the word only for the one you are on.
                            alwaysShowLabel = tab == entry,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                unselectedIconColor = TextMid,
                                unselectedTextColor = TextMid,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.Markets -> MarketsScreen(
                    onNewAlert = { symbol, tf -> editing = newAlert(symbol, tf) },
                    onPlan = openPlan,
                    onNews = openNews,
                    // v2.5.3 — "Pick a strategy" on a market row: go to Decide for that market.
                    onDecide = { symbol -> decideFor = symbol; tab = Tab.Decide },
                )
                Tab.Decide -> DecideScreen(
                    onSetAlert = { editing = it },
                    onPlan = openPlan,
                    focusSymbol = decideFor,
                    onFocusConsumed = { decideFor = null },
                )
                Tab.Strategies -> StrategiesScreen(onSetAlert = { editing = it }, onScan = openScan)
                Tab.Alerts -> AlertsScreen(
                    onEdit = { editing = it },
                    onNew = { editing = newAlert() },
                    onOpenSettings = { settings = true },
                    onNews = openNews,
                )
                Tab.Journal -> JournalScreen(onPlan = openPlan)
            }
        }
    }
}
