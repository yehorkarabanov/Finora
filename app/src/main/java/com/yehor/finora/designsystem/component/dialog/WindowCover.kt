package com.yehor.finora.designsystem.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** True while something hides the whole app: the app lock. Android puts every new window on top, the lock included. */
val LocalWindowCover = staticCompositionLocalOf<StateFlow<Boolean>> { MutableStateFlow(false) }

/**
 * Whether the caller's window may be there: one that is about to open waits until the app is not covered any more, one that
 * was open before stays below the cover with its state.
 */
@Composable
internal fun rememberMayOpen(): Boolean {
    val covered by LocalWindowCover.current.collectAsState()
    // Nothing but this composition reads it, so it needs no state of its own.
    val opened = remember { booleanArrayOf(false) }
    if (!covered) opened[0] = true
    return opened[0]
}
