package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartedLineTest {
    private fun counts(line: List<Int?>) = line.groupingBy { it }.eachCount()

    @Test
    fun `a gap of one dot is between the parts and the line keeps its length`() {
        val line = partedDots(listOf(290.0, 160.0, 20.0))
        assertEquals(LINE_DOTS, line.size)
        assertEquals(mapOf(0 to 17, null to 2, 1 to 10, 2 to 1), counts(line))
        assertEquals(listOf(0, null, 1, null, 2), line.fold(emptyList<Int?>()) { runs, at -> if (runs.isNotEmpty() && runs.last() == at) runs else runs + at })
    }

    @Test
    fun `one part has no gap`() = assertEquals(List(LINE_DOTS) { 0 }, partedDots(listOf(5.0)))

    @Test
    fun `a part without an amount leaves no gap either`() = assertEquals(1, partedDots(listOf(5.0, 0.0, 5.0)).count { it == null })

    @Test
    fun `too many parts stand close`() = assertEquals(0, partedDots(List(20) { 1.0 }).count { it == null })

    @Test
    fun `the nearest part is under the finger, beyond the ends and in a gap too`() {
        val line = listOf(0, 0, 0, 0, null, 1, null, 2)
        assertEquals(0, line.partAt(-1f))
        assertEquals(1, line.partAt(5.5f / 8))
        assertEquals(0, line.partAt(4.4f / 8))
        assertEquals(1, line.partAt(4.6f / 8))
        assertEquals(2, line.partAt(2f))
        assertNull(emptyList<Int?>().partAt(0.5f))
    }
}
