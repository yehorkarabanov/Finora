package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.nothing.DOT_STEP
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** A dot of a drawing in units of its own. [late] is when it lights up: 0 with the first dots, 1 with the last. */
internal data class PlacedDot(val x: Float, val y: Float, val radius: Float, val alpha: Float, val red: Boolean = false, val late: Float = 0f)

private const val SALUTE_WIDTH = 280f
private const val SALUTE_HEIGHT = 230f

/** Dots of a ray, counted from the middle of its burst; the first is left out. */
private val RayDots = 2..7

/** Dots that fly apart from [x], [y]: larger and stronger outwards, every second ray shorter, all of them sinking a little. */
private fun burst(x: Float, y: Float, reach: Float, rays: Int, alpha: Float, turn: Float = 0f, red: Boolean = false): List<PlacedDot> =
    (0 until rays).flatMap { ray ->
        val angle = (ray + turn) / rays * 2 * PI.toFloat()
        val length = if (ray % 2 == 1) 0.72f * reach else reach
        RayDots.map { dot ->
            val part = dot / 7f
            val away = length * part
            PlacedDot(
                x = x + away * cos(angle),
                y = y + away * sin(angle) + 0.0009f * away * away,
                radius = 0.8f + 2.7f * part * part,
                alpha = alpha * (0.18f + 0.82f * part),
                red = red,
                // The bursts do not go off together: the large one is the first.
                late = (0.7f * (dot - RayDots.first) / (RayDots.last - RayDots.first) + 0.6f * turn).coerceAtMost(1f),
            )
        }
    }

/** Three bursts in 280 by 230, the smallest of them red. */
internal fun saluteDots(): List<PlacedDot> =
    burst(160f, 92f, 84f, 20, 1f) + burst(40f, 150f, 36f, 12, 0.5f, turn = 0.5f) + burst(232f, 196f, 30f, 10, 0.95f, turn = 0.3f, red = true)

/** The circle in a cloud, and how far from its middle the light of the cloud begins, is full, starts to fade, and is gone. */
private const val CLOUD_INNER = 37f
private const val LIGHT_FROM = 38f
private const val LIGHT_FULL = 53f
private const val LIGHT_FADES = 47f
private const val LIGHT_GONE = 100f

/** A dot of a cloud with less light than this is not drawn. */
private const val LEAST_LIGHT = 0.03f

/** How lit a cloud is [away] from its middle: little at its circle, so that no dot touches it, most a bit further off, then less and less. */
internal fun cloudLight(away: Float): Float =
    smooth((away - LIGHT_FROM) / (LIGHT_FULL - LIGHT_FROM)) * (1f - smooth((away - LIGHT_FADES) / (LIGHT_GONE - LIGHT_FADES)))

private fun smooth(part: Float): Float = part.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/**
 * A cloud of [size] around a circle: the dots of the page itself, lit up, and smaller, fainter ones in the middle of every four.
 * A dot of the page is at [firstX], [firstY], which can be outside. It is worked out while a page scrolls, so nothing is made for it.
 */
internal inline fun forEachCloudDot(size: Float, firstX: Float, firstY: Float, draw: (x: Float, y: Float, radius: Float, alpha: Float, late: Float) -> Unit) {
    // Half a step at a time: even ones are dots of the page, odd ones are between them.
    val half = DOT_STEP / 2
    val startX = firstX.mod(DOT_STEP) - DOT_STEP
    val startY = firstY.mod(DOT_STEP) - DOT_STEP
    val count = (size / half).toInt() + 3
    for (row in 0 until count) for (column in row % 2 until count step 2) {
        val x = startX + column * half
        val y = startY + row * half
        if (x < 0f || y < 0f || x > size || y > size) continue
        val away = hypot(x - size / 2, y - size / 2)
        val light = cloudLight(away)
        if (light < LEAST_LIGHT) continue
        val late = ((away - CLOUD_INNER) / (size / 2 - CLOUD_INNER)).coerceIn(0f, 1f)
        if (row % 2 == 0) draw(x, y, 1.2f + 2.2f * light, minOf(0.95f, 0.12f + 0.86f * light), late)
        else draw(x, y, 1.55f * light, 0.64f * light, late)
    }
}

