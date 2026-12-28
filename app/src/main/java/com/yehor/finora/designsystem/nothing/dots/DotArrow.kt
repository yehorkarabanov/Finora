package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/** The drawing in units of its own; it is as large as the text around it makes them. */
private const val ARROW_WIDTH = 27f
private const val ARROW_HEIGHT = 9f

/** The shaft: dots that get larger and stronger. */
private const val SHAFT_DOTS = 4
private const val SHAFT_FROM = 1.6f
private const val SHAFT_STEP = 5f

/** The head: its tip and the two dots behind it. */
private const val TIP_AT = 24.8f
private const val TIP_DOT = 1.8f
private const val WING_AT = 21f
private const val WING_AWAY = 2.9f
private const val WING_DOT = 1.5f

/** Dots that grow into an arrow, in the colour of the text around it. It points the way the text runs. Silent. */
@Composable
fun DotArrow(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    val (width, height) = with(LocalDensity.current) { ARROW_WIDTH.sp.toDp() to ARROW_HEIGHT.sp.toDp() }
    Canvas(modifier.size(width, height)) {
        val unit = size.width / ARROW_WIDTH
        fun dot(x: Float, away: Float, radius: Float, alpha: Float = 1f) {
            val along = if (layoutDirection == LayoutDirection.Rtl) ARROW_WIDTH - x else x
            drawCircle(color, radius * unit, Offset(along * unit, size.height / 2 + away * unit), alpha)
        }
        repeat(SHAFT_DOTS) { dot(SHAFT_FROM + it * SHAFT_STEP, 0f, 0.9f + 0.28f * it, 0.4f + 0.2f * it) }
        dot(TIP_AT, 0f, TIP_DOT)
        dot(WING_AT, -WING_AWAY, WING_DOT)
        dot(WING_AT, WING_AWAY, WING_DOT)
    }
}
