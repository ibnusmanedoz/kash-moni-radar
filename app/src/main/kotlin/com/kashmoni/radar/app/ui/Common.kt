package com.kashmoni.radar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.ui.theme.Subtle
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.alert.Condition
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A quiet, flat section: small muted heading + content on a soft background. [accent] tints only
 * the heading's dot so screens can still signal state without heavy colour.
 */
@Composable
fun SectionCard(
    title: String? = null,
    accent: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Subtle)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (accent != Color.Unspecified) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextMid)
            }
        }
        content()
    }
}

/** Small tag: coloured text on a faint tint of the same colour. */
@Composable
fun Pill(text: String, color: Color) {
    Text(
        text,
        fontSize = 11.sp,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Big screen heading used at the top of each tab. */
@Composable
fun ScreenTitle(text: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = TextMid)
    }
}

/** A row of single-choice chips. */
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { opt ->
            FilterChip(selected = opt == selected, onClick = { onSelect(opt) }, label = { Text(label(opt)) })
        }
    }
}

/** Extra screens that hang off Settings (gear icon) instead of the bottom bar. */
enum class RadarTool { PLAN, NEWS, BACKUP, SCAN }

/**
 * v1.13 — what the Trade plan opens with when it's started from a market, a Decide pick or a fired
 * alert. [entry]/[stop] null = let the plan fill them from the live price and a swing stop.
 */
data class PlanSeed(
    val symbol: String,
    val tfMin: Int = 15,
    val buy: Boolean = true,
    val entry: Double? = null,
    val stop: Double? = null,
    val targetR: Double? = null,
)

/** Number input that keeps whatever the user is typing and only reports valid numbers.
 *  [key] re-seeds the text: change it when the screen fills the field in for the user.
 */
@Composable
fun NumberField(
    label: String,
    value: Double,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier,
    key: Any = label,
) {
    var text by remember(key) { mutableStateOf(if (value.isNaN()) "" else Condition.fmt(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            t.replace(',', '.').toDoubleOrNull()?.let(onValue)
        },
        label = { Text(label) },
        singleLine = true,
        isError = text.isNotEmpty() && text.replace(',', '.').toDoubleOrNull() == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
fun IntField(label: String, value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier, min: Int = 1) {
    var text by remember(label) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            t.toIntOrNull()?.takeIf { it >= min }?.let(onValue)
        },
        label = { Text(label) },
        singleLine = true,
        isError = text.toIntOrNull()?.let { it < min } ?: true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
fun Hint(text: String) {
    Text(text, fontSize = 12.sp, lineHeight = 16.sp, color = TextMid)
}

private val timeFmt = DateTimeFormatter.ofPattern("dd MMM HH:mm").withZone(ZoneId.systemDefault())
private val clockFmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

fun formatTime(epochSec: Long): String = if (epochSec <= 0) "—" else timeFmt.format(Instant.ofEpochSecond(epochSec))
fun formatClock(epochSec: Long): String = if (epochSec <= 0) "—" else clockFmt.format(Instant.ofEpochSecond(epochSec))

fun fmtOrDash(v: Double?, digits: Int = 2): String = if (v == null) "—" else "%.${digits}f".format(v)
fun fmtPrice(v: Double?): String = if (v == null) "—" else Condition.fmt(v)
