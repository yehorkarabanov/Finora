package com.yehor.finora.ui.operations

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.CaretMap
import com.yehor.finora.designsystem.component.display.ErrorNote
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.TextCaretMap
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.dots.FigureMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.lineHeight
import com.yehor.finora.designsystem.theme.mark
import java.text.DecimalFormatSymbols
import kotlinx.coroutines.delay

// The amount block of the keypad screens.

/** Every error an amount block can show; the tallest of them sets the height of its error line. */
private val AmountErrors = listOf(
    R.string.calculator_error_divide_by_zero,
    R.string.calculator_error_invalid,
    R.string.transaction_form_error_amount_range,
    R.string.transaction_form_error_amount_invalid,
    R.string.transaction_form_error_amount_precise,
    R.string.transaction_form_error_amount_positive,
)

/** Line height of the big amount, as a share of its font size. */
private const val AMOUNT_LINE_HEIGHT = 1.1f

/**
 * The amount of an editor's keypad screen: one line for the calculator's expression (or the [caption] while it is
 * closed, e.g. "They receive"), the big amount, one place for the [error] and the account [pill]. Every slot keeps
 * its height whatever it shows, so typing, an error or the calculator never moves the pill (#96). The error's place
 * also is the gap above the pill, at least [spacing]. On a screen too short for all of it (a large font scale) the
 * error's text gets smaller first, then the amount; the pill always keeps its full height.
 */
@Composable
internal fun AmountBlock(
    sign: String,
    amountText: String,
    currencySymbol: String,
    symbols: DecimalFormatSymbols,
    error: String?,
    maxFontSize: TextUnit,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
    modifier: Modifier = Modifier,
    caption: String? = null,
    spacing: Dp = FinoraSpacing.md,
    pill: @Composable () -> Unit,
) {
    val expressionHeight = lineHeight(MaterialTheme.typography.bodyLarge)
    val amountHeight = lineHeight(maxFontSize, AMOUNT_LINE_HEIGHT)
    val errorStyle = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center)
    val errors = AmountErrors.map { stringResource(it) }
    val measurer = rememberTextMeasurer(cacheSize = errors.size)
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                Box(contentAlignment = Alignment.Center) {
                    if (calculator.active) {
                        ExpressionLine(calculator, symbols)
                    } else if (caption != null) {
                        Text(
                            caption,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            {
                Box(contentAlignment = Alignment.Center) {
                    EditorAmount(
                        sign = sign,
                        amountText = amountText,
                        currencySymbol = currencySymbol,
                        symbols = symbols,
                        isError = error != null,
                        maxFontSize = maxFontSize,
                        // While the calculator is open its expression carries the caret and the amount is only the result.
                        caret = caret.takeUnless { calculator.active },
                    )
                }
            },
            {
                Box(contentAlignment = Alignment.Center) {
                    if (error != null) {
                        ErrorNote(error, errorStyle, autoSize = TextAutoSize.StepBased(MinErrorSize, errorStyle.fontSize))
                    }
                }
            },
            { Box { pill() } },
        ),
        modifier = modifier,
    ) { (expressionSlot, amountSlot, errorSlot, pillSlot), constraints ->
        val width = constraints.maxWidth
        fun measure(slot: List<Measurable>, height: Int) = slot.single().measure(Constraints.fixed(width, height))
        // The slots are sized from what they may ever show, never from what they show now, so nothing moves.
        val pillPlaceable = pillSlot.single().measure(Constraints(maxWidth = width))
        val expression = measure(expressionSlot, expressionHeight.roundToPx())
        val tallestError = errors.maxOf { measurer.measure(it, errorStyle, constraints = Constraints(maxWidth = width)).size.height }
        val gap = spacing.roundToPx()
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight - pillPlaceable.height - expression.height else Constraints.Infinity
        val amountPx = amountHeight.roundToPx().coerceAtMost(room - gap).coerceAtLeast(0)
        val errorPx = maxOf(gap, tallestError).coerceAtMost(room - amountPx).coerceAtLeast(0)
        val rows = listOf(expression, measure(amountSlot, amountPx), measure(errorSlot, errorPx), pillPlaceable)
        layout(width, rows.sumOf { it.height }) {
            var y = 0
            rows.forEach {
                it.placeRelative((width - it.width) / 2, y)
                y += it.height
            }
        }
    }
}

/** Smallest error text, used only when a large font scale meets a short screen: still about 16dp there. */
private val MinErrorSize = 8.sp

/** The calculator's expression with its caret; tapping it places the caret. */
@Composable
internal fun ExpressionLine(calculator: AmountCalculatorState, symbols: DecimalFormatSymbols) {
    val expression = calculator.expression
    var map by remember { mutableStateOf<CaretMap?>(null) }
    Text(
        AmountExpression.format(expression, symbols.groupingSeparator, symbols.decimalSeparator),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { map = TextCaretMap(it) },
        modifier = Modifier
            .endClipped()
            .textCaret(
                shown = calculator.caretShown,
                displayOffset = AmountExpression.rawToDisplay(
                    expression,
                    calculator.caret,
                    symbols.groupingSeparator
                ),
                onTap = {
                    calculator.place(
                        AmountExpression.displayToRaw(
                            expression,
                            it,
                            symbols.groupingSeparator
                        )
                    )
                },
            ) { map },
    )
}

