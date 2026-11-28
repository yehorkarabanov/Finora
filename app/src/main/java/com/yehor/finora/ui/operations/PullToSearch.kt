package com.yehor.finora.ui.operations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/** Overscroll at the top of the list that arms the search focus. */
internal val PullToSearchThreshold = 64.dp

/** How far a finger has pulled the list past its top, and whether that is enough to focus search on release. */
internal class PullToSearchState(val thresholdPx: Float) {
    var pullPx by mutableFloatStateOf(0f)
        private set

    val armed: Boolean get() = pullPx >= thresholdPx

    /** Adds the unconsumed downward scroll, only from a finger: a fling that hits the top is not a pull. */
    fun onOverscroll(availableY: Float, fromUser: Boolean) {
        if (fromUser && availableY > 0f) pullPx += availableY
    }

    /** Upward movement while pulled shrinks the pull (negative [deltaY]), never below 0. */
    fun onPushBack(deltaY: Float) {
        if (deltaY < 0f) pullPx = (pullPx + deltaY).coerceAtLeast(0f)
    }

    /** Ends the pull: true when it was armed. */
    fun release(): Boolean {
        val wasArmed = armed
        pullPx = 0f
        return wasArmed
    }
}

/**
 * Never consumes, so the system stretch overscroll still shows. Push-back is not read here: the stretch effect relaxes
 * itself with an opposite-direction delta before nested scroll sees it, so [pullPushBackObserver] watches the finger.
 */
internal fun PullToSearchState.connection(onTrigger: () -> Unit): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            onOverscroll(available.y, source == NestedScrollSource.UserInput)
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (release()) onTrigger()
            return Velocity.Zero
        }
    }

/** Feeds upward finger movement to [PullToSearchState.onPushBack] without consuming anything (Initial pass). */
internal fun Modifier.pullPushBackObserver(state: PullToSearchState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { change ->
                val dy = change.position.y - change.previousPosition.y
                if (change.pressed && dy < 0f) state.onPushBack(dy)
            }
        }
    }
}
