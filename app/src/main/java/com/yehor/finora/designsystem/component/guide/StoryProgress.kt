package com.yehor.finora.designsystem.component.guide

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.DotLine
import com.yehor.finora.designsystem.dots.LinePart
import com.yehor.finora.designsystem.dots.hasDots
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.mark

/** Thickness of a segment. */
private val SegmentHeight = 4.dp

/** Dots of the whole line, shared evenly by the steps. */
private const val LINE_DOTS = 36

/**
 * One segment per step of a story, filled up to and including [step] (from 0). [description] is for screen readers. In a look with
 * dots the segments are parts of one line of dots, the one of [step] in the colour of what is now.
 */
@Composable
fun StoryProgress(steps: Int, step: Int, description: String, modifier: Modifier = Modifier) {
    if (hasDots()) {
        StoryDots(steps, step, modifier.storyStep(steps, step, description))
        return
    }
    val reduce = rememberReduceMotion()
    Row(
        modifier.fillMaxWidth().storyStep(steps, step, description),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        repeat(steps) { index ->
            val color by animateColorAsState(
                if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = if (reduce) snap() else FinoraMotion.fade(),
                label = "storySegment",
            )
            Box(Modifier.weight(1f).height(SegmentHeight).clip(PillShape).background(color))
        }
    }
}

private fun Modifier.storyStep(steps: Int, step: Int, description: String) = clearAndSetSemantics {
    contentDescription = description
    progressBarRangeInfo = ProgressBarRangeInfo((step + 1).toFloat(), 0f..steps.toFloat(), steps)
}

@Composable
private fun StoryDots(steps: Int, step: Int, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val parts = List(steps) { index ->
        val color = when {
            index < step -> scheme.onSurface
            index == step -> MaterialTheme.mark
            else -> scheme.outlineVariant
        }
        LinePart(index, 1.0, color)
    }
    DotLine(parts, modifier.fillMaxWidth(), dots = LINE_DOTS / steps * steps, play = false)
}
