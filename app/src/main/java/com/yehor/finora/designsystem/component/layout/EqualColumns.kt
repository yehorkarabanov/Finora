package com.yehor.finora.designsystem.component.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Lays its children out side by side in columns of one width, as tall as the tallest in their row. When a word of
 * some child does not fit its column (a large font scale), it halves the number of columns and starts more rows,
 * so a label is never broken inside a word. Children must support intrinsic sizes: no `BoxWithConstraints`.
 */
@Composable
fun EqualColumns(spacing: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val gap = spacing.roundToPx()
        // The widest single word: a text cannot be narrower without breaking it.
        val needed = measurables.maxOf { it.minIntrinsicWidth(Constraints.Infinity) }
        fun width(columns: Int) = ((constraints.maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(0)
        var columns = measurables.size
        while (columns > 1 && width(columns) < needed) columns = (columns + 1) / 2
        val column = width(columns)
        val rows = measurables.chunked(columns).map { row ->
            val height = row.maxOf { it.maxIntrinsicHeight(column) }
            row.map { it.measure(Constraints(minWidth = column, maxWidth = column, minHeight = height)) }
        }
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum() + gap * (rows.size - 1)) {
            var y = 0
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { c, placeable -> placeable.placeRelative(c * (column + gap), y) }
                y += heights[r] + gap
            }
        }
    }
}
