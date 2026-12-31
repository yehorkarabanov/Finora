package com.yehor.finora.designsystem.nothing.receipt

import org.junit.Assert.assertEquals
import org.junit.Test

/** How many slips look out behind a receipt. */
class ReceiptStackTest {
    @Test
    fun `two at most`() = assertEquals(2, slipsThatFit(room = 1_000, front = 200, slip = 50, behind = 5))

    @Test
    fun `no more than there are`() = assertEquals(1, slipsThatFit(room = 1_000, front = 200, slip = 50, behind = 1))

    @Test
    fun `they are the first to go`() {
        assertEquals(1, slipsThatFit(room = 299, front = 200, slip = 50, behind = 2))
        assertEquals(0, slipsThatFit(room = 249, front = 200, slip = 50, behind = 2))
        assertEquals(0, slipsThatFit(room = 100, front = 200, slip = 50, behind = 2))
    }

    @Test
    fun `none without slips`() = assertEquals(0, slipsThatFit(room = 1_000, front = 200, slip = 0, behind = 0))
}
