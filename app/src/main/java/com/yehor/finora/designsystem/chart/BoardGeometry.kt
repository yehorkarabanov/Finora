package com.yehor.finora.designsystem.chart

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/** A grid of dots, [step] dp apart, its columns [across]: the same but for columns that stand by themselves. */
internal data class BoardGrid(val step: Float, val columns: Int, val rows: Int, val across: Float = step)

/** Room for half a dot on every side, dp. */
private const val EDGE = 3f

/** Dots closer than this run into each other; further apart they stop being a grid. */
private const val MIN_STEP = 7f
private const val MAX_STEP = 12f

/** The step when there are fewer points than columns. */
private const val LOOSE_STEP = 9.7f

/** The grid for [points] values in [width] by [height] dp: a column for each where that fits, a full grid otherwise. */
internal fun boardGrid(width: Float, height: Float, points: Int): BoardGrid {
    val across = width - 2 * EDGE
    val up = height - 2 * EDGE
    if (across <= 0f || up <= 0f) return BoardGrid(LOOSE_STEP, 0, 0)
    val exact = if (points > 1) across / (points - 1) else Float.MAX_VALUE
    val step = when {
        exact > MAX_STEP -> LOOSE_STEP
        exact < MIN_STEP -> MIN_STEP
        else -> exact
    }
    val columns = if (step == exact) points else floor(across / step).toInt() + 1
    return BoardGrid(step, columns, floor(up / step).toInt() + 1)
}

/** [boardGrid] without empty dots: fewer [points] than columns stand evenly from edge to edge. */
internal fun columnGrid(width: Float, height: Float, points: Int): BoardGrid {
    val grid = boardGrid(width, height, points)
    return if (points !in 1 until grid.columns) grid else grid.copy(columns = points, across = (width - 2 * EDGE) / (points - 1).coerceAtLeast(1))
}

/** One column of lit dots: [lit] of them from the zero row for the value at [point], less than 0 when they go down. */
internal data class BoardColumn(val point: Int, val lit: Int)

/** [zeroRow] counts from the bottom, null when zero is not on the board. A null column has only empty dots. */
internal data class Board(val zeroRow: Int?, val columns: List<BoardColumn?>)

/** The column of [point], of [points] in all, on a board with [columns]: the first and the last point are at its edges. */
internal fun columnOf(point: Int, points: Int, columns: Int): Int =
    if (points <= 1) (columns - 1) / 2 else (point.toFloat() * (columns - 1) / (points - 1)).roundToInt()

/**
 * Which dots of [grid] the [values] light. Points that share a column show the last value among them. The rows above and
 * below zero are shared by the highest and the lowest value; any value but zero lights at least one dot. When zero is
 * neither asked for nor between the values, the lowest value is one dot and the highest a full column.
 */
internal fun board(values: List<Long?>, grid: BoardGrid, includeZero: Boolean): Board {
    val present = values.filterNotNull()
    val last = grid.rows - 1
    if (grid.columns == 0 || last < 0 || present.isEmpty()) return Board(null, List(grid.columns) { null })
    val low = present.min().toDouble()
    val high = present.max().toDouble()
    val hasZero = includeZero || (low <= 0 && high >= 0)

    var zeroRow: Int? = null
    val litOf: (Long) -> Int
    if (hasZero) {
        val above = maxOf(high, 0.0)
        val below = maxOf(-low, 0.0)
        val up = when {
            above == 0.0 -> 0
            below == 0.0 -> last
            else -> (last * above / (above + below)).roundToInt().coerceAtMost(last - 1).coerceAtLeast(minOf(1, last))
        }
        val down = if (below == 0.0) 0 else last - up
        val unit = maxOf(if (up > 0) above / up else 0.0, if (down > 0) below / down else 0.0)
        zeroRow = down
        litOf = { value ->
            val dots = if (value == 0L || unit == 0.0) 0 else maxOf(1, (abs(value.toDouble()) / unit).roundToInt())
            if (value < 0) -minOf(dots, down) else minOf(dots, up)
        }
    } else {
        litOf = { value -> if (high == low) (last + 2) / 2 else 1 + ((value - low) / (high - low) * last).roundToInt() }
    }

    val columns = arrayOfNulls<BoardColumn>(grid.columns)
    values.forEachIndexed { point, value ->
        if (value != null) columns[columnOf(point, values.size, grid.columns)] = BoardColumn(point, litOf(value))
    }
    return Board(zeroRow, columns.toList())
}

/** How strong the dot [row] of [lit] is, both counted from zero: faint at the start, quickly brighter, the value's own dot full. */
internal fun litAlpha(row: Int, lit: Int): Float =
    if (row == lit) 1f else 0.09f + 0.20f * (row.toFloat() / lit).pow(1.6f)

/** Columns are quieter towards the first day; [last] is the last day with a value. */
internal fun dayFade(point: Int, last: Int): Float = if (last <= 0) 1f else 0.72f + 0.28f * point / last
