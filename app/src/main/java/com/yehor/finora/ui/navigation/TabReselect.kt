package com.yehor.finora.ui.navigation

import kotlinx.coroutines.channels.Channel

/** What a tab root held before a reset, enough for `restore` ("Undo"). Each root defines its own. */
sealed interface TabSnapshot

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
