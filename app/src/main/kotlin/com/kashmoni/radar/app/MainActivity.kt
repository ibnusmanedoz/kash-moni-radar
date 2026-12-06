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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.app.service.RadarService
import com.kashmoni.radar.app.ui.AlertBuilderScreen
import com.kashmoni.radar.app.ui.AlertsScreen
import com.kashmoni.radar.app.ui.JournalScreen
import com.kashmoni.radar.app.ui.MarketsScreen
import com.kashmoni.radar.app.ui.PlaceholderScreen
import com.kashmoni.radar.app.ui.RadarScreen
import com.kashmoni.radar.app.ui.newAlert
import com.kashmoni.radar.app.ui.theme.KashMoniRadarTheme
import com.kashmoni.radar.app.ui.theme.RadarGold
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
    Radar("Radar", Icons.Filled.Home),
    Markets("Markets", Icons.Filled.Search),
    Decide("Decide", Icons.Filled.Star),
    Alerts("Alerts", Icons.Filled.Notifications),
    Journal("Journal", Icons.Filled.List),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarApp() {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.Radar) }
    var editing by remember { mutableStateOf<AlertRule?>(null) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // First launch: ask for notifications once, and resume monitoring if alerts are on.
    LaunchedEffect(Unit) {
        if (!Notifications.canNotify(context)) askNotifications()
        RadarService.start(context)
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(),
                title = {
                    Column {
                        Text("Kash Moni Radar", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                        Text(
                            text = "Know the setup before the move.",
                            fontSize = 12.sp,
                            color = TextMid,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        icon = { Icon(entry.icon, contentDescription = entry.label) },
                        label = { Text(entry.label, fontSize = 11.sp) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.Radar -> RadarScreen(
                    onAskNotifications = askNotifications,
                    onOpenAlerts = { tab = Tab.Alerts },
                    onNewAlert = { editing = newAlert() },
                )
                Tab.Markets -> MarketsScreen(onNewAlert = { symbol, tf -> editing = newAlert(symbol, tf) })
                Tab.Decide -> PlaceholderScreen(
                    title = "Decide",
                    blurb = "Pick a symbol and the app tells you which of the 14 strategies fits the " +
                        "current market condition right now — long and short, with the reason.",
                    bullets = listOf(
                        "Ranked shortlist with a fit score and plain-English why",
                        "Backtest on that exact symbol and timeframe",
                        "One tap to pre-fill an alert for the recommended setup",
                    ),
                    accent = RadarGold,
                )
                Tab.Alerts -> AlertsScreen(onEdit = { editing = it }, onNew = { editing = newAlert() })
                Tab.Journal -> JournalScreen()
            }
        }
    }
}
