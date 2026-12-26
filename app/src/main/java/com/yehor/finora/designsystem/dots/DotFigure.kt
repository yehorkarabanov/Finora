package com.yehor.finora.designsystem.dots

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.component.display.CaretMap
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import kotlin.math.abs
import kotlin.math.ceil

/** Radius of a dot, as a part of the distance between two. */
private const val DOT_SIZE = 0.43f

/** Between the number and its decimals, and between the number and its symbol, in dots. */
private const val DECIMAL_GAP = 1f
private const val SYMBOL_GAP = 3f

/** Drawn alone, it stands before a number. */
private val Signs = setOf("+", "−")
private const val SIGN_GAP = 2f

/** Height of capitals and digits in the text font, as a part of its size. */
private const val CAP_HEIGHT = 0.71f

/** The most columns a letter of the text font covers. */
private const val WRITTEN_COLUMNS = 10

/** Milliseconds between two columns, and between two rows, that light up. */
private const val COLUMN_DELAY = 14
private const val ROW_DELAY = 9

/**
 * [parts] in round dots [pitch] sp apart, the small ones [smallPitch], on one bottom line. When there is not enough room the
 * dots move closer together, so the figure is always whole. Screen readers get [read]. With [animate] the dots light up
 * one after another, also when [read] changes.
 */
@Composable
internal fun DotFigure(
    parts: List<FigurePart>,
    read: String,
    pitch: Float,
    smallPitch: Float,
    color: Color,
    font: TextStyle,
    modifier: Modifier = Modifier,
    animate: Boolean = false,
    onCaretMap: (CaretMap) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    var drawing by remember { mutableStateOf<FigureDrawing?>(null) }
    val light = if (animate && !rememberReduceMotion() && !LocalInspectionMode.current) rememberLight(read, parts) else null
    Layout(
        modifier = modifier
            .semantics { text = AnnotatedString(read) }
            .drawBehind { drawing?.let { draw(it, color, light?.value) } },
    ) { _, constraints ->
        val step = dotStep(pitch)
        val small = dotStep(smallPitch)
        val natural = FigureDrawing(parts, step, small, font, measurer, this)
        val fits = if (natural.width <= constraints.maxWidth) {
            natural
        } else {
            val scale = constraints.maxWidth / natural.width
            FigureDrawing(parts, step * scale, small * scale, font, measurer, this)
        }
        if (drawing?.sameAs(fits) != true) {
            drawing = fits
            onCaretMap(fits)
        }
        val width = ceil(fits.width).toInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = ceil(fits.height).toInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {}
    }
}

/** Large text grows less than small text at a large font scale, and a figure is large text: its height is what gets scaled. */
private fun Density.dotStep(pitch: Float): Float = (pitch * DOT_ROWS).sp.toPx() / DOT_ROWS

/** Milliseconds since the figure began to light up. Every new text starts dark, so the old light is never seen on it. */
@Composable
private fun rememberLight(read: String, parts: List<FigurePart>): Animatable<Float, *> {
    val time = remember(read) { Animatable(0f) }
    LaunchedEffect(time) {
        // An upper bound of the columns: small dots and symbols take fewer.
        val columns = parts.sumOf { (it.dots?.columns ?: (it.text.length * WRITTEN_COLUMNS)) + SYMBOL_GAP.toInt() }
        val whole = columns * COLUMN_DELAY + DOT_ROWS * ROW_DELAY + FinoraMotion.DOT_LIGHT_MS
        time.animateTo(whole.toFloat(), FinoraMotion.dotLight(whole))
    }
    return time
}

/** Everything of a figure that depends on the room it has, in px. */
private class FigureDrawing(
    parts: List<FigurePart>,
    val step: Float,
    small: Float,
    font: TextStyle,
    measurer: TextMeasurer,
    density: Density,
) : CaretMap {
    class Piece(val part: FigurePart, val left: Float, val step: Float, val written: TextLayoutResult?, val width: Float, val points: List<Offset>)

    override val height = step * DOT_ROWS
    val pieces: List<Piece>
    val width: Float

    init {
        var end = 0f
        pieces = parts.mapIndexed { index, part ->
            val pitch = if (part.small) small else step
            val gap = when {
                index == 0 -> 0f
                part.offset > parts[index - 1].let { it.offset + it.text.length } -> SYMBOL_GAP * pitch
                else -> DECIMAL_GAP * pitch
            }
            val left = end + gap
            val written = if (part.dots == null) measurer.measure(part.text, font.copy(fontSize = density.capSize(pitch), lineHeight = TextUnit.Unspecified), maxLines = 1, softWrap = false) else null
            val width = written?.size?.width?.toFloat() ?: (part.dots!!.columns * pitch)
            end = left + width
            // The small dots stand on the bottom line of the big ones.
            val top = height - DOT_ROWS * pitch
            Piece(part, left, pitch, written, width, part.dots?.dots.orEmpty().map { Offset(left + (it.x + 0.5f) * pitch, top + (it.y + 0.5f) * pitch) })
        }
        // A sign drawn apart from its number, in another colour, brings the gap between them.
        width = if (parts.singleOrNull()?.text in Signs) end + SIGN_GAP * step else end
    }

    /** The size of a text whose digits are as tall as seven dots. */
    private fun Density.capSize(pitch: Float): TextUnit = (pitch * DOT_ROWS / CAP_HEIGHT).toSp()

    /** Where every character begins, by its place in the text: the caret stands in the middle of the gap before it. */
    private val boundaries: List<Pair<Int, Float>> = pieces.flatMap { piece ->
        val starts = piece.part.dots?.starts?.map { it * piece.step } ?: listOf(0f, piece.width)
        val offsets = if (piece.part.dots != null) starts.indices.toList() else listOf(0, piece.part.text.length)
        starts.mapIndexed { index, start ->
            val middle = when (index) {
                0 -> 0f
                starts.lastIndex -> piece.width + piece.step / 2
                else -> start - piece.step / 2
            }
            piece.part.offset + offsets[index] to piece.left + middle
        }
    }.distinctBy { it.first }

    override fun xOf(offset: Int): Float = boundaries.minByOrNull { abs(it.first - offset) }?.second ?: 0f

    override fun offsetAt(x: Float): Int = boundaries.minByOrNull { abs(it.second - x) }?.first ?: 0

    fun sameAs(other: FigureDrawing) = step == other.step && width == other.width && pieces.map { it.part } == other.pieces.map { it.part }
}

private fun DrawScope.draw(figure: FigureDrawing, color: Color, time: Float?) {
    figure.pieces.forEach { piece ->
        val radius = DOT_SIZE * piece.step
        if (time == null) {
            drawPoints(piece.points, PointMode.Points, color, strokeWidth = radius * 2, cap = StrokeCap.Round)
        } else {
            piece.points.forEach { drawCircle(color, radius, it, alpha = lightOf(it, figure.step, time)) }
        }
        piece.written?.let {
            val alpha = if (time == null) 1f else lightOf(Offset(piece.left, 0f), figure.step, time)
            drawText(it, color, Offset(piece.left, figure.height - it.firstBaseline), alpha)
        }
    }
}

/** How far the dot at [at] is lit [time] ms after the start. */
private fun lightOf(at: Offset, step: Float, time: Float): Float {
    val begins = at.x / step * COLUMN_DELAY + at.y / step * ROW_DELAY
    return FinoraMotion.EaseOut.transform(((time - begins) / FinoraMotion.DOT_LIGHT_MS).coerceIn(0f, 1f))
}
