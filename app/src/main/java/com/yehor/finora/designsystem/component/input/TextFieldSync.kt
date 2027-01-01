package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

// The shared fields run on TextFieldState, while view models keep plain strings. This file keeps the two in step.

/**
 * Decides whether a value from outside replaces the typed text. The owner may answer late: while the user types "abc"
 * it can still send back "a". Such an echo of reported text is ignored; any other value is a real change and wins.
 */
internal class TextSync(initial: String) {
    /** The last text both sides agreed on, or that was reported. */
    private var known = initial

    /** Reported and not echoed yet, oldest first. */
    private val waiting = ArrayDeque<String>()

    /** The field now holds [text]; true when the owner has to be told. */
    fun onTyped(text: String): Boolean {
        if (text == known) return false
        known = text
        waiting.addLast(text)
        return true
    }

    /** The owner sent [value] while the field holds [current]; returns the text to set, or null to leave the field. */
    fun onValue(value: String, current: String): String? {
        if (value == current) {
            waiting.clear()
            known = value
            return null
        }
        val echo = waiting.indexOf(value)
        if (echo >= 0) {
            repeat(echo + 1) { waiting.removeFirst() }
            return null
        }
        waiting.clear()
        known = value
        return value
    }
}

/**
 * A [TextFieldState] that follows [value] and reports typing through [onValueChange]. An owner that refuses some input
 * must refuse it with an `InputTransformation` (e.g. [digitsOnly]): keeping the old [value] is not seen as a change.
 */
@Composable
internal fun rememberSyncedTextFieldState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val sync = remember { TextSync(value) }
    val report by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        sync.onValue(value, state.text.toString())?.let(state::setTextAndPlaceCursorAtEnd)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (sync.onTyped(it)) report(it) }
    }
    return state
}

/** Accepts digits only, at most [maxLength] of them; any other edit is undone as a whole. */
fun digitsOnly(maxLength: Int): InputTransformation = InputTransformation {
    val text = asCharSequence()
    if (text.length > maxLength || !text.all(Char::isDigit)) revertAllChanges()
}

/**
 * For a signed amount: a minus typed anywhere changes the sign instead of standing in the middle of the number. The cursor stays
 * at its digit.
 */
val MinusFlipsSign: InputTransformation = InputTransformation {
    val flipped = flippedSign(asCharSequence().toString(), selection.end) ?: return@InputTransformation
    replace(0, length, flipped.first)
    placeCursorBeforeCharAt(flipped.second)
}

/** [text] with one minus at its start or none, and where its [cursor] goes; null when the minuses are fine as they are. */
internal fun flippedSign(text: String, cursor: Int): Pair<String, Int>? {
    val minuses = text.count { it in Minuses }
    if (minuses == 0 || (minuses == 1 && text.startsWith('-'))) return null
    val sign = if (minuses % 2 == 1) "-" else ""
    return sign + text.filterNot { it in Minuses } to sign.length + text.take(cursor).count { it !in Minuses }
}

/** Keyboards have different ones on their minus key. */
private val Minuses = setOf('-', '−', '–')

/** [action] in place of the keyboard's default action; null keeps the default. */
internal fun imeAction(action: (() -> Unit)?): KeyboardActionHandler? = action?.let { KeyboardActionHandler { _ -> it() } }