/** Step for up to 11 characters ("−12 345.67 $"). */
private val LongAmountSize = 46.sp

/** Step for up to 14 characters. */
private val LongerAmountSize = 38.sp

/** The last step, for the longest numbers. */
private val LongestAmountSize = 30.sp

/** Big-amount size that keeps long numbers on one line, capped at [max]. */
private fun amountFontSize(length: Int, max: TextUnit): TextUnit {
    val step = when {
        length <= 8 -> LargeAmountSize
        length <= 11 -> LongAmountSize
        length <= 14 -> LongerAmountSize
        else -> LongestAmountSize
    }
    return if (step.value > max.value) max else step
}

/** An amount lights up as it is typed; over the details it is not typed, it is opened. */
internal fun amountMotion(figure: FigureSize?): FigureMotion = if (figure == FigureSize.Details) FigureMotion.None else FigureMotion.Typed

/**
 * The huge amount: a muted sign, the typed number with small decimals, then the symbol ("−1 234.50 $").
 * With a [caret] (the keypad screen), tapping the number places the keypad's caret at the nearest character
 * boundary and draws it there. Always one line: what the size steps leave too wide (a long number at a large font
 * scale) is scaled down.
 */
@Composable
internal fun EditorAmount(
    sign: String,
    amountText: String,
    currencySymbol: String,
    symbols: DecimalFormatSymbols,
    isError: Boolean,
    maxFontSize: TextUnit = LargeAmountSize,
    figure: FigureSize? = FigureSize.Keypad,
    caret: AmountCaret? = null,
) {
    val formatted = editorAmountDisplay(amountText, currencySymbol, symbols)
    // The space before the symbol does not count towards the size steps.
    val size = amountFontSize(sign.length + formatted.length - 1, maxFontSize)
    val style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size * AMOUNT_LINE_HEIGHT)
    val motion = amountMotion(figure)
    val color = when {
        isError -> MaterialTheme.colorScheme.error
        amountText.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.shrinkToFit().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        if (sign.isNotEmpty()) MainFigure(sign, figure, style, MaterialTheme.colorScheme.onSurfaceVariant)
        if (caret == null) {
            MainFigure(formatted, figure, style, color, motion = motion)
        } else {
            var map by remember { mutableStateOf<CaretMap?>(null) }
            MainFigure(
                formatted,
                figure,
                style,
                color,
                motion = motion,
                onCaretMap = { map = it },
                modifier = Modifier.textCaret(
                    shown = caret.shown,
                    displayOffset = AmountKeypad.rawToDisplay(amountText, caret.indexIn(amountText)),
                    onTap = { caret.place(amountText, AmountKeypad.displayToRaw(amountText, it)) },
                ) { map },
            )
        }
    }
}

/** One-line content that stays centred while it fits and shows its end (clipping the start) once it does not. */
private fun Modifier.endClipped(): Modifier = this
    .clipToBounds()
    .layout { measurable, constraints ->
        val placeable =
            measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val width = placeable.width.coerceAtMost(constraints.maxWidth)
        layout(width, placeable.height) { placeable.place(width - placeable.width, 0) }
    }

/**
 * Tap-to-place and drawing of a keypad caret on one line (the amount, or the calculator's expression), whose places [map]
 * knows. [displayOffset] is the caret's offset in the displayed text; [onTap] gets the display offset nearest to a tap and
 * maps it back to the caller's raw text. The caret is a 2dp bar in the colour of a text cursor, drawn only while [shown], that blinks
 * (static with reduce motion) and stays solid for a moment after each move.
 */
@Composable
private fun Modifier.textCaret(
    shown: Boolean,
    displayOffset: Int,
    onTap: (Int) -> Unit,
    map: () -> CaretMap?,
): Modifier {
    val tap by rememberUpdatedState(onTap)
    val reduceMotion = rememberReduceMotion()
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(shown, reduceMotion, displayOffset) {
        visible = true
        if (!shown || reduceMotion) return@LaunchedEffect
        while (true) {
            delay(CaretBlinkMillis)
            visible = !visible
        }
    }
    val color = MaterialTheme.mark
    return this
        .pointerInput(Unit) {
            detectTapGestures { position ->
                val places = map() ?: return@detectTapGestures
                tap(places.offsetAt(position.x))
            }
        }
        .drawWithContent {
            drawContent()
            val places = map()
            if (!shown || !visible || places == null) return@drawWithContent
            val width = CaretWidth.toPx()
            drawRect(
                color,
                topLeft = Offset(places.xOf(displayOffset) - width / 2, 0f),
                size = Size(width, places.height)
            )
        }
}

private const val CaretBlinkMillis = 530L

/** Width of the keypad caret. */
private val CaretWidth = 2.dp
