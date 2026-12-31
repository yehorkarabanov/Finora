package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.nothing.dots.DotFigure
import com.yehor.finora.designsystem.nothing.dots.figureParts
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What the dots of a figure do when it appears and when it changes. Without motion the end state is there at once. */
enum class FigureMotion {
    None,

    /** An amount that is told: it lights up dot by dot, later only the digits that changed. */
    Value,

    /** An amount that is typed: it is there, and only what is typed lights up, or goes out. */
    Typed,
}

/** The distance between two dots of a figure, and of its decimals and symbol, in sp. A figure is seven of them tall. */
enum class FigureSize(val pitch: Float, val smallPitch: Float) {
    /** The amount on the keypad screen. */
    Keypad(7.6f, 4.3f),

    /** The same amount over the details. */
    Details(6.2f, 3.5f),

    /** The total or the balance of a screen. */
    Hero(5.4f, 3.2f),

    /** The figure of one of several cards under each other. */
    Card(4.2f, 2.6f),

    /** Two figures side by side, decimals as large as the rest. */
    Pair(2.5f, 2.5f),

    /** Two sums side by side on one card, without empty decimals. */
    Sum(3.2f, 2.2f),

    /** The number of a step in an instruction, or of a day over its entries. */
    Step(3.6f, 3.6f),
}

/** Room above and below a figure that stands between lines of text: a line has air of its own, dots begin at the very top. */
@Composable
@ReadOnlyComposable
fun Modifier.figureAir(): Modifier = when (LocalFinoraStyle.current.figures) {
    FigureLook.Text -> this
    FigureLook.Dots -> padding(vertical = FinoraSpacing.sm)
}

/** Finds the places between the characters of a drawn figure, for a caret. */
interface CaretMap {
    /** The place nearest to [x] px, as an offset in the text. */
    fun offsetAt(x: Float): Int

    /** Where the caret before the character at [offset] stands, in px. */
    fun xOf(offset: Int): Float

    /** The caret is as tall as the figure, from its top. */
    val height: Float
}

/** The [CaretMap] of a line of text. */
class TextCaretMap(private val layout: TextLayoutResult) : CaretMap {
    override fun offsetAt(x: Float): Int = layout.getOffsetForPosition(Offset(x, height / 2))

    override fun xOf(offset: Int): Float = layout.getCursorRect(offset.coerceIn(0, layout.layoutInput.text.length)).left

    override val height: Float get() = layout.getCursorRect(0).height
}

/**
 * The one number a screen is about: an [AmountText] in [style], or [size] dots, where the style draws figures so. Amounts
 * that repeat, in rows and tiles, are always an [AmountText]. Dots never cut a long number, they get smaller; a number
 * they cannot spell is written. So is one without a [size], on a tile where the same component shows a smaller amount.
 *
 * As text it steps down to [smaller], when that is given, once it is wider than its room. [motion] is what a change
 * of the value looks like: the text rolls to a [FigureMotion.Value], dots light up.
 */
@Composable
fun MainFigure(
    text: String,
    size: FigureSize?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    symbol: String? = null,
    motion: FigureMotion = FigureMotion.None,
    smaller: TextStyle? = null,
    onCaretMap: (CaretMap) -> Unit = {},
) {
    val dots = size != null && LocalFinoraStyle.current.figures == FigureLook.Dots
    val parts = remember(dots, text, symbol) { if (dots) figureParts(text, symbol) else null }
    if (size != null && parts != null) {
        DotFigure(
            parts = parts,
            read = if (symbol != null) "$text $symbol" else text,
            pitch = size.pitch,
            smallPitch = size.smallPitch,
            color = color,
            font = style,
            modifier = modifier,
            motion = motion,
            onCaretMap = onCaretMap,
        )
        return
    }
    var overflows by remember(text) { mutableStateOf(false) }
    AmountText(
        text,
        style = if (overflows && smaller != null) smaller else style,
        color = color,
        modifier = if (dots) modifier.shrinkToFit() else modifier,
        animate = motion == FigureMotion.Value,
        symbol = symbol,
        onTextLayout = {
            if (it.hasVisualOverflow) overflows = true
            onCaretMap(TextCaretMap(it))
        },
    )
}
