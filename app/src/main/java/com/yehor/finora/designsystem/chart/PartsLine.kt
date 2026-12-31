package com.yehor.finora.designsystem.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.nothing.dots.DotLine
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.nothing.Dots

/** One of the parts of a [DotLine]; [key] says whose it is. */
data class LinePart(val key: Any, val weight: Double, val color: Color)

/** [parts] with what is missing to the [whole] as one more part, in [color]; less than half of the smallest unit is none. */
internal fun withRest(parts: List<LinePart>, whole: Double, color: Color): List<LinePart> {
    val rest = whole - parts.sumOf { it.weight }
    return if (rest < 0.5) parts else parts + LinePart("rest", rest, color)
}

/**
 * Who has how much of a bill, over the list that says it in words: a line of dots, and nothing at all in a look without them.
 * What nobody has yet of the [whole] shows through faintly. [play] lights it up when it is first seen; without it the line only
 * follows what is typed. Silent.
 */
@Composable
fun PartsLine(parts: List<LinePart>, modifier: Modifier = Modifier, whole: Double = 0.0, play: Boolean = false) {
    if (hasDots()) DotLine(withRest(parts, whole, MaterialTheme.colorScheme.onSurface.copy(alpha = Dots.Line.REST)), modifier, play = play)
}
