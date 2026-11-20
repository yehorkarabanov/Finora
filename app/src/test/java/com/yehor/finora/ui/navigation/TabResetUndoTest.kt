package com.yehor.finora.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabResetUndoTest {
    private class Snap(val id: Int) : TabSnapshot

    private class Fake : ResettableTab {
        val restored = mutableListOf<TabSnapshot>()
        override fun resetToDefault(): TabSnapshot? = null
        override fun restore(snapshot: TabSnapshot) { restored += snapshot }
    }

    @Test
    fun undoRestoresViaTheOwningTab() {
        val undo = TabResetUndo()
        val owner = Fake()
        val other = Fake()
        val snap = Snap(1)
        undo.offer(owner, snap)
        undo.undo()
        assertEquals(listOf<TabSnapshot>(snap), owner.restored)
        assertTrue(other.restored.isEmpty())
    }

    @Test
    fun dismissDiscardsTheSnapshotSoUndoDoesNothing() {
        val undo = TabResetUndo()
        val owner = Fake()
        undo.offer(owner, Snap(1))
        undo.dismiss()
        undo.undo()
        assertTrue(owner.restored.isEmpty())
    }

    @Test
    fun undoIsOneShotAndANewOfferReplacesThePending() {
        val undo = TabResetUndo()
        val owner = Fake()
        val second = Snap(2)
        undo.offer(owner, Snap(1))
        undo.offer(owner, second)
        undo.undo()
        undo.undo()
        assertEquals(listOf<TabSnapshot>(second), owner.restored)
        assertFalse(undo.hasPending)
    }
}
