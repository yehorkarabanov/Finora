package com.yehor.finora.ui.operations

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * Close-with-animation for an entry the dialog scene would otherwise remove at once: [dismiss] runs the exit
 * transition of [visible], and only when it has settled hidden does [onDismissed] (`goBack`) run, exactly once.
 * Repeated dismiss requests (a second scrim tap, a scrim tap after Save) are ignored.
 */
@Stable
internal class AnimatedDismiss(private val onDismissed: () -> Unit) {
    /** Drives the overlay's AnimatedVisibility: starts hidden with the target visible, so the enter plays. */
    val visible = MutableTransitionState(false).apply { targetState = true }
    private var requested = false
    private var fired = false

    fun dismiss() {
        if (requested) return
        requested = true
        visible.targetState = false
    }

    /** Call when [visible] may have settled; fires [onDismissed] once, and only after [dismiss]. */
    fun onTransitionSettled() {
        if (!requested || fired) return
        if (visible.isIdle && !visible.currentState) {
            fired = true
            onDismissed()
        }
    }
}

/** An [AnimatedDismiss] that watches its own transition and calls the latest [onDismissed] once it settles hidden. */
@Composable
internal fun rememberAnimatedDismiss(onDismissed: () -> Unit): AnimatedDismiss {
    val latest by rememberUpdatedState(onDismissed)
    val dismiss = remember { AnimatedDismiss { latest() } }
    LaunchedEffect(dismiss) {
        snapshotFlow { dismiss.visible.isIdle && !dismiss.visible.currentState }
            .collect { settledHidden -> if (settledHidden) dismiss.onTransitionSettled() }
    }
    return dismiss
}
