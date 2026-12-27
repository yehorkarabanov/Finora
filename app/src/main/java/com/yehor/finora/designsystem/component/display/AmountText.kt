package com.yehor.finora.designsystem.component.display

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import kotlin.math.max

/**
 * Formatted amount on one line, with the decimals small (see [smallAmountSize]) in the amount's own colour; a changed
 * value slides in vertically. Pass [symbol] to draw the currency symbol after the amount at the same small size.
 */
@Composable
fun AmountText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    symbol: String? = null,
    /** Of the decimals and the symbol; [color] when it is not given. */
    tail: Color = color,
    /** The text layout, e.g. to place a caret; only reliable with `animate = false` (a roll lays out two values). */
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val reduce = rememberReduceMotion()
    if (!animate || reduce) {
        Text(styledAmount(text, style, color, symbol, tail), style = style, color = color, maxLines = 1, modifier = modifier, onTextLayout = onTextLayout)
        return
    }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            // A bigger value enters from below, a smaller one from above.
            val dir = if ((targetState.numericValue() ?: 0.0) >= (initialState.numericValue() ?: 0.0)) 1 else -1
            (slideInVertically(FinoraMotion.fade()) { it / 2 * dir } + fadeIn(FinoraMotion.fade())) togetherWith
                    (slideOutVertically(FinoraMotion.fade()) { -it / 2 * dir } + fadeOut(
                        FinoraMotion.reducedFade()
                    )) using
                SizeTransform(clip = false) { _, _ -> FinoraMotion.settle() }
        },
        label = "amount",
    ) { value ->
        Text(styledAmount(value, style, color, symbol, tail), style = style, color = color, maxLines = 1, onTextLayout = onTextLayout)
    }
}

private fun String.numericValue(): Double? {
    val cleaned = filter { it.isDigit() || it == '.' || it == ',' || it == '-' }
    val sep = cleaned.indexOfLast { it == '.' || it == ',' }
    val normalized = if (sep >= 0) {
        cleaned.substring(0, sep).filter { it.isDigit() || it == '-' } + "." + cleaned.substring(sep + 1)
    } else {
        cleaned
    }
    return normalized.toDoubleOrNull()
}

/** A formatted amount split for styling: [whole] and [suffix] at full size, [fraction] small. */
internal data class AmountParts(val whole: String, val fraction: String, val suffix: String)

// Whole part, then a separator with one or two digits, then an optional non-digit currency suffix ("48.20 $").
private val AmountPattern = Regex("""^(.*?)([.,]\d{1,2})(\s*\D+)?$""")

/**
 * Splits [text] into whole part, fraction tail (separator + decimals) and an optional currency suffix. The
 * separator counts as decimal only when one or two digits follow it and nothing but a non-digit suffix comes
 * after, so grouped whole numbers such as "1,234" or "1.234.567" stay whole.
 */
internal fun splitAmount(text: String): AmountParts {
    val match = AmountPattern.matchEntire(text) ?: return AmountParts(text, "", "")
    val (whole, fraction, suffix) = match.destructured
    return AmountParts(whole, fraction, suffix)
}

/** Size of the decimals and the small currency symbol of an amount drawn at [base]: 60% of it, never below 11sp. */
internal fun smallAmountSize(base: TextUnit): TextUnit =
    if (base.isSpecified) max(base.value * SMALL_PART, MIN_TEXT_SP).sp else base

private const val SMALL_PART = 0.6f
private const val MIN_TEXT_SP = 11f

/** The fraction tail (see [splitAmount]) and [symbol] are small; the size alone sets them apart, the colour stays. */
internal fun styledAmount(text: String, style: TextStyle, color: Color, symbol: String? = null, tail: Color = color): AnnotatedString =
    buildAnnotatedString {
        val small = SpanStyle(color = tail, fontSize = smallAmountSize(style.fontSize))
        val (whole, fraction, suffix) = splitAmount(text)
        append(whole)
        if (fraction.isNotEmpty()) withStyle(small) { append(fraction) }
        append(suffix)
        if (symbol != null) withStyle(small) { append(" $symbol") }
    }
