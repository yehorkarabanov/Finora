package com.yehor.finora.ui.operations

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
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
 * also is the gap above the pill, at least [spacing].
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
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val expressionStyle = MaterialTheme.typography.bodyLarge
        Box(Modifier.height(lineHeight(expressionStyle.fontSize, expressionStyle.lineHeight.value / expressionStyle.fontSize.value)), Alignment.Center) {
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
        Box(Modifier.height(lineHeight(maxFontSize, AMOUNT_LINE_HEIGHT)), Alignment.Center) {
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
        ErrorSlot(error, spacing)
        pill()
    }
}

/** Height of one line of [fontSize]. Large font scales grow big text less, so the font size is what gets scaled. */
@Composable
private fun lineHeight(fontSize: TextUnit, ratio: Float): Dp = with(LocalDensity.current) { fontSize.toDp() * ratio }

/** [error] in a place as tall as the tallest of [AmountErrors] at this width and font scale, at least [minHeight]. */
@Composable
private fun ErrorSlot(error: String?, minHeight: Dp) {
    val style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center)
    val errors = AmountErrors.map { stringResource(it) }
    val measurer = rememberTextMeasurer(cacheSize = errors.size)
    Box(
        Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val width = Constraints(maxWidth = constraints.maxWidth)
                val tallest = errors.maxOf { measurer.measure(it, style, constraints = width).size.height }
                val height = maxOf(minHeight.roundToPx(), tallest)
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (error != null) Text(error, style = style, color = MaterialTheme.colorScheme.error)
    }
}

/** The calculator's expression with its caret; tapping it places the caret. */
@Composable
private fun ExpressionLine(calculator: AmountCalculatorState, symbols: DecimalFormatSymbols) {
    val expression = calculator.expression
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        AmountExpression.format(expression, symbols.groupingSeparator, symbols.decimalSeparator),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout = it },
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
            ) { layout },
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

/**
 * The huge amount: a muted sign, the typed number with its decimals dimmed, then the symbol ("−1 234.50 $").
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
    caret: AmountCaret? = null,
) {
    val formatted = editorAmountDisplay(amountText, currencySymbol, symbols)
    // The space before the symbol does not count towards the size steps.
    val size = amountFontSize(sign.length + formatted.length - 1, maxFontSize)
    val style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size * AMOUNT_LINE_HEIGHT)
    val color = when {
        isError -> MaterialTheme.colorScheme.error
        amountText.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.shrinkToFit().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        if (sign.isNotEmpty()) Text(sign, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (caret == null) {
            AmountText(formatted, style = style, color = color, animate = false)
        } else {
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            AmountText(
                formatted,
                style = style,
                color = color,
                animate = false,
                onTextLayout = { layout = it },
                modifier = Modifier.textCaret(
                    shown = caret.shown,
                    displayOffset = AmountKeypad.rawToDisplay(amountText, caret.indexIn(amountText)),
                    onTap = { caret.place(amountText, AmountKeypad.displayToRaw(amountText, it)) },
                ) { layout },
            )
        }
    }
}

/** One-line content that is scaled down, never wrapped, when it is wider than the room it gets. */
private fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = placeable.width.coerceAtMost(constraints.maxWidth)
    val fit = if (placeable.width == 0) 1f else width.toFloat() / placeable.width
    layout(width, placeable.height) {
        placeable.placeWithLayer((width - placeable.width) / 2, 0) {
            scaleX = fit
            scaleY = fit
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
 * Tap-to-place and drawing of a keypad caret on one line of text (the amount, or the calculator's expression).
 * [displayOffset] is the caret's offset in the laid-out text; [onTap] gets the display offset nearest to a tap and
 * maps it back to the caller's raw text. The caret is a 2dp primary bar, drawn only while [shown], that blinks
 * (static with reduce motion) and stays solid for a moment after each move.
 */
@Composable
private fun Modifier.textCaret(
    shown: Boolean,
    displayOffset: Int,
    onTap: (Int) -> Unit,
    layout: () -> TextLayoutResult?,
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
    val color = MaterialTheme.colorScheme.primary
    return this
        .pointerInput(Unit) {
            detectTapGestures { position ->
                val result = layout() ?: return@detectTapGestures
                tap(result.getOffsetForPosition(position))
            }
        }
        .drawWithContent {
            drawContent()
            val result = layout()
            if (!shown || !visible || result == null) return@drawWithContent
            val rect =
                result.getCursorRect(displayOffset.coerceIn(0, result.layoutInput.text.length))
            val width = CaretWidth.toPx()
            drawRect(
                color,
                topLeft = Offset(rect.left - width / 2, rect.top),
                size = Size(width, rect.height)
            )
        }
}

private const val CaretBlinkMillis = 530L

/** Width of the keypad caret. */
private val CaretWidth = 2.dp
