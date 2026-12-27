package com.yehor.finora.ui.categories

import com.yehor.finora.ui.common.stripIcons
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which icons the strip of the form begins with. */
class CategoryFaceTest {
    private val all = List(40) { "icon$it" }

    @Test
    fun `without a choice, the first twelve`() = assertEquals(all.take(12), stripIcons(all, null))

    @Test
    fun `one of the first twelve stays in its place`() = assertEquals(all.take(12), stripIcons(all, "icon5"))

    @Test
    fun `any other comes first, once`() = assertEquals(listOf("icon30") + all.take(11), stripIcons(all, "icon30"))

    /** An old or an imported one, which the picker does not offer. */
    @Test
    fun `an icon nobody can choose is not in the strip`() = assertEquals(all.take(12), stripIcons(all, "legacy"))

    @Test
    fun `an icon in two groups is there once`() = assertEquals(listOf("a", "b"), stripIcons(listOf("a", "b", "a"), "a"))
}