/** An arch, round above and growing to the bottom, with a red sun. */
internal fun archDots(width: Float, height: Float, step: Float = 9f): List<PlacedDot> {
    val round = width / 2
    // The sun stands between the dots, so that it is even on all sides.
    val sunX = (width * 0.69f / step).roundToInt() * step
    val sunY = (height * 0.33f / step).roundToInt() * step
    val sun = ((width * 0.215f / step).roundToInt() + 0.1f) * step
    return grid(width, height, step).mapNotNull { (x, y) ->
        val down = y / height
        when {
            hypot(x - sunX, y - sunY) < sun -> PlacedDot(x, y, 0.36f * step, alpha = 1f, red = true, late = 1f - down)
            y < round && hypot(x - round, y - round) > round - 2 -> null
            else -> PlacedDot(x, y, 0.7f + 0.5f * down + 2.9f * down * down, alpha = 0.42f, late = 1f - down)
        }
    }
}

/** Middles of the squares of [step] in [width] by [height]. */
private fun grid(width: Float, height: Float, step: Float): List<Pair<Float, Float>> =
    middles(height, step).flatMap { y -> middles(width, step).map { x -> x to y } }

private fun middles(length: Float, step: Float): List<Float> = List(ceil(length / step - 0.5f).toInt()) { (it + 0.5f) * step }

/** The key of a drawing that never changes. */
private const val ALWAYS = 1

private fun DrawScope.placed(dots: List<PlacedDot>, unit: Float, appear: DotsAppear<Int>, color: Color, red: Color) = dots.forEach { dot ->
    val light = appear.light(dot.late)
    if (light > 0f) drawCircle(if (dot.red) red else color, dot.radius * unit * grown(light), Offset(dot.x, dot.y) * unit, dot.alpha * light)
}

/** A salute of dots for a list that is still empty, 280 by 230dp or as large as there is room. Says nothing to a screen reader. */
@Composable
fun Salute(modifier: Modifier = Modifier) {
    if (!hasDots()) return
    val color = MaterialTheme.colorScheme.onSurface
    val red = MaterialTheme.mark
    val dots = remember { saluteDots() }
    val appear = rememberDotsAppear(ALWAYS)
    Canvas(modifier.sizeIn(maxWidth = SALUTE_WIDTH.dp, maxHeight = SALUTE_HEIGHT.dp).aspectRatio(SALUTE_WIDTH / SALUTE_HEIGHT)) {
        placed(dots, size.width / SALUTE_WIDTH, appear, color, red)
    }
}

private const val CLOUD_SIZE = 188f

/**
 * [content], a circle of 74dp, in a cloud of dots in its [color]. On a page they are the dots of the page around it, also while
 * it scrolls. Another colour spreads through them from the circle ([DotRecolour]).
 */
@Composable
fun DotCloud(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (!hasDots()) {
        Box(modifier, contentAlignment = Alignment.Center) { content() }
        return
    }
    val onPage = !LocalOnSheet.current
    // Read only while drawing: scrolling composes nothing.
    var at by remember { mutableStateOf(Offset.Zero) }
    val appear = rememberDotsAppear(ALWAYS)
    val recolour = rememberDotRecolour(color, appear)
    Box(
        modifier
            .size(CLOUD_SIZE.dp)
            .then(if (onPage) Modifier.onGloballyPositioned { at = it.positionInWindow() } else Modifier)
            .drawBehind {
                // A sheet has no dots to follow: there the circle is in the middle of four.
                val first = if (onPage) Offset(DOT_STEP / 2, DOT_STEP / 2) - at / density else Offset(CLOUD_SIZE + DOT_STEP, CLOUD_SIZE + DOT_STEP) / 2f
                forEachCloudDot(CLOUD_SIZE, first.x, first.y) { x, y, radius, alpha, late ->
                    val light = appear.light(late)
                    if (light > 0f) drawCircle(recolour.color(late), radius * grown(light) * recolour.swell(late) * density, Offset(x, y) * density, alpha * light)
                }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** An arch of dots with a red sun, as large as [modifier] makes it: what somebody stands in front of. It lights up from the ground. */
@Composable
fun DotArch(modifier: Modifier = Modifier) {
    if (!hasDots()) return
    val color = MaterialTheme.colorScheme.onSurface
    val red = MaterialTheme.mark
    val appear = rememberDotsAppear(ALWAYS)
    Spacer(
        modifier.drawWithCache {
            val dots = archDots(size.width / density, size.height / density)
            onDrawBehind { placed(dots, density, appear, color, red) }
        },
    )
}
