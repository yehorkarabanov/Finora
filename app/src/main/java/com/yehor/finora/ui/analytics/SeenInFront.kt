package com.yehor.finora.ui.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * What a screen showed while it was in front. When something is saved in a form that lies over the screen, the old value stays
 * until the form has gone, so the change is seen to light up. Kept for the last [ROOM] things it was asked for.
 */
@Stable
internal class SeenInFront {
    private val seen = object : LinkedHashMap<Any, Any>(ROOM, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, Any>?): Boolean = size > ROOM
    }

    /** [latest] in front, else what [of] was then. Something never seen, or from another period, is shown at once. */
    @Composable
    fun <T : Any> value(of: Any, latest: T?): T? {
        val front = rememberScreenLive()
        SideEffect { if (front && latest != null) seen[of] = latest }
        @Suppress("UNCHECKED_CAST") // Everything asked for under a name has one type.
        return if (front) latest else seen[of] as T? ?: latest
    }

    private companion object {
        const val ROOM = 8
    }
}

@Composable
internal fun rememberSeenInFront(): SeenInFront = remember { SeenInFront() }
