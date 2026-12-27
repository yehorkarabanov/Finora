package com.yehor.finora.designsystem.dots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.splitAmount
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import kotlin.math.ceil

internal const val DISPLAY_ROWS = 11

/** Columns of the grid while the amount is short, and those that stay empty beside a long one. */
private const val DISPLAY_COLUMNS = 45
private const val SIDE_COLUMNS = 2

/** The figure has two empty rows over and under it. */
private const val FIRST_ROW = (DISPLAY_ROWS - DOT_ROWS) / 2

/** Radius of a lit and of an unlit dot, as a part of the distance between two. */
private const val LIT_SIZE = 0.43f
private const val UNLIT_SIZE = 0.30f

/** Strength of an unlit dot, and of the decimals and the symbol. */
private const val UNLIT_ALPHA = 0.07f
private const val DIM_ALPHA = 0.55f

/** The grid of the display. [bright] and [dim] are lit cells; [written] is a symbol the dots cannot spell and its columns. */
internal class DisplayGrid(val columns: Int, val bright: Set<IntOffset>, val dim: Set<IntOffset>, val written: Pair<String, IntRange>?)

/**
 * [sign], [number] and [symbol] in the middle of the grid, a column between two characters. A long amount makes the grid
 * finer, so nothing is ever cut. A symbol without a drawing gets [symbolColumns] free columns. Null when the dots cannot
 * spell the number.
 */
internal fun displayGrid(sign: String, number: String, symbol: String, symbolColumns: Int = symbol.length * 6): DisplayGrid? {
    val drawn = symbol.takeIf { DotMatrix.layout(it) != null }.orEmpty()
    val figure = DotMatrix.layout(sign + number + drawn) ?: return null
    val isWritten = symbol.isNotEmpty() && drawn.isEmpty()
    val width = figure.columns + if (isWritten) 1 + symbolColumns else 0
    val columns = maxOf(DISPLAY_COLUMNS, width + 2 * SIDE_COLUMNS)
    val left = (columns - width) / 2
    val brightEnd = figure.starts[sign.length + splitAmount(number).whole.length]
    val (bright, dim) = figure.dots.partition { it.x < brightEnd }
    fun cells(dots: List<IntOffset>) = dots.mapTo(HashSet()) { IntOffset(it.x + left, it.y + FIRST_ROW) }
    val free = left + figure.columns + 1
    return DisplayGrid(columns, cells(bright), cells(dim), if (isWritten) symbol to (free until free + symbolColumns) else null)
}

/** How lit [column] of [columns] is, [ms] after the paper has started: a finer grid takes no longer than the usual one. */
internal fun displayLight(column: Int, columns: Int, ms: Float): Float =
    FinoraMotion.Dots.Display.light(column.toFloat() * DISPLAY_COLUMNS / columns, 0f, ms - FinoraMotion.Dots.DISPLAY_FROM_MS)

/** When the last column is lit. */
internal val DisplayLitMs: Int = FinoraMotion.Dots.run { DISPLAY_FROM_MS + DISPLAY_COLUMNS * Display.columnMs + Display.lightMs }

/**
 * The amount of a receipt over the whole width: the lit dots in [color], decimals and symbol weaker, the rest of the grid
 * barely there. [light] is the time in ms since the paper started to come out, null for a display that is lit. Screen readers
 * get one text. A number the dots cannot spell is written.
 */
@Composable
internal fun DotDisplay(sign: String, number: String, symbol: String, color: Color, modifier: Modifier = Modifier, light: () -> Float? = { null }) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val font = AmountStyle
    val grid = remember(sign, number, symbol, font, density) {
        displayGrid(sign, number, symbol, symbolColumns = density.columnsOf(symbol, measurer, font))
    }
    if (grid == null) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AmountText(sign + number, AmountHeroStyle, color, Modifier.shrinkToFit(), animate = false, symbol = symbol)
        }
        return
    }
    val ground = MaterialTheme.colorScheme.onSurface
    Spacer(
        modifier
            .fillMaxWidth()
            .aspectRatio(grid.columns.toFloat() / DISPLAY_ROWS)
            .semantics { text = AnnotatedString("$sign$number $symbol") }
            .drawWithCache {
                val step = size.width / grid.columns
                fun middle(cell: IntOffset) = Offset((cell.x + 0.5f) * step, (cell.y + 0.5f) * step)
                val unlit = (0 until grid.columns).filter { grid.written == null || it !in grid.written.second }
                    .flatMap { x -> (0 until DISPLAY_ROWS).map { IntOffset(x, it) } }
                    .filter { it !in grid.bright && it !in grid.dim }
                    .map(::middle)
                val bright = grid.bright.map(::middle)
                val dim = grid.dim.map(::middle)
                val written = grid.written?.let { (text, _) -> measurer.measure(text, font.sized(step, this), maxLines = 1, softWrap = false) }
                onDrawBehind {
                    drawPoints(unlit, PointMode.Points, ground, UNLIT_SIZE * step * 2, StrokeCap.Round, alpha = UNLIT_ALPHA)
                    val ms = light()?.takeIf { it < DisplayLitMs }
                    if (ms == null) {
                        drawPoints(bright, PointMode.Points, color, LIT_SIZE * step * 2, StrokeCap.Round)
                        drawPoints(dim, PointMode.Points, color, LIT_SIZE * step * 2, StrokeCap.Round, alpha = DIM_ALPHA)
                    } else {
                        for ((cells, strength) in listOf(grid.bright to 1f, grid.dim to DIM_ALPHA)) {
                            cells.forEach { cell ->
                                val lit = displayLight(cell.x, grid.columns, ms)
                                drawCircle(if (lit > 0f) color else ground, lerp(UNLIT_SIZE, LIT_SIZE, lit) * step, middle(cell), alpha = lerp(UNLIT_ALPHA, strength, lit))
                            }
                        }
                    }
                    if (written != null) {
                        val columns = grid.written.second
                        val lit = if (ms == null) 1f else displayLight(columns.first, grid.columns, ms)
                        val left = columns.first * step + (columns.count() * step - written.size.width) / 2
                        drawText(written, color, Offset(left, (FIRST_ROW + DOT_ROWS) * step - written.firstBaseline), alpha = DIM_ALPHA * lit)
                    }
                }
            },
    )
}

/** The text font at a size whose capitals are as tall as seven dots [step] px apart. */
private fun TextStyle.sized(step: Float, density: Density): TextStyle =
    copy(fontSize = density.capSize(step), lineHeight = TextUnit.Unspecified)

private const val MEASURED_STEP = 10f

/** How many columns [symbol] takes when it is written: text and grid grow together, so any step gives the same answer. */
private fun Density.columnsOf(symbol: String, measurer: TextMeasurer, font: TextStyle): Int {
    if (symbol.isEmpty() || DotMatrix.layout(symbol) != null) return 0
    val step = MEASURED_STEP
    return ceil(measurer.measure(symbol, font.sized(step, this), maxLines = 1, softWrap = false).size.width / step).toInt()
}
