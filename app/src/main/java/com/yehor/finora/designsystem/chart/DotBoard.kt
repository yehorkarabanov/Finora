package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.DotSweep
import com.yehor.finora.designsystem.dots.grown
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.finance
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Radii. */
private val EmptyDot = 1.4.dp
private val LitDot = 2.6.dp
private val ValueDot = 3.1.dp

/** Between the picked column and the bubble beside it. */
private val BubbleGap = 8.dp

/** The board under the values, just visible: white in dark, black in light. */
private const val EMPTY_DARK = 0.03f
private const val EMPTY_LIGHT = 0.04f
private const val ZERO_ROW = 0.30f

/** What is left of the days after the picked one. */
internal const val DIMMED = 0.22f

/** Places of the dots of [grid] in [size] px, centred in it; rows count from the bottom. */
internal class BoardPlaces(private val grid: BoardGrid, size: Size, density: Float) {
    val step = grid.step * density
    val across = grid.across * density
    private val left = (size.width - (grid.columns - 1) * across) / 2
    private val bottom = size.height - (size.height - (grid.rows - 1) * step) / 2

    fun x(column: Int): Float = left + column * across

    fun at(column: Int, row: Int) = Offset(x(column), bottom - row * step)

    fun all(): List<Offset> = List(grid.columns * grid.rows) { at(it % grid.columns, it / grid.columns) }
}

/** The room a chart has, known after its first layout, and the grid in it. */
internal class ChartGrid(
    private val points: Int,
    private val density: Float,
    measured: MutableState<IntSize>,
    private val gridOf: (width: Float, height: Float, points: Int) -> BoardGrid,
) {
    var size by measured
    private val grid by derivedStateOf { gridOf(size.width / density, size.height / density, points) }
    val value: BoardGrid get() = grid
    val columns: Int get() = grid.columns
    val rows: Int get() = grid.rows
    val places: BoardPlaces by derivedStateOf { BoardPlaces(grid, Size(size.width.toFloat(), size.height.toFloat()), density) }
}

@Composable
internal fun rememberChartGrid(points: Int, gridOf: (width: Float, height: Float, points: Int) -> BoardGrid = ::boardGrid): ChartGrid {
    val density = LocalDensity.current.density
    val size = remember { mutableStateOf(IntSize.Zero) }
    return remember(points, density) { ChartGrid(points, density, size, gridOf) }
}

/**
 * What every chart of dots does, whatever it draws: touches, the [wholeMs] in which it lights up, [slide] by whole columns and the bubble, which stands
 * beside the picked column, so its value is seen. [draw] gets the places of the dots, how many columns the drawing has
 * moved, the column of the picked point and the milliseconds since the values came.
 */
@Composable
internal fun DotChart(
    values: List<Long?>,
    modifier: Modifier,
    grid: ChartGrid,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    label: (Int) -> String,
    gestures: WaveGestures?,
    slide: (() -> Float)?,
    movedAt: () -> Long,
    wholeMs: Int,
    draw: DrawScope.(places: BoardPlaces, shift: Int, picked: Int?, ms: Float) -> Unit,
) {
    val instant = rememberReduceMotion() || LocalInspectionMode.current
    val drawIn = rememberDrawIn(values, instant, movedAt, FinoraMotion.dotClock(wholeMs), LocalTouches.current)
    val valuesKey = values.hashCode()
    val picked = selectedIndex?.takeIf { values.getOrNull(it) != null && grid.columns > 0 }?.let { columnOf(it, values.size, grid.columns) }
    val currentSlide by rememberUpdatedState(slide)
    // The columns are drawn again only when they have moved by a whole one.
    val shift by remember(grid) { derivedStateOf { ((currentSlide?.invoke() ?: 0f) * grid.size.width / grid.places.across).roundToInt() } }
    val scrubbing = remember { booleanArrayOf(false) }
    Box(
        modifier
            .waveTouch(
                values = values,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                gestures = gestures,
                onGestureStep = drawIn::onGestureStep,
                onScrub = { scrubbing[0] = it },
            )
            .onSizeChanged { grid.size = it },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { draw(grid.places, shift, picked, drawIn.progressOf(valuesKey) * wholeMs) }
        val picking = if (picked != null) label(selectedIndex) else ""
        // Without a label the screen shows the picked value itself.
        if (picked != null && picking.isNotEmpty()) {
            val gap = with(LocalDensity.current) { BubbleGap.roundToPx() }
            PickedBubble(picking, grid.places.x(picked + shift), grid.size.width, gap, glide = !instant && !scrubbing[0])
        }
    }
}

