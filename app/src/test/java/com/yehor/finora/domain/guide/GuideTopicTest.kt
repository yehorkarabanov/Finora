package com.yehor.finora.domain.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideTopicTest {

    @Test
    fun `the contents list only features the app has`() =
        assertEquals(GuideTopic.entries.filter { it.ready }, GuideTopic.shown)

    @Test
    fun `topics follow each other through every section and end`() {
        val order = generateSequence(GuideTopic.shown.first()) { GuideTopic.after(it) }.toList()
        assertEquals(GuideTopic.shown, order)
        assertNull(GuideTopic.after(GuideTopic.shown.last()))
    }

    @Test
    fun `the order of the topics is the order of the sections`() =
        assertEquals(GuideTopic.entries.sortedBy { it.section }, GuideTopic.entries.toList())
}
