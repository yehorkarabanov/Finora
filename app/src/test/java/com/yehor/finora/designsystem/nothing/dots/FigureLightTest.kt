package com.yehor.finora.designsystem.nothing.dots

import com.yehor.finora.designsystem.motion.FinoraMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which characters of a figure stay lit when it changes, and how lit a dot is at a time. */
class FigureLightTest {

    private fun kept(old: String, new: String, typed: Boolean = false) = keptGlyphs(old.toList(), new.toList(), typed)
        .mapIndexedNotNull { index, from -> new[index].takeIf { from != null } }.joinToString("")

    @Test
    fun `only the digits that changed light up again`() {
        assertEquals("549.3$", kept("5490.73$", "5498.13$"))
        assertEquals("5490.73$", kept("5490.73$", "5490.73$"))
    }

    /** Digits are compared by what they stand for, from the right. */
    @Test
    fun `a longer number keeps the digits of the same places`() {
        assertEquals("0.00$", kept("990.00$", "1230.00$"))
        assertEquals(listOf(null, null, 1, 2), keptGlyphs("950".toList(), "1250".toList(), typed = false))
    }

    @Test
    fun `a typed digit is the only new one`() {
        assertEquals("123$", kept("123$", "1234$", typed = true))
        assertEquals("1234$", kept("1234$", "12934$", typed = true))
        assertEquals("123$", kept("1234$", "123$", typed = true))
        assertEquals(listOf(0, 1, 2, null, 3), keptGlyphs("123$".toList(), "1234$".toList(), typed = true))
    }

    /** The separator comes and goes by itself; the digits around it were there before. */
    @Test
    fun `a separator between thousands leaves the typed digits lit`() {
        assertEquals(listOf(0, null, 1, 2, null, 3), keptGlyphs("123$".toList(), "1,234$".toList(), typed = true) { it == ',' })
        assertEquals(listOf(0, 2, 3, 5), keptGlyphs("1,234$".toList(), "123$".toList(), typed = true) { it == ',' })
    }

    @Test
    fun `a separator that stays between the same digits stays lit`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, null, 6), keptGlyphs("1,234.$".toList(), "1,234.5$".toList(), typed = true) { it == ',' })
        // It moved from between 1 and 2 to between 2 and 3.
        assertEquals(listOf(0, 2, null, 3, 4, null, 5), keptGlyphs("1,234$".toList(), "12,345$".toList(), typed = true) { it == ',' })
    }

    @Test
    fun `the same digits typed twice are counted once`() {
        assertEquals(listOf(0, 1, null, 2), keptGlyphs("11$".toList(), "111$".toList(), typed = true))
        assertEquals(listOf(0, 2), keptGlyphs("11$".toList(), "1$".toList(), typed = true))
    }

    @Test
    fun `nothing is kept of nothing`() {
        assertEquals(listOf(null, null), keptGlyphs(emptyList(), "12".toList(), typed = false))
        assertEquals(listOf(null, null), keptGlyphs(emptyList(), "12".toList(), typed = true))
        assertEquals(emptyList<Int?>(), keptGlyphs("12".toList(), emptyList(), typed = true))
    }

    @Test
    fun `dots light up from the top left and stay lit`() {
        val pace = FinoraMotion.Dots.Figure
        assertEquals(0f, pace.light(0f, 0f, 0f), 0f)
        for ((column, row) in listOf(0f to 0f, 3f to 2f, 20f to 6f)) {
            val course = (0..1_000 step 10).map { pace.light(column, row, it.toFloat()) }
            assertEquals(course.sorted(), course)
            assertEquals(1f, course.last(), 0f)
        }
        assertTrue(pace.light(0f, 0f, 100f) > pace.light(1f, 0f, 100f))
        assertTrue(pace.light(1f, 0f, 100f) > pace.light(1f, 3f, 100f))
    }

    /** The lengths of the design document. */
    @Test
    fun `a changed digit takes a third of a second and a typed one much less`() {
        fun whole(pace: DotPace, waits: Int) = waits + 4 * pace.columnMs + 6 * pace.rowMs + pace.lightMs
        assertTrue(whole(FinoraMotion.Dots.Changed, FinoraMotion.Dots.CHANGED_WAIT_MS) <= 350)
        assertTrue(whole(FinoraMotion.Dots.Typed, 0) <= 120)
        assertTrue(FinoraMotion.Dots.OUT_MS <= 120)
    }
}
