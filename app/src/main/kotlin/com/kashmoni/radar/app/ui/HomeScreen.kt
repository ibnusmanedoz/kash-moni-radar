package com.kashmoni.radar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.ui.theme.MonoNumber
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.RadarGold
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.indicators.Atr
import com.kashmoni.radar.core.indicators.MovingAverage
import com.kashmoni.radar.core.indicators.Rsi
import com.kashmoni.radar.core.indicators.Series
import com.kashmoni.radar.core.model.CandleSeries
import com.kashmoni.radar.data.SampleTape

/** What the core engine says about the built-in sample tape. Proves :core and :data are wired in. */
private class EngineReadout(
    val bars: Int,
    val close: Double,
    val rsi: Double,
    val ema: Double,
    val atr: Double,
    val bias: String,
) {
    companion object {
        fun from(series: CandleSeries): EngineReadout {
            val rsi = Series.lastDefined(Rsi.compute(series.closes, 14)) ?: Double.NaN
            val ema = Series.lastDefined(MovingAverage.ema(series.closes, 20)) ?: Double.NaN
            val atr = Series.lastDefined(Atr.compute(series.highs, series.lows, series.closes, 14)) ?: Double.NaN
            val close = series.last()?.close ?: Double.NaN
            val bias = when {
                rsi.isNaN() || ema.isNaN() -> "warming up"
                rsi >= 55.0 && close > ema -> "bullish bias"
                rsi <= 45.0 && close < ema -> "bearish bias"
                else -> "range / no edge"
            }
            return EngineReadout(series.size, close, rsi, ema, atr, bias)
        }
    }
}

@Composable
fun HomeScreen() {
    val readout = remember { EngineReadout.from(CandleSeries("SAMPLE", 5, SampleTape.candles())) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ENGINE CHECK", style = MaterialTheme.typography.labelSmall, color = RadarGold)
                    Spacer(Modifier.width(8.dp))
                    Text(":core + :data", fontSize = 11.sp, color = TextMid)
                }
                Text(
                    text = "The MT5-parity indicator engine is live in this build.",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Computed on a built-in sample tape — no network needed yet. These exact " +
                        "numbers are locked down by core's MT5 parity test.",
                    fontSize = 12.sp,
                    color = TextMid,
                )
                Spacer(Modifier.height(2.dp))
                MetricRow("bars", readout.bars.toString())
                MetricRow("close", fmt(readout.close))
                MetricRow("RSI(14)", fmt(readout.rsi))
                MetricRow("EMA(20)", fmt(readout.ema))
                MetricRow("ATR(14)", fmt(readout.atr))
                BiasChip(readout.bias)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("READY IN THIS BUILD", style = MaterialTheme.typography.labelSmall, color = SignalTeal)
                Bullet("MT5-parity core: SMA / EMA / SMMA / LWMA, Wilder RSI and ATR")
                Bullet("Applied-price support (close, open, high, low, median, typical, weighted)")
                Bullet("The 14-strategy catalog, machine-readable and validated")
                Bullet("Five-tab shell, dark theme, radar icon set — installs as its own app")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = RadarGold)
                Bullet("The rest of the indicator set: Stochastic, MACD, ADX, Bollinger, SuperTrend")
                Bullet("Live candles for crypto, forex, metals and synthetics")
                Bullet("Alerts that fire with the screen off")
                Bullet("The Decide screen: which strategy fits this market, right now")
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = TextMid)
        Text(value, style = MonoNumber)
    }
}

@Composable
private fun BiasChip(bias: String) {
    val color = when (bias) {
        "bullish bias" -> OkGreen
        "bearish bias" -> MaterialTheme.colorScheme.error
        "range / no edge" -> WarnAmber
        else -> TextMid
    }
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(bias.uppercase(), fontSize = 11.sp, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Bullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("·", fontSize = 15.sp, color = RadarGold)
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun fmt(v: Double): String = if (v.isNaN()) "—" else String.format("%.2f", v)
