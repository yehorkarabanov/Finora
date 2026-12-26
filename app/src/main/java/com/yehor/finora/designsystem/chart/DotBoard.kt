package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.FinoraMotion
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
    private val left = (size.width - (grid.columns - 1) * step) / 2
    private val bottom = size.height - (size.height - (grid.rows - 1) * step) / 2

    fun x(column: Int): Float = left + column * step

    fun at(column: Int, row: Int) = Offset(x(column), bottom - row * step)

    fun all(): List<Offset> = List(grid.columns * grid.rows) { at(it % grid.columns, it / grid.columns) }
}

/**
 * [WaveChart] as a quiet board of dots: a column of lit dots per day, its value the brightest. The empty dots stay where
 * they are; [slide] moves the lit columns by whole steps. The bubble stands beside the picked column, so its value is seen.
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
    val finance = MaterialTheme.finance
    val density = LocalDensity.current.density
    val instant = rememberReduceMotion() || LocalInspectionMode.current
    val drawIn = rememberDrawIn(values, instant, movedAt)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val grid = remember(size, density, values.size) { boardGrid(size.width / density, size.height / density, values.size) }
    val board = remember(values, grid, zeroLine) { board(values, grid, zeroLine) }
    val places = remember(grid, size, density) { BoardPlaces(grid, Size(size.width.toFloat(), size.height.toFloat()), density) }
    val last = values.indexOfLast { it != null }
    val above = color ?: finance.income
    val below = color ?: finance.negative
    val neutral = MaterialTheme.colorScheme.onSurface
    val picked = selectedIndex?.takeIf { values.getOrNull(it) != null && grid.columns > 0 }?.let { columnOf(it, values.size, grid.columns) }
    val currentSlide by rememberUpdatedState(slide)
    // The lit columns are drawn again only when they have moved by a whole one.
    val shift by remember(places, size) { derivedStateOf { ((currentSlide?.invoke() ?: 0f) * size.width / places.step).roundToInt() } }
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
            .onSizeChanged { size = it }
            .emptyDots(values.size),
    ) {
        val reveal = Modifier.drawWithContent {
            val progress = drawIn.progress.value
            if (progress >= 1f) drawContent() else clipRect(right = progress * this.size.width) { this@drawWithContent.drawContent() }
        }
        Canvas(Modifier.fillMaxSize().then(reveal).graphicsLayer()) {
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
                    drawCircle(
                        if (it.lit < 0) below else above,
                        (if (row == lit) ValueDot else LitDot).toPx(),
                        // Without a zero row the first dot stands on the lowest one.
                        places.at(column, if (zeroRow != null) zeroRow + row * it.lit.sign else row - 1),
                        litAlpha(row, lit) * strength,
                    )
                }
            }
        }
        if (picked != null) {
            val gap = with(LocalDensity.current) { BubbleGap.roundToPx() }
            PickedBubble(label(selectedIndex), places.x(picked + shift), size.width, gap, glide = !instant && !scrubbing[0])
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
