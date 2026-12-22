package com.yehor.finora.designsystem.component.layout

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * One-line content that is scaled down, never cut or wrapped, when it is wider than the room it gets: a big amount
 * or the label above it. Apply it first, so a background and padding after it are scaled with the text.
 */
fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = placeable.width.coerceAtMost(constraints.maxWidth)
    val fit = if (placeable.width == 0) 1f else width.toFloat() / placeable.width
    layout(width, placeable.height) {
        placeable.placeWithLayer((width - placeable.width) / 2, 0) {
            scaleX = fit
            scaleY = fit
        }
    }
}
