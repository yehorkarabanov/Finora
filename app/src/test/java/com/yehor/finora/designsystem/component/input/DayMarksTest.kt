package com.yehor.finora.designsystem.component.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How strong the dot under a day is. */
class DayMarksTest {
    @Test
    fun `a day without spending has none`() = assertEquals(0f, dayMark(0, 100), 0f)

    @Test
    fun `the most expensive day is full`() = assertEquals(1f, dayMark(100, 100), 0f)

    @Test
    fun `half as much is in the middle of what can be seen`() = assertEquals(0.65f, dayMark(50, 100), 0.0001f)

    @Test
    fun `the smallest one can still be seen`() = assertTrue(dayMark(1, 100_000) > 0.3f - 0.001f)

    @Test
    fun `a month without spending has no marks`() = assertEquals(0f, dayMark(0, 0), 0f)
}
