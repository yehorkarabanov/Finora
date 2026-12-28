package com.yehor.finora.designsystem.nothing.widget

import com.yehor.finora.designsystem.component.widget.SquareState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetDotsTest {

    @Test
    fun `a day without spending has the smallest dot`() {
        assertEquals(3.5f, dayDot(null, 100), 0f)
        assertEquals(3.5f, dayDot(0, 100), 0f)
        assertEquals("nothing spent all month", 3.5f, dayDot(0, 0), 0f)
    }

    @Test
    fun `the area of a dot grows with the money`() {
        assertEquals(13.5f, dayDot(100, 100), 0.001f)
        assertEquals(8.5f, dayDot(25, 100), 0.001f)
        assertTrue("${dayDot(1, 1_000_000)}", dayDot(1, 1_000_000) >= 3.51f)
        assertEquals("sums as large as they come", 13.5f, dayDot(Long.MAX_VALUE, Long.MAX_VALUE), 0.001f)
    }

    @Test
    fun `both rings together say the share`() {
        assertEquals(34 to 26, ringDots(100))
        assertEquals(0 to 0, ringDots(0))
        assertEquals(13 to 10, ringDots(38))
        val lit = (0..100).map { percent -> ringDots(percent).let { it.first + it.second } }
        assertEquals("never fewer for more", lit.sorted(), lit)
    }

    @Test
    fun `only everything fills the rings and only nothing leaves them empty`() {
        for (percent in 1..99) {
            val lit = ringDots(percent).let { it.first + it.second }
            assertTrue("$percent% is $lit", lit in 1..59)
        }
        assertEquals("more than a whole", 34 to 26, ringDots(101))
        assertEquals("less than nothing", 0 to 0, ringDots(-1))
    }

    @Test
    fun `after the last page comes the first`() {
        val state = SquareState()
        val seen = List(4) { state.page.also { state.next(3) } }
        assertEquals(listOf(0, 1, 2, 0), seen)
    }

    @Test
    fun `a page that is gone counts as the last one`() {
        val state = SquareState(page = 2)
        state.next(2)
        assertEquals(0, state.page)

        state.page = 2
        state.previous(2)
        assertEquals(0, state.page)
    }

    @Test
    fun `before the first page there is nothing`() {
        val state = SquareState()
        state.previous(3)
        assertEquals(0, state.page)
    }
}
