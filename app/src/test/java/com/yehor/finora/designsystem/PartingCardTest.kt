package com.yehor.finora.designsystem

import com.yehor.finora.designsystem.component.list.PartLook
import com.yehor.finora.designsystem.component.list.partLooks
import org.junit.Assert.assertEquals
import org.junit.Test

class PartingCardTest {
    private val alone = PartLook(starts = true, ends = true)
    private val top = PartLook(starts = true, ends = false)
    private val middle = PartLook(starts = false, ends = false)
    private val bottom = PartLook(starts = false, ends = true)

    @Test
    fun `shut parts are one card`() = assertEquals(listOf(top, middle, bottom), partLooks(listOf(false, false, false)))

    @Test
    fun `an open part leaves the card in two`() =
        assertEquals(listOf(top, bottom, alone, top, bottom), partLooks(listOf(false, false, true, false, false)))

    @Test
    fun `an open part at an end leaves the rest together`() = assertEquals(listOf(alone, top, bottom), partLooks(listOf(true, false, false)))

    @Test
    fun `one part is a whole card`() = assertEquals(listOf(alone), partLooks(listOf(false)))
}
