package com.yehor.finora.designsystem.component.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** Between two widgets, beside and under each other. */
val WidgetGap: Dp = FinoraSpacing.md

/**
 * Two widgets side by side, [WidgetGap] apart, equally wide; the taller sets the height of both. One under the other when a word of
 * either does not fit and at a large font scale. Both must support intrinsic sizes: no `BoxWithConstraints`.
 */
@Composable
fun WidgetRow(start: @Composable () -> Unit, end: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val largeText = isLargeText()
    Layout(listOf(start, end), modifier) { (first, second), constraints ->
        val gap = WidgetGap.roundToPx()
        val widgets = first + second
        val column = ((constraints.maxWidth - gap) / 2).coerceAtLeast(0)
        if (!largeText && widgets.all { it.minIntrinsicWidth(Constraints.Infinity) <= column }) {
            val height = widgets.maxOfOrNull { it.maxIntrinsicHeight(column) } ?: 0
            val placed = widgets.map { it.measure(Constraints.fixed(column, height)) }
            layout(constraints.maxWidth, height) {
                placed.forEachIndexed { index, widget -> widget.placeRelative(index * (column + gap), 0) }
            }
        } else {
            // A height for each: pills that share one between them would get none on a page that scrolls.
            val placed = widgets.map { it.measure(Constraints.fixed(constraints.maxWidth, it.maxIntrinsicHeight(constraints.maxWidth))) }
            layout(constraints.maxWidth, placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)) {
                var top = 0
                placed.forEach { widget ->
                    widget.placeRelative(0, top)
                    top += widget.height + gap
                }
            }
        }
    }
}

/**
 * For a figure on a widget: scaled down when it is too wide. It never puts the widgets of a [WidgetRow] one under the other,
 * as a word does that has no room.
 */
fun Modifier.widgetFigure(): Modifier = then(NarrowAsNeeded).shrinkToFit()

/** For a name the user gave, on a widget: cut when it is too long, it never changes how the widgets stand either. */
internal fun Modifier.widgetName(): Modifier = then(NarrowAsNeeded)

private object NarrowAsNeeded : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int = 0
}
