package com.yehor.finora.ui.navigation

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * What a tab root held before a reset, enough for `restore` ("Undo"). Each root's view model defines
 * its own next to its state. A plain marker, not sealed: the implementations live with their view
 * models, in other packages than this one.
 */
interface TabSnapshot

/** Implemented by the view models of tab roots that have state a re-tap resets. */
interface ResettableTab {
    /**
     * Resets to the default state (what a fresh launch shows). Returns a snapshot for "Undo", or null
     * when there was nothing to reset: then nothing changes and nothing is redrawn.
     */
    fun resetToDefault(): TabSnapshot?

    fun restore(snapshot: TabSnapshot)
}

/**
 * A re-tap event channel. CONFLATED, never an unbuffered SharedFlow: the event is sent right after the
 * history is popped, while the root is not drawn yet, so it must wait for the collector, and several
 * taps before it arrives mean one reset.
 */
internal fun newReselectChannel(): Channel<Unit> = Channel(Channel.CONFLATED)

/**
 * A re-tap of [tab] while it is current: resets [resettable], hands a non-null snapshot to
 * [onSnapshot] (with the owner, for "Undo") and scrolls the list to the top. Accounts passes `resettable = null` (nothing to reset).
 *
 * Events are taken only while the root is STARTED. The navigator pops the history before it sends, so
 * the root may not be on screen yet; the CONFLATED channel holds the event until it is, and a hidden
 * root does not consume one. The effect's keys are stable, so re-entering composition neither
 * double-consumes nor drops an event.
 */
@Composable
fun TabReselectEffect(
    tab: Tab,
    navigator: FinoraNavigator,
    listState: LazyListState,
    resettable: ResettableTab?,
    onSnapshot: (ResettableTab, TabSnapshot) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestResettable by rememberUpdatedState(resettable)
    val latestOnSnapshot by rememberUpdatedState(onSnapshot)
    LaunchedEffect(tab, navigator, listState, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val events = navigator.reselectEvents(tab)
            while (true) {
                events.receive()
                handleReselect(
                    resettable = latestResettable,
                    onSnapshot = latestOnSnapshot,
                    canScrollBackward = { listState.canScrollBackward },
                    scrollToTop = { listState.animateScrollToItem(0) },
                )
            }
        }
    }
}

/**
 * One re-tap: the reset first (so it happens whatever the scroll does), then the scroll to the top.
 * A user touch during the scroll animation cancels it with a CancellationException; that must not end
 * the collector, so it is swallowed unless the collecting coroutine itself was cancelled.
 */
internal suspend fun handleReselect(
    resettable: ResettableTab?,
    onSnapshot: (ResettableTab, TabSnapshot) -> Unit,
    canScrollBackward: () -> Boolean,
    scrollToTop: suspend () -> Unit,
) {
    resettable?.let { owner -> owner.resetToDefault()?.let { onSnapshot(owner, it) } }
    if (!canScrollBackward()) return
    try {
        scrollToTop()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
}
