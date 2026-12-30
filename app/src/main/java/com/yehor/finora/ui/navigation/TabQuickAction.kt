package com.yehor.finora.ui.navigation

import kotlinx.coroutines.launch
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.LazyListState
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
fun <T> QuickActionEffect(events: ReceiveChannel<T>?, onAction: (T) -> Unit) {
    if (events == null) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(events, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                latestOnAction(events.receive())
            }
        }
    }
}

/** A month asked for from the bar: [onMonth] shows it, and the page goes to its top, where the period says which it is. */
@Composable
fun MonthRequestEffect(months: ReceiveChannel<Int>?, list: LazyListState, onMonth: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    QuickActionEffect(months) { monthsBack ->
        onMonth(monthsBack)
        // A touch cancels the scroll, not the taking of events.
        scope.launch { if (reduceMotion) list.scrollToItem(0) else list.animateScrollToItem(0) }
    }
}
