package com.yehor.finora.designsystem.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.DotSweep
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.finance
import kotlin.math.roundToInt

/** Radii of a dot of a column, and of the one that marks a day without money. */
private val ColumnDot = 3.3.dp
private val NoMoneyDot = 1.4.dp
private const val NO_MONEY = 0.30f

/** How far a dot comes down on its column. */
private val StackDrop = 7.dp

/** The columns stand, and the highest of them is red. */
private val StackedMs = FinoraMotion.Dots.PEAK_FROM_MS + FinoraMotion.Dots.Peak.wholeMs

/** The red of the category colours: the most expensive day. */
private const val PEAK_COLOR = 0xFFDC2626

/** [dots] of every column and the one that is marked. */
internal data class DotColumnHeights(val dots: List<Int>, val peak: Int?)

/** The largest of [values] is [rows] dots, any other money at least one. With [markPeak] the first of the largest is marked. */
internal fun dotColumns(values: List<Long?>, rows: Int, markPeak: Boolean): DotColumnHeights {
    val largest = values.maxOfOrNull { it ?: 0L } ?: 0L
    if (largest <= 0L || rows <= 0) return DotColumnHeights(List(values.size) { 0 }, null)
    val dots = values.map { value ->
        if (value == null || value <= 0L) 0 else maxOf(1, (value.toDouble() / largest * rows).roundToInt())
    }
    return DotColumnHeights(dots, if (markPeak) values.indexOf(largest) else null)
}

/** [values] put in [columns]: those that share one are added up. Null where there is no value. */
internal fun columnSums(values: List<Long?>, columns: Int): List<Long?> {
    val sums = arrayOfNulls<Long>(columns)
    if (columns == 0) return emptyList()
    values.forEachIndexed { point, value ->
        val column = columnOf(point, values.size, columns)
        if (value != null) sums[column] = saturatedSum(sums[column] ?: 0L, value)
    }
    return sums.toList()
}

private fun saturatedSum(a: Long, b: Long): Long =
    try {
        Math.addExact(a, b)
    } catch (_: ArithmeticException) {
        if (a > 0) Long.MAX_VALUE else Long.MIN_VALUE
    }

/** [WaveChart] of money per day as solid columns of dots, without a grid; the largest is marked when it is spending. */
@Composable
internal fun DotColumns(
    values: List<Long?>,
    modifier: Modifier,
    markPeak: Boolean,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    label: (Int) -> String,
    gestures: WaveGestures?,
    slide: (() -> Float)?,
    movedAt: () -> Long,
) {
    val neutral = MaterialTheme.colorScheme.onSurface
    val marked = MaterialTheme.finance.accent(PEAK_COLOR)
    val grid = rememberChartGrid(values.size, ::columnGrid)
    val sums = remember(values, grid.columns) { columnSums(values, grid.columns) }
    val heights = remember(sums, grid.rows, markPeak) { dotColumns(sums, grid.rows, markPeak) }
    val stack = remember(heights) { DotSweep(heights.dots.size, heights.dots.maxOrNull() ?: 0, FinoraMotion.Dots.Stack) }
    val redden = remember(heights) { DotSweep(1, heights.dots.maxOrNull() ?: 0, FinoraMotion.Dots.Peak) }
    DotChart(values, modifier, grid, selectedIndex, onSelect, label, gestures, slide, movedAt, StackedMs) { places, shift, picked, ms ->
        val radius = ColumnDot.toPx()
        sums.forEachIndexed { index, sum ->
            val column = index + shift
            if (sum == null || column !in 0 until grid.columns) return@forEachIndexed
            val strength = if (picked != null && index != picked) DIMMED else 1f
            fun center(row: Int) = Offset(places.x(column), size.height - radius - row * places.step)
            val dots = heights.dots[index]
            if (dots == 0) drawCircle(neutral, NoMoneyDot.toPx(), center(0), NO_MONEY * strength * stack.light(index, 0, ms))
            for (row in 0 until dots) {
                val light = stack.light(index, row, ms)
                if (light <= 0f) break
                val color = if (index == heights.peak) lerp(neutral, marked, redden.light(0, row, ms - FinoraMotion.Dots.PEAK_FROM_MS)) else neutral
                drawCircle(color, radius, center(row) - Offset(0f, (1f - light) * StackDrop.toPx()), strength * light)
            }
        }
    }
}
