package com.yehor.finora.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabSwipeTest {
    private fun decide(dx: Float, dy: Float = 0f, vx: Float = 0f) = swipeDecision(dx, dy, vx, 1000f, 100f, 30f)

    @Test fun `left drag of a quarter width is next`() = assertEquals(SwipeDirection.NEXT, decide(dx = -250f))
    @Test fun `right drag of a quarter width is previous`() = assertEquals(SwipeDirection.PREVIOUS, decide(dx = 250f))
    @Test fun `short slow drag is no swipe`() = assertNull(decide(dx = -249f, vx = -99f))
    @Test fun `short fast fling is a swipe`() = assertEquals(SwipeDirection.NEXT, decide(dx = -40f, vx = -100f))
    @Test fun `right fling is previous`() = assertEquals(SwipeDirection.PREVIOUS, decide(dx = 40f, vx = 100f))
    @Test fun `fast twitch below min fling distance is no swipe`() = assertNull(decide(dx = -29f, vx = -5000f))
    @Test fun `fling against the drag direction does not count`() = assertNull(decide(dx = -40f, vx = 500f))
    @Test fun `more vertical than horizontal is no swipe`() = assertNull(decide(dx = -400f, dy = 401f, vx = -2000f))
    @Test fun `equal horizontal and vertical is no swipe`() = assertNull(decide(dx = -300f, dy = -300f))
    @Test fun `no horizontal movement is no swipe`() = assertNull(decide(dx = 0f, vx = 0f))
    @Test fun `zero width never divides into a swipe`() = assertNull(swipeDecision(-10f, 0f, 0f, 0f, 100f, 30f))

    @Test fun `neighbours follow bar order`() {
        assertEquals(Tab.TRANSACTIONS, Tab.DASHBOARD.neighbour(SwipeDirection.NEXT))
        assertEquals(Tab.ACCOUNTS, Tab.STATISTICS.neighbour(SwipeDirection.PREVIOUS))
    }

    @Test fun `no wrap around at the ends`() {
        assertNull(Tab.DASHBOARD.neighbour(SwipeDirection.PREVIOUS))
        assertNull(Tab.STATISTICS.neighbour(SwipeDirection.NEXT))
    }
}
