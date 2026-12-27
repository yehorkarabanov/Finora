package com.yehor.finora.ui.guide

import com.yehor.finora.domain.guide.GuideSection
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.common.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colours of the guide's sections and the topic it leads to. */
class GuideColoursTest {
    private val colors = GuideSection.entries.associateWith { it.color }

    @Test
    fun `no two sections share a colour`() = assertEquals(GuideSection.entries.size, colors.values.toSet().size)

    @Test
    fun `they are colours of categories, so every look can show them`() =
        colors.forEach { (section, color) -> assertTrue("$section", color in ColorPalette.colors) }

    @Test
    fun `the next topic is the first that was not opened`() {
        val topics = GuideTopic.shown
        assertEquals(topics[0], nextTopic(topics, emptySet()))
        assertEquals(topics[1], nextTopic(topics, setOf(topics[0], topics[3])))
        assertNull(nextTopic(topics, topics.toSet()))
    }
}
