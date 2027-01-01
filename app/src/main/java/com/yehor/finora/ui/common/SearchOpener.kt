package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A search that is a button until it is needed, in a look with widgets. With text in it the field is there anyway. */
@Stable
class SearchOpener internal constructor(
    open: MutableState<Boolean>,
    private val scope: CoroutineScope,
    private val keyboard: SoftwareKeyboardController?,
) {
    var open: Boolean by open

    /** Goes on the field. */
    val focus = FocusRequester()

    /** Opens the field and the keyboard. */
    fun show() {
        open = true
        scope.launch {
            // The field that has just opened is there with the next frame.
            withFrameNanos {}
            // show() matters when the field already has focus but the keyboard was dismissed.
            if (focus.requestFocus()) keyboard?.show()
        }
    }
}

/** [isEmpty]: nothing is being searched for, so the field closes with the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberSearchOpener(isEmpty: Boolean): SearchOpener {
    val open = rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val opener = remember(open, scope, keyboard) { SearchOpener(open, scope, keyboard) }
    EmptySearchEffect(WindowInsets.isImeVisible, isEmpty) { opener.open = false }
    return opener
}

/**
 * Calls [onClose] when the keyboard has gone and the search is empty: nobody is searching any more. A field without text also
 * goes when its text is cleared after that. Before the keyboard has come, or with one that is not on the screen, nothing closes.
 */
@Composable
internal fun EmptySearchEffect(keyboardShown: Boolean, isEmpty: Boolean, onClose: () -> Unit) {
    var hasShown by remember { mutableStateOf(false) }
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(keyboardShown, isEmpty) {
        if (keyboardShown) {
            hasShown = true
        } else if (hasShown && isEmpty) {
            hasShown = false
            close()
        }
    }
}
