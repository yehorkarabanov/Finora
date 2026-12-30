package com.yehor.finora.ui.common

import com.yehor.finora.designsystem.icon.IconGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchingIconsTest {
    private val groups = listOf(IconGroup("food", listOf("coffee", "local_bar")), IconGroup("home", listOf("coffee", "bed")))
    private val labels = mapOf("coffee" to "Кофе", "local_bar" to "Бокал", "bed" to "Кровать")

    @Test
    fun `without a search everything is there`() = assertEquals(groups, matchingIcons(groups, labels, ""))

    @Test
    fun `an icon is found by its name and by its key, and empty groups are gone`() {
        assertEquals(listOf(IconGroup("home", listOf("bed"))), matchingIcons(groups, labels, "кров"))
        assertEquals(listOf(IconGroup("food", listOf("local_bar"))), matchingIcons(groups, labels, "local b"))
        assertEquals(emptyList<IconGroup>(), matchingIcons(groups, labels, "машина"))
    }
}
