package com.yehor.finora.ui.navigation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TabReselectHandlingTest {
    private object Snap : TabSnapshot

    private class Fake : ResettableTab {
        var resets = 0
        override fun resetToDefault(): TabSnapshot? = Snap.also { resets++ }
        override fun restore(snapshot: TabSnapshot) = Unit
    }

    @Test
    fun interruptedScrollStillResetsAndTheNextEventIsHandled() = runTest {
        val fake = Fake()
        val snapshots = mutableListOf<TabSnapshot>()
        repeat(2) {
            handleReselect(
                resettable = fake,
                onSnapshot = { owner, s -> assertSame(fake, owner); snapshots += s },
                canScrollBackward = { true },
                scrollToTop = { throw CancellationException("interrupted by a drag") },
            )
        }
        assertEquals(2, fake.resets)
        assertEquals(listOf<TabSnapshot>(Snap, Snap), snapshots)
    }
}
