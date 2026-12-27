package com.yehor.finora.designsystem.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

internal const val LINE_DOTS = 30

/** Radius as a part of the distance between two dots, and the largest one. */
private const val LINE_DOT = 0.37f
private val LineDotMax = 3.7.dp
private val LineHeight = 9.dp

/** The dots of what is not there yet show through faintly. */
internal const val LINE_REST = 0.16f

/**
 * How many of [dots] each of [weights] gets: the largest remainders get what is left over, and a weight above zero has one
 * dot at least, paid for by the longest part. More parts than dots get one each; without any weight there are none.
 */
internal fun lineDots(weights: List<Double>, dots: Int = LINE_DOTS): List<Int> {
    val clean = weights.map { if (it > 0.0 && it.isFinite()) it else 0.0 }
    val whole = clean.sum()
    if (whole <= 0.0) return List(weights.size) { 0 }
    val shares = clean.map { it / whole * dots }
    val line = shares.map { if (it > 0.0) it.toInt().coerceAtLeast(1) else 0 }.toIntArray()
    while (line.sum() < dots) line[line.indices.maxBy { shares[it] - line[it] }]++
    while (line.sum() > dots && line.any { it > 1 }) {
        // Of equal parts the last one pays first.
        line[line.indices.sortedDescending().maxWith(compareBy({ line[it] }, { -shares[it] }))]--
    }
    return line.toList()
}

/** One of the parts of a [DotLine]; [key] says whose it is. */
data class LinePart(val key: Any, val weight: Double, val color: Color)

/**
 * [parts] of a whole on one line of round dots over the whole width. Silent: the rows under it say the same. It lights up
 * from its start; other parts take their colours where the old ones are. Without [play] it only follows, as for something
 * that is being typed.
 */
@Composable
fun DotLine(parts: List<LinePart>, modifier: Modifier = Modifier, dots: Int = LINE_DOTS, play: Boolean = true) {
    val line = lineDots(parts.map { it.weight }, dots).flatMapIndexed { index, count -> List(count) { parts[index].color } }
    val appear = rememberDotsAppear(line, play)
    Canvas(modifier.fillMaxWidth().height(LineHeight)) {
        val step = size.width / line.size.coerceAtLeast(1)
        val radius = minOf(LINE_DOT * step, LineDotMax.toPx())
        line.forEachIndexed { at, color ->
            val light = appear.light(at.toFloat() / line.size)
            val before = appear.before?.getOrNull(at)
            val center = Offset((at + 0.5f) * step, size.height / 2)
            if (before == null) drawCircle(color, radius * grown(light), center, light) else drawCircle(lerp(before, color, light), radius, center)
        }
    }
}
