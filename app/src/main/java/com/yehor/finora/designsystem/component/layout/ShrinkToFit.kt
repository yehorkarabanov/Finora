package com.yehor.finora.designsystem.component.layout

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * One-line content that is scaled down, never cut or wrapped, when it is bigger than the room it gets: an amount
 * or the label above it. Apply it first, so a background and padding after it are scaled with the text.
 */
fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = placeable.width.coerceAtMost(constraints.maxWidth)
    val height = placeable.height.coerceAtMost(constraints.maxHeight)
    val fit = if (placeable.width == 0 || placeable.height == 0) 1f else minOf(width.toFloat() / placeable.width, height.toFloat() / placeable.height)
    layout(width, height) {
        placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
            scaleX = fit
            scaleY = fit
        }
    }
}
