package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import com.yehor.finora.designsystem.component.layout.LocalPagePlace
import com.yehor.finora.designsystem.component.layout.isLowScreen
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.nothing.DOT_STEP
import com.yehor.finora.designsystem.theme.nothing.Dots
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor

/*
 * The tick, in dp from its middle, which is a dot of the page. Its ends and its corner are dots of the page too; between them
 * its own dots stand a little closer than those.
 */
private val TickStart = Offset(-3 * DOT_STEP, 0f)
private val TickCorner = Offset(-DOT_STEP, 2 * DOT_STEP)
private val TickEnd = Offset(3 * DOT_STEP, -2 * DOT_STEP)
private const val SHORT_STEPS = 3
private const val LONG_STEPS = 6
private const val TICK_RADIUS = 4.7f

/** The wave: the dots of the page from [HALO_NEAR] to [HALO_FAR] dp away from the tick, weaker the further they are. */
private const val HALO_NEAR = 14f
private const val HALO_FAR = 135f
private const val HALO_WIDTH = 70f
private const val HALO_ALPHA = 0.34f
private const val HALO_RADIUS = 1f
private const val HALO_GROWS = 0.9f

/** The wave is brightest at this part of its time, and this much of it stays. */
private const val HALO_PEAK = 0.35f
private const val HALO_REST = 0.1f

/** The ten dots of the tick in the order they light up. */
internal fun tickDots(): List<Offset> =
    (0 until SHORT_STEPS).map { TickStart + (TickCorner - TickStart) * (it / SHORT_STEPS.toFloat()) } +
        (0..LONG_STEPS).map { TickCorner + (TickEnd - TickCorner) * (it / LONG_STEPS.toFloat()) }

/** A dot of the page around the tick, [away] dp from it. */
internal class HaloDot(val at: Offset, val away: Float) {
    private val strength = ((away - HALO_NEAR) / HALO_WIDTH).let { exp(-it * it) }
    val radius: Float = HALO_RADIUS + HALO_GROWS * strength
    val alpha: Float = HALO_ALPHA * strength
}

/** The dots of the page that the wave goes through. Those next to the tick are left alone. */
internal fun haloDots(): List<HaloDot> {
    val columns = ceil((TickEnd.x + HALO_FAR) / DOT_STEP).toInt()
    val rows = ceil((TickCorner.y + HALO_FAR) / DOT_STEP).toInt()
    return (-rows..rows).flatMap { row -> (-columns..columns).map { Offset(it * DOT_STEP, row * DOT_STEP) } }
        .map { HaloDot(it, minOf(distance(it, TickStart, TickCorner), distance(it, TickCorner, TickEnd))) }
        .filter { it.away in HALO_NEAR..HALO_FAR }
}

/** From [at] to the line between [from] and [to]. */
private fun distance(at: Offset, from: Offset, to: Offset): Float {
    val line = to - from
    val part = (((at - from).x * line.x + (at - from).y * line.y) / line.getDistanceSquared()).coerceIn(0f, 1f)
    return (at - (from + line * part)).getDistance()
}

/** How lit the dot [index] of the tick is, [ms] after the start. */
internal fun tickLight(index: Int, ms: Float): Float = eased(ms - index * FinoraMotion.Dots.TICK_STEP_MS, FinoraMotion.Dots.Tick.lightMs)

/** How much of its light a dot [away] from the tick has, [ms] after the start: it comes on, and a tenth stays. */
internal fun haloLight(away: Float, ms: Float): Float {
    val part = ((ms - FinoraMotion.Dots.HALO_FROM_MS - away * FinoraMotion.Dots.HALO_MS_PER_DP) / FinoraMotion.Dots.HALO_MS).coerceIn(0f, 1f)
    return if (part < HALO_PEAK) EaseInOut.transform(part / HALO_PEAK)
    else 1f - (1f - HALO_REST) * EaseInOut.transform((part - HALO_PEAK) / (1f - HALO_PEAK))
}

/** The dot of a grid [step] px wide that is closest to [at], along one axis. */
internal fun nearestDot(at: Float, step: Float): Float = (floor(at / step) + 0.5f) * step

/**
 * A tick of ten dots for a page where nothing is left to do. It lights up once, and one soft wave goes out from it through
 * the dots of the page itself, also past its own bounds. It stands on the closest dot of the page; [scrolled] is how far
 * the content around has been scrolled, in px, so that it does not look for another one then. Says nothing to a screen reader.
 */
@Composable
internal fun DotTick(modifier: Modifier = Modifier, scrolled: () -> Int = { 0 }) {
    val color = MaterialTheme.colorScheme.onSurface
    val step = DOT_STEP * LocalDensity.current.density
    val page = LocalPagePlace.current
    val tick = remember { tickDots() }
    val halo = remember { haloDots() }
    val appear = rememberDotsAppear(true, pace = FinoraMotion.Dots.Tick)
    var toDot by remember { mutableStateOf(Offset.Zero) }
    Spacer(
        modifier
            .fillMaxWidth()
            .height(if (isLowScreen()) Dots.Tick.LowRoom else Dots.Tick.Room)
            .onGloballyPositioned { place ->
                val middle = place.placeIn(page?.coordinates) + place.size.toSize().center + Offset(0f, scrolled().toFloat())
                toDot = Offset(nearestDot(middle.x, step), nearestDot(middle.y, step)) - middle
            }
            .drawBehind {
                val ms = if (appear.still) appear.pace.wholeMs.toFloat() else appear.clock.value
                val middle = center + toDot
                halo.forEach { dot ->
                    val light = haloLight(dot.away, ms)
                    if (light > 0f) drawCircle(color, dot.radius * density, middle + dot.at * density, dot.alpha * light)
                }
                tick.forEachIndexed { index, at ->
                    val light = tickLight(index, ms)
                    if (light > 0f) drawCircle(color, TICK_RADIUS * density, middle + at * density, light)
                }
            },
    )
}

/** A page on its way in is not where its dots will be, so what counts is the place in the page. */
private fun LayoutCoordinates.placeIn(page: LayoutCoordinates?): Offset =
    if (page != null && page.isAttached) page.localPositionOf(this, Offset.Zero) else positionInWindow()
