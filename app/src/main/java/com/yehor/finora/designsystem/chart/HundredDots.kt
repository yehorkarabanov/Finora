package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

/** 25 columns of 4, filled column by column. */
private const val DOTS = 100
private const val COLUMNS = 25
private const val ROWS = 4

/** The drawing at its own size, in dp; it is scaled to the width it gets. */
private const val STEP = 11.5f
private const val RADIUS = 3.5f
private const val DRAWN_WIDTH = (COLUMNS - 1) * STEP + 2 * RADIUS
private const val DRAWN_HEIGHT = (ROWS - 1) * STEP + 2 * RADIUS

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

/** A split as one field of a hundred dots, a percent each. [parts] are read only while drawing. */
@Composable
internal fun HundredDots(parts: () -> List<Pair<Float, Color>>, modifier: Modifier) {
    Canvas(modifier.fillMaxWidth().aspectRatio(DRAWN_WIDTH / DRAWN_HEIGHT)) {
        val shown = parts()
        val scale = size.width / DRAWN_WIDTH
        var at = 0
        hundredDots(shown.map { it.first }).forEachIndexed { index, count ->
            repeat(count) {
                val center = Offset(RADIUS + at / ROWS * STEP, RADIUS + at % ROWS * STEP) * scale
                drawCircle(shown[index].second, RADIUS * scale, center)
                at++
            }
        }
    }
}
