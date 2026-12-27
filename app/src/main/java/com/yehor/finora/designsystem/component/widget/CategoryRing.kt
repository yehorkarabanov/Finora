package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.doneDots
import com.yehor.finora.designsystem.dots.rememberDotsAppear
import com.yehor.finora.designsystem.dots.turning
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val OUTER_DOTS = 34
private const val INNER_DOTS = 26

/** The ring with all its dots. */
private val RingSize = 72.dp

/** From the middle to the dots of the two rings. */
private val OuterRadius = 31.dp

/** The inner one leaves the same room between its dots. */
private val InnerRadius = 23.dp

/** Radius of a dot. */
private val RingDot = 2.5.dp

/** Lit dots of the outer and the inner ring for a share: together exact to a dot, none only for 0 and all only for 100. */
internal fun ringDots(percent: Int): Pair<Int, Int> {
    val all = OUTER_DOTS + INNER_DOTS
    val lit = doneDots(percent, 100, all)
    val outer = (lit * OUTER_DOTS / all.toFloat()).roundToInt()
    return outer to lit - outer
}

/** Two rings of dots lit in [color] for a share, clockwise from the top. Silent: a text beside it says the same. */
@Composable
fun CategoryRing(percent: Int, color: Color, modifier: Modifier = Modifier) {
    val unlit = MaterialTheme.colorScheme.onSurface.copy(alpha = FinoraAlpha.SOFT)
    val appear = rememberDotsAppear(ringDots(percent), pace = FinoraMotion.Dots.Widget)
    Spacer(
        modifier.size(RingSize).drawBehind {
            fun ring(dots: Int, radius: Dp, before: Int, now: Int) = drawRing(dots, radius) { dot ->
                lerp(unlit, color, turning(dot < before, dot < now, appear.light(dot.toFloat() / dots)))
            }
            ring(OUTER_DOTS, OuterRadius, appear.before?.first ?: 0, appear.shown.first)
            ring(INNER_DOTS, InnerRadius, appear.before?.second ?: 0, appear.shown.second)
        },
    )
}

private inline fun DrawScope.drawRing(dots: Int, radius: Dp, color: (dot: Int) -> Color) = repeat(dots) { dot ->
    val angle = 2 * PI.toFloat() * dot / dots - PI.toFloat() / 2
    drawCircle(color(dot), RingDot.toPx(), center + Offset(cos(angle), sin(angle)) * radius.toPx())
}
