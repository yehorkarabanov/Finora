package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import com.yehor.finora.designsystem.component.display.CaretMap
import kotlin.math.abs

/** Between the number and its decimals, and between the number and its symbol, in dots. */
private const val DECIMAL_GAP = 1f
private const val SYMBOL_GAP = 3f

/** Drawn alone, it stands before a number. */
private val Signs = setOf("+", "−")

/** Height of capitals and digits in the text font, as a part of its size. */
private const val CAP_HEIGHT = 0.71f

/** The size of a text whose digits are as tall as seven dots [pitch] px apart. */
internal fun Density.capSize(pitch: Float): TextUnit = (pitch * DOT_ROWS / CAP_HEIGHT).toSp()

/** Everything of a figure that depends on the room it has, in px. */
internal class FigureDrawing(
    parts: List<FigurePart>,
    val step: Float,
    small: Float,
    font: TextStyle,
    measurer: TextMeasurer,
    density: Density,
) : CaretMap {
    class Piece(val part: FigurePart, val left: Float, val step: Float, val written: TextLayoutResult?, val width: Float, val points: List<Offset>)

    /** One character, or a symbol that is written as a whole. [cells] are its [points] as columns and rows of its own. */
    class Glyph(val key: Key, val left: Float, val step: Float, val written: TextLayoutResult?, val points: List<Offset>, val cells: List<IntOffset>, val quiet: Boolean = false) {
        val columns: Int get() = cells.maxOfOrNull { it.x } ?: 0
    }

    /** The same drawing: a small digit is another one than a big one. */
    data class Key(val text: String, val small: Boolean)

    override val height = step * DOT_ROWS
    val pieces: List<Piece>
    val width: Float

    init {
        var end = 0f
        pieces = parts.mapIndexed { index, part ->
            val pitch = if (part.small) small else step
            val gap = when {
                // The sign before it brings its own space.
                index == 0 || parts[index - 1].quiet -> 0f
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
        width = if (parts.singleOrNull()?.text in Signs) end + DotMatrix.SIGN_GAP * step else end
    }

    /** The characters one by one, without the spaces: only a figure that lights up needs them. */
    val glyphs: List<Glyph> by lazy {
        pieces.flatMap { piece ->
            val layout = piece.part.dots ?: return@flatMap listOf(Glyph(Key(piece.part.text, piece.part.small), piece.left, piece.step, piece.written, emptyList(), emptyList()))
            piece.part.text.indices.mapNotNull { char ->
                val own = layout.dots.indices.filter { layout.dots[it].x in layout.starts[char] until layout.starts[char + 1] }
                if (own.isEmpty()) return@mapNotNull null
                val first = layout.starts[char]
                Glyph(
                    Key(piece.part.text[char].toString(), piece.part.small),
                    piece.left + first * piece.step,
                    piece.step,
                    written = null,
                    points = own.map { piece.points[it] },
                    cells = own.map { IntOffset(layout.dots[it].x - first, layout.dots[it].y) },
                    quiet = piece.part.quiet,
                )
            }
        }
    }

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
