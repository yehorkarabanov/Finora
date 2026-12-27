package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

// A small control sits in an invisible 48dp touch target. Counted in a layout, that target looks like a wider gap or a
// taller row. The control marks what is drawn of it ([drawnPart]), and the layout around measures from there.

private val DrawnTop = HorizontalAlignmentLine { a, b -> minOf(a, b) }
private val DrawnBottom = HorizontalAlignmentLine { a, b -> maxOf(a, b) }

private val Placeable.hasTarget: Boolean get() = this[DrawnTop] != AlignmentLine.Unspecified && this[DrawnBottom] != AlignmentLine.Unspecified

/** Marks what is drawn inside a larger touch target, for [trimTarget] and [countTargetAs]. */
internal fun Modifier.drawnPart(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height, mapOf(DrawnTop to 0, DrawnBottom to placeable.height)) { placeable.place(0, 0) }
}

/**
 * Leaves the invisible top and bottom of the touch targets inside out of the layout, so a gap is as wide as it looks.
 * The targets stay whole and reach into the gaps around. For the control itself or a row of nothing but controls: text
 * beside them may be taller, and would be cut out as well. A parent that asks for intrinsic heights sees the whole target.
 */
fun Modifier.trimTarget(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    // With nothing left inside, the lines still say where the last control was.
    val top = if (placeable.hasTarget) placeable[DrawnTop].coerceIn(0, placeable.height) else 0
    val bottom = if (placeable.hasTarget) placeable[DrawnBottom].coerceIn(top, placeable.height) else placeable.height
    layout(placeable.width, bottom - top) { placeable.place(0, -top) }
}

/** In a row whose content is [height] tall, a control in a touch target counts as tall as that, not as its 48dp. */
fun Modifier.countTargetAs(height: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val isTarget = placeable.hasTarget && placeable.height <= FinoraSize.touch.roundToPx()
    val counted = if (isTarget) minOf(placeable.height, height.roundToPx()) else placeable.height
    layout(placeable.width, counted) { placeable.place(0, (counted - placeable.height) / 2) }
}

/** Pills or chips that wrap: 8dp apart in a line and 16dp between the lines, where their targets meet. */
@Composable
fun PillFlow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    modifier.trimTarget(),
    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    itemVerticalAlignment = Alignment.CenterVertically,
    content = content,
)
