package com.yehor.finora.designsystem.component.display

import com.yehor.finora.designsystem.motion.FinoraMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The padlock opens over the app: the shackle goes up, then the dots fly apart and are gone. */
class PadlockTest {

    private val cells = List(13 * 11) { it / 11 to it % 11 }

    @Test
    fun `it is whole at the start and gone at the end`() = cells.forEach { (row, column) ->
        val still = openingPadlock(row, column, 0f)
        assertEquals(listOf(0f, 0f, 1f, 1f), listOf(still.right, still.up, still.scale, still.alpha).map { it + 0f })
        assertEquals(0f, openingPadlock(row, column, FinoraMotion.Dots.UNLOCK_MS.toFloat()).alpha, 1e-3f)
    }

    @Test
    fun `the shackle rises before anything is gone`() {
        val early = 100f
        assertTrue(openingPadlock(0, 5, early).up > 1f)
        assertEquals(0f, openingPadlock(8, 5, early).up, 0f)
        cells.forEach { (row, column) -> assertEquals(1f, openingPadlock(row, column, early).alpha, 0f) }
    }

    @Test
    fun `the dots fly away from the middle`() {
        val later = 300f
        assertTrue(openingPadlock(6, 0, later).right < 0f)
        assertTrue(openingPadlock(6, 10, later).right > 0f)
        assertTrue(openingPadlock(12, 5, later).up < 0f)
    }
}
