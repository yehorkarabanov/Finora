package com.yehor.finora.designsystem.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.dots.DotLine
import com.yehor.finora.designsystem.dots.LinePart
import com.yehor.finora.designsystem.dots.hasDots

/**
 * Who has how much of a bill, over the list that says it in words: a line of dots, and nothing at all in a look without them.
 * [play] lights it up when it is first seen; without it the line only follows what is typed. Silent.
 */
@Composable
fun PartsLine(parts: List<LinePart>, modifier: Modifier = Modifier, play: Boolean = false) {
    if (hasDots()) DotLine(parts, modifier, play = play)
}
