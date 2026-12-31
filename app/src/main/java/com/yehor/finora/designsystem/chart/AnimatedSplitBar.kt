package com.yehor.finora.designsystem.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.finora.chart.GrowingSplitBar
import com.yehor.finora.designsystem.nothing.chart.LightingDots
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What a split last looked like: other parts take their colours where the old ones are, and one that comes back is there at once. */
@Stable
class SplitMemory internal constructor(internal var shown: IntArray?)

@Composable
fun rememberSplitMemory(): SplitMemory = rememberSaveable(saver = Saver({ it.shown }, { SplitMemory(it) })) { SplitMemory(null) }

/** One colored segment of a split bar; [key] keeps a segment's animation across data changes. */
data class SplitPart(val key: Any, val weight: Float, val color: Color)

/**
 * [SplitBar] whose segments grow and shrink to new weights: a new segment grows from nothing, a
 * segment that is gone shrinks away. Instant under reduced motion. A hundred dots light up instead, and later take their new
 * colours in place; [memory] is what they start from, shared by splits that follow each other in one place.
 */
@Composable
fun AnimatedSplitBar(parts: List<SplitPart>, modifier: Modifier = Modifier, memory: SplitMemory = rememberSplitMemory()) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> GrowingSplitBar(parts, modifier)
        ChartLook.Dots -> LightingDots(parts.map { it.weight to it.color }, memory, modifier)
    }
}
