package com.yehor.finora.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The one reset a snackbar can still undo: the snapshot and the tab root that produced it. Compared by
 * identity, so two resets in a row are two different offers.
 */
class PendingTabReset internal constructor(
    internal val owner: ResettableTab,
    internal val snapshot: TabSnapshot,
)

/**
 * Holds the latest tab reset for "Undo". The shell shows a snackbar while [pending] is set; a new reset
 * replaces the old one, a tab change or the snackbar timing out drops it. Only the filters come back:
 * the history popped by the re-tap is not restored.
 */
class TabResetUndo {
    var pending: PendingTabReset? by mutableStateOf(null)
        private set

    val hasPending: Boolean get() = pending != null

    fun offer(owner: ResettableTab, snapshot: TabSnapshot) {
        pending = PendingTabReset(owner, snapshot)
    }

    /** Restores through the owning tab, once; does nothing when nothing is pending. */
    fun undo() {
        val current = pending ?: return
        pending = null
        current.owner.restore(current.snapshot)
    }

    fun dismiss() {
        pending = null
    }
}
