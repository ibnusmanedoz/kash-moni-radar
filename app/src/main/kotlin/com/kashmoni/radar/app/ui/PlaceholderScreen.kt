package com.kashmoni.radar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.ui.theme.TextMid

/** Screen shell used by the tabs that are still being built. */
@Composable
fun PlaceholderScreen(
    title: String,
    blurb: String,
    bullets: List<String>,
    accent: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(blurb, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onBackground)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("WHAT THIS SCREEN WILL DO", style = MaterialTheme.typography.labelSmall, color = accent)
                bullets.forEach { line ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text("·", fontSize = 15.sp, color = accent)
                        Spacer(Modifier.width(8.dp))
                        Text(line, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }

        Text(
            text = "Coming in a later milestone — the spec for it is already written.",
            fontSize = 12.sp,
            color = TextMid,
            fontWeight = FontWeight.Normal,
        )
    }
}
