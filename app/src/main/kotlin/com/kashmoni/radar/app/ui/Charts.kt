package com.kashmoni.radar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.SignalTeal
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.app.ui.theme.WarnAmber
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.SetupChart
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.market.Timeframe
import com.kashmoni.radar.core.plan.LevelSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * v1.20 — the setup chart: closed candles of the alert's own chart, shaded where its trend held,
 * amber where price sat in its zone, an arrow where the entry fired, and (for a fired alert) the
 * entry / stop / target lines. Drawn by hand: no chart library, no zooming, no drawing tools.
 */
@Composable
fun SetupChartView(chart: SetupChart, buy: Boolean, levels: LevelSet? = null, markTime: Long? = null) {
    val up = OkGreen
    val down = DangerRed
    val side = if (buy) up else down
    val amber = WarnAmber
    val teal = SignalTeal
    val muted = TextMid
    val ink = MaterialTheme.colorScheme.onSurface
    val mark = markTime?.let { chart.indexOf(it) } ?: -1

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(230.dp)) {
            val n = chart.size
            if (n == 0) return@Canvas
            val labelW = 64.dp.toPx()
            val plotW = size.width - labelW
            val bw = plotW / n
            var hi = chart.candles.maxOf { it.high }
            var lo = chart.candles.minOf { it.low }
            if (levels != null) {
                hi = max(hi, max(levels.target, levels.stop)); lo = min(lo, min(levels.target, levels.stop))
            }
            val pad = (hi - lo) * 0.06 + 1e-12
            hi += pad; lo -= pad
            fun y(p: Double) = ((hi - p) / (hi - lo) * size.height).toFloat()
            fun x(i: Int) = i * bw + bw / 2

            // 1) trend held → soft shading; 2) in the zone → amber column + strip at the bottom
            for (i in 0 until n) {
                if (chart.trend?.get(i) == true) drawRect(side.copy(alpha = 0.08f), Offset(i * bw, 0f), Size(bw, size.height))
                if (chart.zone?.get(i) == true) {
                    drawRect(amber.copy(alpha = 0.14f), Offset(i * bw, 0f), Size(bw, size.height))
                    drawRect(amber, Offset(i * bw, size.height - 4.dp.toPx()), Size(bw, 4.dp.toPx()))
                }
            }
            if (mark >= 0) drawLine(muted, Offset(x(mark), 0f), Offset(x(mark), size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))

            // candles
            for ((i, k) in chart.candles.withIndex()) {
                val c = if (k.close >= k.open) up else down
                drawLine(c, Offset(x(i), y(k.high)), Offset(x(i), y(k.low)), max(1f, bw * 0.12f))
                val top = y(max(k.open, k.close)); val bot = y(min(k.open, k.close))
                drawRect(c, Offset(i * bw + bw * 0.18f, top), Size(bw * 0.64f, max(1f, bot - top)))
            }
            // entries the alert's rules fired on
            for (i in 0 until n) if (chart.signals[i]) {
                val k = chart.candles[i]
                val tip = if (buy) y(k.low) + 6.dp.toPx() else y(k.high) - 6.dp.toPx()
                val dir = if (buy) 1 else -1
                val s = 5.dp.toPx()
                val p = Path().apply {
                    moveTo(x(i), tip); lineTo(x(i) - s, tip + dir * s * 1.6f); lineTo(x(i) + s, tip + dir * s * 1.6f); close()
                }
                drawPath(p, teal)
            }

            // levels: from the alert's bar to the right edge, labelled on the right
            fun level(p: Double, c: Color, label: String) {
                val from = if (mark >= 0) x(mark) else 0f
                drawLine(c, Offset(from, y(p)), Offset(plotW, y(p)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
                text(label, plotW + 4.dp.toPx(), y(p) + 4.dp.toPx(), c)
            }
            if (levels != null) {
                val risk = kotlin.math.abs(levels.entry - levels.stop)
                val rr = if (risk > 0) kotlin.math.abs(levels.target - levels.entry) / risk else 0.0
                level(levels.target, up, "TP +%.1fR".format(rr))
                level(levels.entry, ink, "Entry")
                level(levels.stop, down, "SL −1R")
            } else {
                val last = chart.candles.last().close
                text(Condition.fmt(last), plotW + 4.dp.toPx(), y(last) + 4.dp.toPx(), muted)
            }
            text(Condition.fmt(hi - pad), plotW + 4.dp.toPx(), 12.dp.toPx(), muted)
            text(Condition.fmt(lo + pad), plotW + 4.dp.toPx(), size.height - 8.dp.toPx(), muted)
        }

        val k = chart.stochK
        val d = chart.stochD
        if (k != null && d != null) {
            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                val n = k.size
                if (n == 0) return@Canvas
                val plotW = size.width - 64.dp.toPx()
                val bw = plotW / n
                fun y(v: Double) = ((100 - v) / 100 * size.height).toFloat()
                for (lvl in listOf(chart.oversold, chart.overbought)) {
                    drawLine(muted, Offset(0f, y(lvl)), Offset(plotW, y(lvl)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    text("%.0f".format(lvl), plotW + 4.dp.toPx(), y(lvl) + 4.dp.toPx(), muted)
                }
                line(k, bw, ::y, teal)
                line(d, bw, ::y, amber)
            }
        }

        // the legend says what each mark means, in the alert's own words
        Column(Modifier.padding(top = 2.dp)) {
            chart.trendLabel?.let { Legend(side.copy(alpha = 0.35f), "Shaded: $it") }
            chart.zoneLabel?.let { Legend(amber, "Amber: price in the $it zone") }
            Legend(teal, "▲ the alert's rules were all true on that candle")
            if (k != null) Legend(teal, "${chart.stochLabel ?: "Stochastic"}: teal %K, amber %D")
            if (levels != null) Legend(muted, "Dashed line: the candle this alert fired on")
        }
    }
}

private fun DrawScope.text(t: String, x: Float, y: Float, c: Color) {
    drawIntoCanvas {
        val p = android.graphics.Paint().apply {
            color = c.toArgb(); textSize = 10.sp.toPx(); isAntiAlias = true
        }
        it.nativeCanvas.drawText(t, x, y, p)
    }
}

private fun DrawScope.line(v: DoubleArray, bw: Float, y: (Double) -> Float, c: Color) {
    val p = Path()
    var started = false
    for (i in v.indices) {
        if (v[i].isNaN()) continue
        val px = i * bw + bw / 2
        if (!started) { p.moveTo(px, y(v[i])); started = true } else p.lineTo(px, y(v[i]))
    }
    drawPath(p, c, style = Stroke(1.5.dp.toPx()))
}

@Composable
private fun Legend(c: Color, t: String) {
    Row {
        Text("■ ", color = c, fontSize = 11.sp)
        Text(t, fontSize = 11.sp, color = TextMid)
    }
}

/** v1.20 — the backtest's running total in R, trade by trade. Up and to the right = an edge. */
@Composable
fun EquityCurve(curve: List<Double>) {
    if (curve.size < 2) return
    val up = OkGreen
    val down = DangerRed
    val muted = TextMid
    val pts = listOf(0.0) + curve
    Column {
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val hi = max(pts.maxOf { it }, 0.5); val lo = min(pts.minOf { it }, -0.5)
            val w = size.width - 52.dp.toPx()
            fun y(v: Double) = ((hi - v) / (hi - lo) * size.height).toFloat()
            fun x(i: Int) = i * w / (pts.size - 1)
            drawLine(muted, Offset(0f, y(0.0)), Offset(w, y(0.0)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val p = Path().apply { moveTo(x(0), y(pts[0])); for (i in 1 until pts.size) lineTo(x(i), y(pts[i])) }
            drawPath(p, if (pts.last() >= 0) up else down, style = Stroke(2.dp.toPx()))
            text("%+.1fR".format(pts.last()), w + 4.dp.toPx(), y(pts.last()) + 4.dp.toPx(), if (pts.last() >= 0) up else down)
            text("0", w + 4.dp.toPx(), y(0.0) + 4.dp.toPx(), muted)
        }
        Text("Running total in R after each of ${curve.size} trades. A steady climb beats one lucky spike.", fontSize = 11.sp, color = TextMid)
    }
}

/**
 * v1.20 — loads the chart for [symbol] on [tfMin] (closed candles, with the trend timeframe the
 * rules read) and shows it in a dialog.
 */
@Composable
fun ChartSheet(
    title: String,
    symbol: String,
    tfMin: Int,
    conditions: List<Condition>,
    buy: Boolean,
    levels: LevelSet? = null,
    markTime: Long? = null,
    onDismiss: () -> Unit,
) {
    // v2.0: the setup chart is part of Pro
    if (!Radar.isPro.collectAsState().value) {
        LaunchedEffect(Unit) { Radar.requirePro("The setup chart"); onDismiss() }
        return
    }
    var chart by remember { mutableStateOf<SetupChart?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(symbol, tfMin, conditions) {
        try {
            val inst = Instruments.resolve(symbol) ?: error("Unknown market $symbol")
            val base = Radar.market.candles(inst, tfMin, limit = 300).closedOnly()
            val higher = conditions.flatMap { it.higherTimeframes() }.filter { it > tfMin }.toSet()
                .mapNotNull { m -> runCatching { m to Radar.market.candles(inst, m, limit = 300).closedOnly() }.getOrNull() }.toMap()
            val s = base.withHigher(higher)
            chart = withContext(Dispatchers.Default) { SetupChart.of(s, conditions) }
        } catch (e: Exception) {
            problem = e.message ?: "Feed unreachable"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 10.dp),
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                Text("$symbol · ${Timeframe.of(tfMin).label} · closed candles", fontSize = 12.sp, color = TextMid)
                val c = chart
                when {
                    problem != null -> Text("Couldn't load the chart: $problem", color = WarnAmber, fontSize = 13.sp)
                    c == null -> CircularProgressIndicator(Modifier.padding(24.dp))
                    else -> SetupChartView(c, buy, levels, markTime)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
