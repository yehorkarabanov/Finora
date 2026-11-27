package com.yehor.finora.ui.navigation

import org.junit.Test
import org.junit.Assert.assertEquals

class NavTransitionsTest {
    @Test fun `next slides from the end`() = assertEquals(NavTransitions.Kind.SLIDE_FROM_END, NavTransitions.kind(SwipeDirection.NEXT, false))
    @Test fun `previous slides from the start`() = assertEquals(NavTransitions.Kind.SLIDE_FROM_START, NavTransitions.kind(SwipeDirection.PREVIOUS, false))
    @Test fun `no swipe crossfades`() = assertEquals(NavTransitions.Kind.CROSSFADE, NavTransitions.kind(null, false))
    @Test fun `reduce motion crossfades a swipe`() = assertEquals(NavTransitions.Kind.CROSSFADE, NavTransitions.kind(SwipeDirection.NEXT, true))
}
