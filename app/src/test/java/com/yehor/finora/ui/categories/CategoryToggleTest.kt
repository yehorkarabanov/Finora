package com.yehor.finora.ui.categories

import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryToggleTest {
    private fun category(id: Long, parent: Long? = null) = Category(id, "c$id", null, null, CategoryType.EXPENSE, parent, 0)

    private val tree = CategoryTree(listOf(category(1), category(2, 1), category(3, 2), category(4, 1), category(5, 4), category(6), category(7, 6)))

    private fun toggled(expanded: Set<Long>, id: Long, alone: Boolean) = CategoryListLogic.toggled(tree, expanded, id, alone)

    @Test
    fun `any number is open unless alone`() = assertEquals(setOf(1L, 6L), toggled(setOf(1), 6, alone = false))

    @Test
    fun `alone shuts the others`() = assertEquals(setOf(6L), toggled(setOf(1, 2), 6, alone = true))

    @Test
    fun `alone keeps its parents open and shuts its sibling`() = assertEquals(setOf(1L, 4L), toggled(setOf(1, 2), 4, alone = true))

    @Test
    fun `a second tap shuts it`() {
        assertEquals(emptySet<Long>(), toggled(setOf(1), 1, alone = true))
        assertEquals(setOf(6L), toggled(setOf(1, 6), 1, alone = false))
    }
}
