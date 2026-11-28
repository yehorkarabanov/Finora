package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * Runs [onAction] for each quick action (long press on the tab's nav item) sent on [events]; null means
 * the screen is not the tab root and takes none.
 *
 * Same shape as [TabReselectEffect]: events are taken only while the root is STARTED. The navigator
 * sends right after it pops the history, so the root may not be on screen yet; the CONFLATED channel
 * holds the event until it is.
 */
@Composable
fun QuickActionEffect(events: ReceiveChannel<Unit>?, onAction: () -> Unit) {
    if (events == null) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(events, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                events.receive()
                latestOnAction()
            }
        }
    }
}
