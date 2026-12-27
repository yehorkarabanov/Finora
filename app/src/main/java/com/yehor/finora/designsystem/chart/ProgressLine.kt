package com.yehor.finora.designsystem.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.dots.DotLine
import com.yehor.finora.designsystem.dots.LINE_DOTS
import com.yehor.finora.designsystem.dots.LinePart
import com.yehor.finora.designsystem.dots.doneDots
import com.yehor.finora.designsystem.dots.hasDots

/** The dots of what is not done yet show through faintly. */
private const val REST_ALPHA = 0.16f

/** How much of something is done, [done] of [all]: a bar, or a line of dots. Silent: a text beside it says the same. */
@Composable
fun ProgressLine(done: Int, all: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    if (!hasDots()) {
        SplitBar(listOf(done.toFloat() to scheme.primary, (all - done).toFloat() to scheme.surfaceContainerHighest), modifier)
        return
    }
    // Counted here: started never looks empty, unfinished never looks full.
    val lit = doneDots(done, all, LINE_DOTS)
    DotLine(
        listOf(
            LinePart("done", lit.toDouble(), scheme.onSurface),
            LinePart("rest", (LINE_DOTS - lit).toDouble(), scheme.onSurface.copy(alpha = REST_ALPHA)),
        ),
        modifier,
    )
}
