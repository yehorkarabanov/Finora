package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedDismissTest {
    private var dismissed = 0
    private val dismiss = AnimatedDismiss(onDismissed = { dismissed++ })

    @Test fun startsEntering() {
        assertFalse(dismiss.visible.currentState)
        assertTrue(dismiss.visible.targetState)
    }

    @Test fun settledBeforeDismissDoesNothing() {
        dismiss.onTransitionSettled()
        assertEquals(0, dismissed)
    }

    @Test fun doubleDismissFiresOnce() {
        dismiss.dismiss()
        dismiss.dismiss()
        assertFalse(dismiss.visible.targetState)
        // Settled hidden: target false, current still false, idle.
        assertFalse(dismiss.visible.currentState)
        assertTrue(dismiss.visible.isIdle)

        dismiss.onTransitionSettled()
        dismiss.onTransitionSettled()
        assertEquals(1, dismissed)
    }

    @Test
    fun `what is gone already is removed at once, and once`() {
        dismiss.now()
        assertEquals(1, dismissed)
        dismiss.now()
        dismiss.dismiss()
        dismiss.onTransitionSettled()
        assertEquals(1, dismissed)
    }
}
