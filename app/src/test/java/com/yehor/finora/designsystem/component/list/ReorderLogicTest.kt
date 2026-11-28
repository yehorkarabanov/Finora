package com.yehor.finora.designsystem.component.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ReorderLogicTest {

    @Test
    fun movedForwardAndBack() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), list.moved(0, 2))
        assertEquals(listOf("d", "a", "b", "c"), list.moved(3, 0))
        assertEquals(list, list.moved(1, 1))
        assertSame(list, list.moved(5, 0))
    }

    @Test
    fun targetStaysUntilCentreCrossesNeighbour() {
        val heights = listOf(100, 100, 100)
        assertEquals(0, reorderTarget(0, 49f, heights))
        assertEquals(1, reorderTarget(0, 51f, heights))
        assertEquals(2, reorderTarget(0, 151f, heights))
    }

    @Test
    fun targetUsesUnequalHeights() {
        val heights = listOf(60, 120, 60)
        assertEquals(1, reorderTarget(2, -31f, heights))
        assertEquals(0, reorderTarget(2, -151f, heights))
    }

    @Test
    fun targetClampsAtBothEnds() {
        assertEquals(0, reorderTarget(0, -5000f, listOf(100, 100)))
        assertEquals(1, reorderTarget(0, 5000f, listOf(100, 100)))
    }

    @Test
    fun slotFollowsDeltaNotAbsolutePosition() {
        assertEquals(1, reorderTarget(1, 0f, listOf(100, 100, 100)))
    }

    @Test
    fun shiftMovesRowsBetweenOriginAndTarget() {
        assertEquals(0, reorderShift(0, from = 0, target = 2, draggedHeightPx = 100))
        assertEquals(-100, reorderShift(1, from = 0, target = 2, draggedHeightPx = 100))
        assertEquals(-100, reorderShift(2, from = 0, target = 2, draggedHeightPx = 100))
        assertEquals(0, reorderShift(3, from = 0, target = 2, draggedHeightPx = 100))

        assertEquals(0, reorderShift(0, from = 3, target = 1, draggedHeightPx = 100))
        assertEquals(100, reorderShift(1, from = 3, target = 1, draggedHeightPx = 100))
        assertEquals(100, reorderShift(2, from = 3, target = 1, draggedHeightPx = 100))
        assertEquals(0, reorderShift(3, from = 3, target = 1, draggedHeightPx = 100))
    }
}
