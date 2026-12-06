package com.kashmoni.radar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.ui.HomeScreen
import com.kashmoni.radar.app.ui.PlaceholderScreen
import com.kashmoni.radar.app.ui.theme.KashMoniRadarTheme
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.TextMid

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    var tab by remember { mutableStateOf(Tab.Radar) }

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
                Tab.Radar -> HomeScreen()
                Tab.Markets -> PlaceholderScreen(
                    title = "Markets",
                    blurb = "Every symbol you trade, grouped the way you trade it: crypto spot, " +
                        "crypto futures, forex, metals and Deriv synthetics.",
                    bullets = listOf(
                        "Live price, spread and session badge per symbol",
                        "Condition strip: trend, volatility, session, higher-timeframe bias",
                        "Tap a symbol to see what the app recommends for it",
                    ),
                    accent = RadarGold,
                )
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
                Tab.Alerts -> PlaceholderScreen(
                    title = "Alerts",
                    blurb = "Price and indicator alerts that keep firing with the screen off. " +
                        "Presets, or any combination you would set on MT5.",
                    bullets = listOf(
                        "Candle close or intra-candle triggering",
                        "Combine indicators and price: (RSI < 30 AND %K crosses %D) OR price > 200",
                        "MT5 parameters by default, adjustable per alert",
                    ),
                    accent = RadarGold,
                )
                Tab.Journal -> PlaceholderScreen(
                    title = "Journal",
                    blurb = "What alerted, what you did about it, and how it ended. The feedback loop " +
                        "that makes the strategy ranking smarter over time.",
                    bullets = listOf(
                        "Alert history with the chart snapshot at trigger time",
                        "Trade notes: taken / skipped, entry, exit, result",
                        "Per-strategy hit rate, so you can see which setups actually pay you",
                    ),
                    accent = RadarGold,
                )
            }
        }
    }
}
