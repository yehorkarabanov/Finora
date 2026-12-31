package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import com.yehor.finora.designsystem.chart.PartPick
import com.yehor.finora.designsystem.chart.ShadedPart
import com.yehor.finora.designsystem.chart.lit
import com.yehor.finora.designsystem.chart.quiet
import com.yehor.finora.designsystem.chart.restingDot
import com.yehor.finora.designsystem.chart.shown
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.nothing.Dots

/** The places of a line of [dots]: which of [weights] each belongs to, null in the gap of one dot between two parts. Too many parts have no gaps. */
internal fun partedDots(weights: List<Double>, dots: Int = LINE_DOTS): List<Int?> {
    val gaps = (weights.count { it > 0.0 && it.isFinite() } - 1).coerceAtLeast(0)
    val apart = gaps * 2 + 1 <= dots
    return buildList {
        lineDots(weights, if (apart) dots - gaps else dots).forEachIndexed { part, count ->
            if (count > 0 && apart && isNotEmpty()) add(null)
            repeat(count) { add(part) }
        }
    }
}

/** The part nearest to [along] (0..1) of the line, so that a part of a single dot is easy to hit too; null on an empty line. */
internal fun List<Int?>.partAt(along: Float): Int? =
    indices.filter { this[it] != null }.minByOrNull { kotlin.math.abs((it + 0.5f) / size - along) }?.let { this[it] }

/** The dots of one part: where it begins, how many there are and how it is lit now. */
private class PartLight(val from: Int, val count: Int, val lit: () -> Float, val quiet: () -> Float)

/** [parts] with gaps between them, lit from the start the first time. The picked one lights up dot by dot. */
@Composable
internal fun PartedLine(parts: List<ShadedPart>, pick: PartPick, modifier: Modifier) {
    val places = remember(parts) { partedDots(parts.map { it.weight }) }
    val appear = rememberDotsAppear(places.map { at -> at?.let { parts[it].shade } ?: Color.Transparent })
    val rest = restingDot()
    val lights = parts.mapIndexed { index, part ->
        key(part.key) {
            val lit = pick.lit(part)
            val quiet = pick.quiet(part)
            PartLight(places.indexOf(index), places.count { it == index }, { lit.value }, { quiet.value })
        }
    }
    val pace = FinoraMotion.Dots.Pick
    Canvas(modifier.fillMaxWidth().height(Dots.Line.Height).pointerInput(parts, pick) { picking(parts, places, pick) }) {
        val step = size.width / places.size.coerceAtLeast(1)
        val radius = minOf(Dots.Line.DOT * step, Dots.Line.Largest.toPx())
        val ring = FinoraSize.dotRing.toPx()
        places.forEachIndexed { at, index ->
            if (index == null) return@forEachIndexed
            val light = lights[index]
            val late = if (light.count > 1) (at - light.from) / (light.count - 1f) else 0f
            val own = parts[index].shown(pace.light(late, light.lit() * pace.wholeMs), pace.light(0f, light.quiet() * pace.wholeMs), rest)
            val come = appear.light(at.toFloat() / places.size)
            val before = appear.before?.getOrNull(at)
            val center = Offset((at + 0.5f) * step, size.height / 2)
            val color = if (before == null) own else lerp(before, own, come)
            val grown = if (before == null) radius * grown(come) else radius
            val alpha = if (before == null) come else 1f
            if (parts[index].ring) {
                drawCircle(color, (grown - ring / 2).coerceAtLeast(0f), center, alpha, Stroke(ring))
            } else {
                drawCircle(color, grown, center, alpha)
            }
        }
    }
}

/** A tap toggles the nearest part; once the finger goes sideways the part under it is picked. Up and down stays with the page. */
private suspend fun PointerInputScope.picking(parts: List<ShadedPart>, places: List<Int?>, pick: PartPick) = awaitEachGesture {
    fun under(x: Float): Any? = places.partAt(x / size.width.coerceAtLeast(1))?.let { parts[it].key }
    val down = awaitFirstDown()
    // The card under the line would let go of what is picked.
    down.consume()
    var lifted = false
    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
        change.consume()
        pick.pick(under(change.position.x))
    }
    if (drag != null) {
        horizontalDrag(drag.id) { change ->
            change.consume()
            pick.pick(under(change.position.x))
        }
    } else {
        // Cancelled by lifting the finger, not by the page scrolling away.
        lifted = currentEvent.changes.any { it.id == down.id && it.changedToUp() }
    }
    if (lifted) under(down.position.x)?.let(pick::toggle)
}
