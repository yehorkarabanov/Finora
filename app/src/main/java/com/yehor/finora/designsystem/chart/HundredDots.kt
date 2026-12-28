package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import com.yehor.finora.designsystem.dots.DotSweep
import com.yehor.finora.designsystem.dots.grown
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.playUntilTouch
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.nothing.Dots

/** 25 columns of 4, filled column by column. */
private const val DOTS = 100
private const val COLUMNS = 25
private const val ROWS = 4

private val DrawnWidth = Dots.Field.Step * (COLUMNS - 1) + Dots.Field.Dot * 2
private val DrawnHeight = Dots.Field.Step * (ROWS - 1) + Dots.Field.Dot * 2

/**
 * How many of a hundred dots each of [weights] gets: a hundred in all, or none when nothing has a weight. Every part gets
 * its whole percents; the dots left over go to the largest remainders, the earlier part first.
 */
internal fun hundredDots(weights: List<Float>): List<Int> {
    val clean = weights.map { if (it > 0f && it.isFinite()) it.toDouble() else 0.0 }
    val total = clean.sum()
    if (total <= 0.0) return List(weights.size) { 0 }
    val shares = clean.map { it / total * DOTS }
    val dots = shares.map { it.toInt() }.toIntArray()
    // sortedBy keeps the order of equal remainders.
    shares.indices.sortedByDescending { shares[it] - dots[it] }.take(DOTS - dots.sum()).forEach { dots[it]++ }
    return dots.toList()
}

/** The colours of the field, dot by dot; empty when there is nothing to split. */
internal fun dotField(parts: List<Pair<Float, Color>>): List<Color> =
    hundredDots(parts.map { it.first }).flatMapIndexed { index, count -> List(count) { parts[index].second } }

/** A split as one field of a hundred dots, a percent each. [parts] are read only while drawing. */
@Composable
internal fun HundredDots(parts: () -> List<Pair<Float, Color>>, modifier: Modifier) = DotFieldCanvas(modifier) {
    dotField(parts()).forEachIndexed { at, color -> dot(at, color, 1f) }
}

/** What a split last looked like: other parts take their colours where the old ones are, and one that comes back is there at once. */
@Stable
class SplitMemory internal constructor(internal var shown: IntArray?)

@Composable
fun rememberSplitMemory(): SplitMemory = rememberSaveable(saver = Saver({ it.shown }, { SplitMemory(it) })) { SplitMemory(null) }

/** How a field gets from the colours that were seen to its own, begun [startMs] ago. */
private class FieldChange(val from: IntArray?, val to: List<Color>, instant: Boolean, startMs: Float) {
    private val same = from.contentEquals(IntArray(to.size) { to[it].toArgb() })
    val recolours = from != null && from.size == to.size
    val pace = if (recolours) FinoraMotion.Dots.Recolour else FinoraMotion.Dots.Field
    val wholeMs = if (instant || same || to.isEmpty()) 0 else pace.wholeMs
    val sweep = DotSweep(COLUMNS, ROWS, pace)
    val clock = Animatable(startMs)

    /** The time without following it. */
    fun now(): Float = Snapshot.withoutReadObservation { clock.value }
}

/**
 * [HundredDots] that light up column by column, and later change their colours in place. Other parts that come meanwhile do not
 * start it again. [memory] keeps what was seen.
 */
@Composable
internal fun LightingDots(parts: List<Pair<Float, Color>>, memory: SplitMemory, modifier: Modifier) {
    val instant = rememberReduceMotion() || LocalInspectionMode.current
    val touches = LocalTouches.current
    val last = remember { arrayOfNulls<FieldChange>(1) }
    val change = remember(parts) {
        val field = dotField(parts)
        val running = last[0]?.takeIf { it.now() < it.wholeMs }
        val next = if (running == null) FieldChange(memory.shown, field, instant, 0f) else FieldChange(running.from, field, instant, running.now())
        memory.shown = IntArray(field.size) { at -> field[at].toArgb() }
        next.also { last[0] = it }
    }
    LaunchedEffect(change) {
        val left = (change.wholeMs - change.now()).toInt()
        if (left > 0) change.clock.playUntilTouch(change.wholeMs.toFloat(), FinoraMotion.dotClock(left), touches)
    }
    DotFieldCanvas(modifier) {
        val ms = change.clock.value
        change.to.forEachIndexed { at, color ->
            val light = if (ms >= change.wholeMs) 1f else change.sweep.light(at / ROWS, at % ROWS, ms)
            if (change.recolours) dot(at, if (light == 1f) color else lerp(Color(change.from!![at]), color, light), 1f) else dot(at, color, light)
        }
    }
}

/** Draws dot [at] of the field, counted down its columns. */
private class FieldScope(private val scope: DrawScope) {
    private val scale = scope.size.width / DrawnWidth.value

    fun dot(at: Int, color: Color, light: Float) {
        if (light <= 0f) return
        val radius = Dots.Field.Dot.value
        val step = Dots.Field.Step.value
        val center = Offset(radius + at / ROWS * step, radius + at % ROWS * step) * scale
        scope.drawCircle(color, radius * scale * grown(light), center, light)
    }
}

@Composable
private fun DotFieldCanvas(modifier: Modifier, draw: FieldScope.() -> Unit) =
    Canvas(modifier.fillMaxWidth().aspectRatio(DrawnWidth / DrawnHeight)) { FieldScope(this).draw() }
