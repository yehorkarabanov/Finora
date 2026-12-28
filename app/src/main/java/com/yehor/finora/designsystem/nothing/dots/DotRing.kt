package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.theme.nothing.Dots
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val RING_DOTS = 18

/** How many of [dots] are lit when [done] of [all] is done: none only for nothing, all only for everything. */
internal fun doneDots(done: Int, all: Int, dots: Int): Int = when {
    done <= 0 || all <= 0 -> 0
    done >= all -> dots
    else -> (done.toFloat() / all * dots).roundToInt().coerceIn(1, dots - 1)
}

/** [content] in a ring of dots, clockwise from the top: lit for [done] of [all]. Silent: a text beside it says the same. */
@Composable
fun ShareRing(done: Int, all: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val lit = MaterialTheme.colorScheme.onSurface
    val open = MaterialTheme.colorScheme.onSurfaceVariant
    val appear = rememberDotsAppear(doneDots(done, all, RING_DOTS))
    Box(
        modifier.size(Dots.Ring.Size).drawBehind {
            repeat(RING_DOTS) { dot ->
                val light = turning(dot < (appear.before ?: 0), dot < appear.shown, appear.light(dot.toFloat() / RING_DOTS))
                val angle = 2 * PI.toFloat() * dot / RING_DOTS - PI.toFloat() / 2
                drawCircle(
                    lerp(open, lit, light),
                    lerp(Dots.Ring.Open, Dots.Ring.Done, light).toPx(),
                    center + Offset(cos(angle), sin(angle)) * Dots.Ring.Radius.toPx(),
                    lerp(Dots.Ring.OPEN_ALPHA, 1f, light),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}
