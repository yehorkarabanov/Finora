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
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/** Thickness of a segment. */
private val SegmentHeight = 4.dp

/** One segment per step of a story, filled up to and including [step] (from 0). [description] is for screen readers. */
@Composable
fun StoryProgress(steps: Int, step: Int, description: String, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo((step + 1).toFloat(), 0f..steps.toFloat(), steps)
        },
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
