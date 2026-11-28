package com.yehor.finora.designsystem.component.list

import org.junit.Assert.assertEquals
import org.junit.Test

class ReorderAutoScrollTest {

    // Window 0..1000, zones 100 deep, 1200 px/s at the outer edge.
    private fun speed(probe: Float) = autoScrollSpeed(probe, top = 0f, bottom = 1000f, edgePx = 100f, maxSpeedPx = 1200f)

    @Test
    fun zeroOutsideTheZones() {
        assertEquals(0f, speed(100f))
        assertEquals(0f, speed(500f))
        assertEquals(0f, speed(900f))
    }

    @Test
    fun linearInsideTheZones() {
        assertEquals(-600f, speed(50f), 0.01f)
        assertEquals(-1200f, speed(0f), 0.01f)
        assertEquals(600f, speed(950f), 0.01f)
        assertEquals(1200f, speed(1000f), 0.01f)
    }

    @Test
    fun cappedBeyondTheEdges() {
        assertEquals(-1200f, speed(-300f), 0.01f)
        assertEquals(1200f, speed(1300f), 0.01f)
    }
}
