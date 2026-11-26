package com.yehor.finora.ui.common

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CloseGuardTest {

    private lateinit var guard: CloseGuard

    @Before
    fun setUp() {
        guard = CloseGuard(mutableStateOf(false))
    }

    @Test
    fun cleanFormClosesAtOnce() {
        assertTrue(guard.request(false))
        assertFalse(guard.dialogVisible)
    }

    @Test
    fun dirtyFormAsksFirst() {
        assertFalse(guard.request(true))
        assertTrue(guard.dialogVisible)
    }

    @Test
    fun repeatedRequestKeepsAsking() {
        guard.request(true)
        assertFalse(guard.request(true))
        assertTrue(guard.dialogVisible)
    }

    @Test
    fun keepEditingHidesDialogWithoutClosing() {
        guard.request(true)
        guard.keepEditing()
        assertFalse(guard.dialogVisible)
        assertTrue(guard.request(false)) // nothing was dropped; a later clean close still works
    }

    @Test
    fun discardClosesOnce() {
        var closed = 0
        guard.request(true)
        guard.discard { closed++ }
        assertFalse(guard.dialogVisible)
        assertEquals(1, closed)
    }
}
