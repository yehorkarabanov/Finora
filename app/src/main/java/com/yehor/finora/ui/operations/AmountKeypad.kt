package com.yehor.finora.ui.operations

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.KeypadNumStyle
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.mark
import java.math.BigDecimal

/**
 * Pure editing rules for the on-screen amount keypad. The amount is kept as plain text with
 * '.' as the decimal separator; [AmountParser][com.yehor.finora.domain.money.AmountParser]
 * stays the single source of validation.
 */
object AmountKeypad {
    const val BACKSPACE = "⌫"
    const val DECIMAL = "."

    /** The amount pad, row-major, 4 rows of 3 keys (the phone-calculator order, like the calculator pad). */
    val PAD_KEYS: List<String> = listOf("7", "8", "9", "4", "5", "6", "1", "2", "3", "0", DECIMAL, BACKSPACE)

    /** Integer digits accepted from the keypad; larger amounts are out of range anyway. */
    const val MAX_INTEGER_DIGITS = 12

    /** The text after a key press and the caret (a raw index into [text]) after it. */
    data class Edit(val text: String, val caret: Int)

    /** Applies one key press at the end of [current]; see the caret overload. */
    fun applyKey(current: String, key: String, scale: Int): String =
        applyKey(current, current.length, key, scale).text

    /**
     * Applies one key press at [caret] (a raw index into [current], clamped). Digits and the decimal
     * key insert at the caret, backspace deletes the character before it. A key that would make the
     * text invalid for a currency with [scale] fraction digits is ignored (text and caret unchanged)
     * instead of producing an error state.
     */
    fun applyKey(current: String, caret: Int, key: String, scale: Int): Edit {
        val at = caret.coerceIn(0, current.length)
        val unchanged = Edit(current, at)
        return when (key) {
            BACKSPACE -> backspace(current, at) ?: unchanged
            DECIMAL -> decimal(current, at, scale) ?: unchanged
            else -> if (key.length == 1 && key[0].isDigit()) digit(current, at, key[0], scale) ?: unchanged else unchanged
        }
    }

    private fun backspace(current: String, at: Int): Edit? {
        if (at == 0) return null
        val joined = current.removeRange(at - 1, at)
        // A deleted separator or leading digit can expose zeros in front ("105" → "05"): drop them.
        val integerEnd = joined.indexOf('.').let { if (it >= 0) it else joined.length }
        var zeros = 0
        while (zeros < integerEnd - 1 && joined[zeros] == '0') zeros++
        val stripped = joined.substring(zeros)
        val caret = (at - 1 - zeros).coerceAtLeast(0)
        // Deleting the only integer digit in front of the separator ("1.5" → ".5") leaves "0.5", caret after the 0.
        val edit = if (stripped.startsWith('.')) Edit("0$stripped", caret + 1) else Edit(stripped, caret)
        return edit.takeIf { isValid(it.text, Int.MAX_VALUE) }
    }

    private fun decimal(current: String, at: Int, scale: Int): Edit? {
        if (scale <= 0 || '.' in current) return null
        // In front of a lone "0" the separator goes after it ("0" → "0."), not "0.0".
        val pos = if (at == 0 && current.startsWith('0')) 1 else at
        if (current.length - pos > scale) return null
        // In front of every digit the integer part becomes "0".
        return if (pos == 0) Edit("0.$current", 2) else Edit(current.substring(0, pos) + "." + current.substring(pos), pos + 1)
    }

    private fun digit(current: String, at: Int, key: Char, scale: Int): Edit? {
        val dot = current.indexOf('.')
        val integer = if (dot >= 0) current.substring(0, dot) else current
        // A lone leading "0" is replaced by the digit typed right after it.
        if (integer == "0" && at == 1) return Edit(key + current.substring(1), 1)
        val text = current.substring(0, at) + key + current.substring(at)
        return Edit(text, at + 1).takeIf { isValid(text, scale) }
    }

    /** Separator count, fraction length, integer length and no leading zero ("05"). */
    private fun isValid(text: String, scale: Int): Boolean {
        val dot = text.indexOf('.')
        if (dot >= 0 && text.indexOf('.', dot + 1) >= 0) return false
        val integer = if (dot >= 0) text.substring(0, dot) else text
        if (dot >= 0 && text.length - dot - 1 > scale) return false
        if (integer.length > MAX_INTEGER_DIGITS) return false
        return !(integer.length > 1 && integer[0] == '0')
    }

