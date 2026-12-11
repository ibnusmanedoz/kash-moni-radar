package com.kashmoni.radar.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.billing.Billing
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** What Pro adds — the same list everywhere (Pro sheet, Settings, store listing). */
val PRO_FEATURES = listOf(
    "Server alerts to Telegram — on time, phone off, no battery",
    "Unlimited alerts (free: ${Radar.FREE_ALERTS} at a time)",
    "Unlimited backtests (free: ${Radar.FREE_BACKTESTS} a day)",
    "\"Getting ready\" — setups one step from an alert",
    "The setup chart — see exactly why an alert fired",
)

/** v2.0 — the Pro sheet, shown when a free limit is reached or from Settings. */
@Composable
fun ProSheet(reason: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val price by Billing.price.collectAsState()
    val pro by Radar.isPro.collectAsState()
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pro) "You have Radar Pro ✓" else "Radar Pro", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!pro && reason.isNotBlank()) Text(reason, fontSize = 14.sp)
                for (f in PRO_FEATURES) Text("✓ $f", fontSize = 13.sp, color = OkGreen)
                if (!pro) {
                    Text(
                        (price?.let { "$it a month" } ?: "Monthly subscription") + " · cancel any time in Google Play",
                        fontSize = 13.sp,
                        color = TextMid,
                    )
                }
                problem?.let { Text(it, fontSize = 12.sp, color = WarnAmber) }
                Text("Tools for your own analysis — not financial advice.", fontSize = 11.sp, color = TextMid)
            }
        },
        confirmButton = {
            if (pro) {
                TextButton(onClick = onDismiss) { Text("Close") }
            } else {
                Button(
                    onClick = {
                        val a = context.findActivity()
                        problem = if (a == null) "Couldn't open Google Play." else Billing.buy(a)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Get Pro") }
            }
        },
        dismissButton = {
            if (!pro) {
                TextButton(onClick = { Billing.refresh(); onDismiss() }) { Text("Restore / not now") }
            }
        },
    )
}
