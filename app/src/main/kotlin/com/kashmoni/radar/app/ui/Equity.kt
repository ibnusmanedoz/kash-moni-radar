package com.kashmoni.radar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kashmoni.radar.app.ui.theme.DangerRed
import com.kashmoni.radar.app.ui.theme.OkGreen
import com.kashmoni.radar.app.ui.theme.TextMid
import kotlin.math.max
import kotlin.math.min

/**
 * v1.20 / v2.5 — the backtest's running total in R, trade by trade. Up and to the right = an edge.
 *
 * This is the only drawing left in the app: Radar has no price charts (v2.5 removed the Chart tab,
 * the setup-chart sheet and the plot engine — the user charts in MT5). A backtest's equity line is
 * not a market chart, so it stayed.
 */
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

private fun DrawScope.text(t: String, x: Float, y: Float, c: Color) {
    drawIntoCanvas {
        val p = android.graphics.Paint().apply {
            color = c.toArgb(); textSize = 10.sp.toPx(); isAntiAlias = true
        }
        it.nativeCanvas.drawText(t, x, y, p)
    }
}
