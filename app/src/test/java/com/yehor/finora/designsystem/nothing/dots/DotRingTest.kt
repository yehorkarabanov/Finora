package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Test

/** How much of some work is done, as dots of a ring or a line. */
class DotRingTest {

    @Test
    fun `a third of a ring`() = assertEquals(6, doneDots(1, 3, 18))

    @Test
    fun `started is not empty and unfinished is not full`() {
        assertEquals(1, doneDots(1, 100, 18))
        assertEquals(17, doneDots(39, 40, 18))
    }

    @Test
    fun ends() {
        assertEquals(0, doneDots(0, 3, 18))
        assertEquals(18, doneDots(3, 3, 18))
        assertEquals(0, doneDots(0, 0, 18))
    }
}