    /**
     * Maps a raw caret index in [text] to an offset in [format]'s output. A caret on a group boundary
     * sits right after the digit before it (before the grouping separator); an empty integer part is
     * shown as "0", so its caret sits after that zero. The formatted number is a prefix of the shown
     * amount (the currency symbol follows it), so the offset is valid in the full amount too.
     */
    fun rawToDisplay(text: String, caret: Int): Int {
        val at = caret.coerceIn(0, text.length)
        val dot = text.indexOf('.')
        val n = if (dot >= 0) dot else text.length
        // Grouping separators before integer position i sit at boundaries p in 1 until i with (n - p) % 3 == 0.
        fun integerOffset(i: Int): Int = if (n == 0) 1 else i + (1 until i).count { (n - it) % 3 == 0 }
        return if (at <= n) integerOffset(at) else integerOffset(n) + (at - n)
    }

    /** Maps an offset in [format]'s output (or past it, e.g. on the currency symbol) to the raw caret before it. */
    fun displayToRaw(text: String, offset: Int): Int =
        (text.length downTo 0).firstOrNull { rawToDisplay(text, it) <= offset } ?: 0

    /** Adds a whole [increment] to the current amount, keeping whatever fraction was typed. */
    fun add(current: String, increment: Int): String {
        val base = current.trimEnd('.').toBigDecimalOrNull() ?: BigDecimal.ZERO
        val sum = base + increment.toBigDecimal()
        return if (sum.signum() == 0) "0" else sum.stripTrailingZeros().toPlainString()
    }

    /**
     * Formats typed text for display with locale grouping, keeping a trailing separator and
     * trailing fraction zeros exactly as typed (so "12." and "12.50" render as typed).
     */
    fun format(text: String, groupingSeparator: Char, decimalSeparator: Char): String {
        val source = text.ifEmpty { "0" }
        val dot = source.indexOf('.')
        val integer = if (dot >= 0) source.substring(0, dot) else source
        val fraction = if (dot >= 0) source.substring(dot + 1) else null
        val grouped = integer.ifEmpty { "0" }
            .reversed()
            .chunked(3)
            .joinToString(groupingSeparator.toString())
            .reversed()
        return if (fraction == null) grouped else "$grouped$decimalSeparator$fraction"
    }
}

/**
 * Where the keypad edits the amount: a raw index into the amount text. The caret belongs to the text it was
 * last placed or edited for. [observe] sees every shown amount; once the amount changes from outside the
 * keypad (quick amounts, clear, prefill, currency change) the caret is forgotten and sits at the end, even if
 * a later change brings the same text back. Shared by the big amount (tap to place) and the [NumberPad].
 */
@Stable
internal class AmountCaret private constructor(text: String?, index: Int, shown: Boolean) {
    private var text by mutableStateOf(text)
    private var index by mutableIntStateOf(index)

    // The text a keypad edit started from, until the edited text is observed: a frame that still shows it
    // is the edit catching up, not an outside change.
    private var editedFrom: String? = null

    /** True once the user has placed the caret by tapping the amount; only then is it drawn. */
    var shown by mutableStateOf(shown)
        private set

    /** The caret in [current]: where it was left if [current] is the text it belongs to, otherwise the end. */
    fun indexIn(current: String): Int = if (current == text) index.coerceIn(0, current.length) else current.length

    /** Applies [key] at the caret and returns the new text; the caret moves with the edit. */
    fun applyKey(current: String, key: String, scale: Int): String {
        val edit = AmountKeypad.applyKey(current, indexIn(current), key, scale)
        editedFrom = current
        text = edit.text
        index = edit.caret
        return edit.text
    }

    /** Puts the caret at raw index [raw] of [current] (a tap on the amount) and shows it. */
    fun place(current: String, raw: Int) {
        editedFrom = null
        text = current
        index = raw.coerceIn(0, current.length)
        shown = true
    }

    /**
     * Reports the amount now shown. Any text other than the caret's own (or the text a keypad edit is still
     * replacing) is an outside change: the caret is forgotten and falls back to the end.
     */
    fun observe(current: String) {
        when {
            current == text -> editedFrom = null
            current == editedFrom -> Unit
            text != null -> {
                text = null
                editedFrom = null
            }
        }
    }

    companion object {
        fun initial() = AmountCaret(null, 0, false)

        val Saver: Saver<AmountCaret, Any> = listSaver(
            save = { listOf(it.text ?: "", it.text != null, it.index, it.shown) },
            restore = { AmountCaret((it[0] as String).takeIf { _ -> it[1] as Boolean }, it[2] as Int, it[3] as Boolean) },
        )
    }
}

/**
 * A saved [AmountCaret] for the shown [amountText], which it [observes][AmountCaret.observe] on every
 * composition. A change of [inputs] (e.g. the transfer side being edited) starts a fresh one at the end.
 */
@Composable
internal fun rememberAmountCaret(amountText: String, vararg inputs: Any?): AmountCaret {
    val caret = rememberSaveable(*inputs, saver = AmountCaret.Saver) { AmountCaret.initial() }
    SideEffect { caret.observe(amountText) }
    return caret
}

