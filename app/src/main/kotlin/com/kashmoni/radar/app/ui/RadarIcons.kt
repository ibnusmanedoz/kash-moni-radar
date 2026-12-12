package com.kashmoni.radar.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * v2.3 — icons drawn here instead of pulled from an icon library: the app depends on the small
 * material-icons-core set only (material-icons-extended would add megabytes for one glyph).
 * (v2.5.0 removed the Chart tab that the candle icon was drawn for; it is kept for later use.)
 */
object RadarIcons {

    /** Three candles, wick + body each, in a 24×24 viewport. Tinted by whoever draws it. */
    val Candles: ImageVector by lazy {
        ImageVector.Builder(
            name = "Candles",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                // left candle: wick 5–21, body 8.5–17.5
                rect(5.2f, 5f, 6.8f, 21f)
                rect(3.6f, 9f, 8.4f, 17f)
                // middle candle: wick 3–19, body 6–14
                rect(10.7f, 3f, 12.3f, 19f)
                rect(9.1f, 6f, 13.9f, 14f)
                // right candle: wick 6–22, body 9.5–18.5
                rect(16.2f, 6f, 17.8f, 22f)
                rect(14.6f, 9.5f, 19.4f, 18.5f)
            }
        }.build()
    }
}

/** A filled rectangle as four lines and a close. */
private fun androidx.compose.ui.graphics.vector.PathBuilder.rect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    moveTo(left, top)
    lineTo(right, top)
    lineTo(right, bottom)
    lineTo(left, bottom)
    close()
}