/**
 * [WaveChart] as a quiet board of dots: a column of lit dots per day, its value the brightest. The empty dots stay where
 * they are while the lit columns move.
 */
@Composable
internal fun DotBoard(
    values: List<Long?>,
    modifier: Modifier,
    zeroLine: Boolean,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    label: (Int) -> String,
    gestures: WaveGestures?,
    color: Color?,
    slide: (() -> Float)?,
    movedAt: () -> Long,
) {
    val above = color ?: MaterialTheme.finance.income
    val below = color ?: MaterialTheme.finance.negative
    val neutral = MaterialTheme.colorScheme.onSurface
    val grid = rememberChartGrid(values.size)
    val board = remember(values, grid.value, zeroLine) { board(values, grid.value, zeroLine) }
    val last = values.indexOfLast { it != null }
    // From the first day to today, whatever is left of the board after it.
    val sweep = remember(board) {
        DotSweep(board.columns.indexOfLast { it != null } + 1, board.columns.maxOfOrNull { abs(it?.lit ?: 0) } ?: 0, FinoraMotion.Dots.Board)
    }
    DotChart(values, modifier.emptyDots(values.size), grid, selectedIndex, onSelect, label, gestures, slide, movedAt, FinoraMotion.Dots.Board.wholeMs) { places, shift, picked, ms ->
        val zeroRow = board.zeroRow
        if (zeroRow != null) {
            val until = board.columns.indexOfLast { it != null } + shift
            for (column in 0..minOf(until, grid.columns - 1)) {
                drawCircle(neutral, EmptyDot.toPx(), places.at(column, zeroRow), ZERO_ROW)
            }
        }
        board.columns.forEachIndexed { index, it ->
            val column = index + shift
            if (it == null || column !in 0 until grid.columns) return@forEachIndexed
            val strength = dayFade(it.point, last) * if (picked != null && index > picked) DIMMED else 1f
            val lit = abs(it.lit)
            for (row in 1..lit) {
                val light = sweep.light(index, row - 1, ms)
                if (light > 0f) drawCircle(
                    if (it.lit < 0) below else above,
                    (if (row == lit) ValueDot else LitDot).toPx() * grown(light),
                    // Without a zero row the first dot stands on the lowest one.
                    places.at(column, if (zeroRow != null) zeroRow + row * it.lit.sign else row - 1),
                    litAlpha(row, lit) * strength * light,
                )
            }
        }
    }
}

/** Grid of [points] values without them; recorded once per size. */
@Composable
internal fun Modifier.emptyDots(points: Int): Modifier {
    val dark = LocalFinoraStyle.current.isDark
    return drawWithCache {
        val grid = boardGrid(size.width / density, size.height / density, points)
        val dots = BoardPlaces(grid, size, density).all()
        val color = if (dark) Color.White.copy(alpha = EMPTY_DARK) else Color.Black.copy(alpha = EMPTY_LIGHT)
        onDrawBehind { drawPoints(dots, PointMode.Points, color, EmptyDot.toPx() * 2, StrokeCap.Round) }
    }
}

/** The bubble to the right of [column] px, or to the left where there is no room; it glides to the next column, but never lags a finger. */
@Composable
internal fun PickedBubble(text: String, column: Float, width: Int, gap: Int, glide: Boolean) {
    val x by animateFloatAsState(column, if (glide) FinoraMotion.settle() else snap(), label = "bubble")
    ChartBubble(text) { own ->
        val right = x.roundToInt() + gap
        val left = if (right + own <= width) right else x.roundToInt() - gap - own
        left.coerceIn(0, (width - own).coerceAtLeast(0))
    }
}