/**
 * The borderless 3×4 amount keypad ([AmountKeypad.PAD_KEYS]): 7 8 9 on top, then 0, the decimal key and backspace.
 * The keys stand straight on the page: neither a key nor all of them have a card. In a look with dots what is no digit is
 * quieter than the digits, and AC has the colour of a mark. A press shows a circular wash and a slight springy shrink; long-pressing backspace clears the amount.
 * With [calculator] it becomes the 5-row calculator pad ([AmountExpression.PAD_KEYS], 4 keys a row), where the
 * decimal key is always enabled and `=` follows [equalsEnabled].
 */
@Composable
internal fun NumberPad(
    decimalLabel: String,
    decimalEnabled: Boolean,
    onKey: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    /** Row height; short screens pass less, never below the 48dp touch target. */
    keyHeight: Dp = Dimens.Editor.DefaultKeyHeight,
    calculator: Boolean = false,
    equalsEnabled: Boolean = true,
) {
    val keys = if (calculator) AmountExpression.PAD_KEYS else AmountKeypad.PAD_KEYS
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        keys.chunked(if (calculator) AmountExpression.PAD_COLUMNS else 3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    KeypadKey(
                        key = key,
                        decimalLabel = decimalLabel,
                        enabled = when (key) {
                            AmountKeypad.DECIMAL -> decimalEnabled || calculator
                            AmountExpression.EQUALS -> equalsEnabled
                            else -> true
                        },
                        onKey = onKey,
                        onClear = onClear,
                        keyHeight = keyHeight.coerceAtLeast(FinoraSize.touch),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * The glyph and spoken description of a calculator key (operators, brackets, `%`, `AC`, `=`); digits, decimal and
 * backspace have none. [lift] is an optical correction: brackets reach below the baseline, so centred text sits low.
 */
private data class OperatorKey(val glyph: String, @StringRes val description: Int, val lift: Dp = 0.dp)

private val OperatorKeys = mapOf(
    AmountExpression.PLUS to OperatorKey("+", R.string.calculator_key_plus),
    AmountExpression.MINUS to OperatorKey("−", R.string.calculator_key_minus),
    AmountExpression.TIMES to OperatorKey("×", R.string.calculator_key_times),
    AmountExpression.DIVIDE to OperatorKey("÷", R.string.calculator_key_divide),
    AmountExpression.CLEAR to OperatorKey("AC", R.string.calculator_key_clear),
    AmountExpression.PARENS to OperatorKey("( )", R.string.calculator_key_parens, lift = Dimens.Editor.BracketLift),
    AmountExpression.PERCENT to OperatorKey("%", R.string.calculator_key_percent),
    AmountExpression.EQUALS to OperatorKey("=", R.string.calculator_key_equals),
)

@Composable
private fun operatorColor(key: String): Color = when {
    !hasDots() -> MaterialTheme.colorScheme.primary
    key == AmountExpression.CLEAR -> MaterialTheme.mark
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadKey(
    key: String,
    decimalLabel: String,
    enabled: Boolean,
    onKey: (String) -> Unit,
    onClear: () -> Unit,
    keyHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val backspaceLabel = stringResource(R.string.transaction_form_backspace)
    val isBackspace = key == AmountKeypad.BACKSPACE
    val isDecimal = key == AmountKeypad.DECIMAL
    val operator = OperatorKeys[key]
    val operatorLabel = operator?.let { stringResource(it.description) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    // The wash appears at once on press and fades out after release, so even a quick tap shows it.
    val wash by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed || reduceMotion) snap() else FinoraMotion.keyWash(),
        label = "keyWash",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.96f else 1f,
        animationSpec = if (reduceMotion) snap() else FinoraMotion.press,
        label = "keyScale",
    )
    val washColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(keyHeight)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = if (isBackspace) backspaceLabel else null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    onKey(key)
                },
                onLongClick = if (isBackspace) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClear()
                    }
                } else {
                    null
                },
            )
            .semantics {
                if (isBackspace) contentDescription = backspaceLabel
                if (operatorLabel != null) contentDescription = operatorLabel
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(keyHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawBehind { if (wash > 0f) drawCircle(washColor.copy(alpha = washColor.alpha * wash)) },
        ) {
            when {
                isBackspace -> Icon(
                    AppIcons.Backspace,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(IconSize.Default),
                )
                isDecimal && !enabled -> Unit
                operator != null -> Text(
                    operator.glyph,
                    style = KeypadNumStyle,
                    color = operatorColor(key).copy(alpha = if (enabled) 1f else FinoraAlpha.DISABLED),
                    modifier = Modifier.offset(y = -operator.lift),
                )
                else -> Text(
                    if (isDecimal) decimalLabel else key,
                    style = KeypadNumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
