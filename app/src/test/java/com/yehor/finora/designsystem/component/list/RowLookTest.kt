package com.yehor.finora.designsystem.component.list

import org.junit.Assert.assertEquals
import org.junit.Test

class RowLookTest {

    @Test
    fun `available row toggles at full contrast`() =
        assertEquals(RowLook(1f, 1f, true), rowLook(enabled = true, locked = false))

    @Test
    fun `disabled row dims title and control`() =
        assertEquals(RowLook(0.38f, 0.38f, false), rowLook(enabled = false, locked = false))

    @Test
    fun `locked row keeps the title readable`() =
        assertEquals(RowLook(1f, 0.38f, false), rowLook(enabled = true, locked = true))
}
