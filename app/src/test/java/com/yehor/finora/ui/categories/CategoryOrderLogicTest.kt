package com.yehor.finora.ui.categories

import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryOrderLogicTest {
    private fun cat(id: Long, type: CategoryType = CategoryType.EXPENSE, parent: Long? = null) =
        Category(id, "c$id", null, null, type, parent, 0)

    @Test fun groupsCoverRootsAndChildrenPerType() {
        val tree = CategoryTree(
            listOf(
                cat(1), cat(2), cat(11, parent = 1), cat(12, parent = 1),
                cat(20, CategoryType.INCOME), cat(30, CategoryType.TRANSFER),
            ),
        )
        assertEquals(
            mapOf(
                SiblingGroup(CategoryType.EXPENSE, null) to listOf(1L, 2L),
                SiblingGroup(CategoryType.EXPENSE, 1) to listOf(11L, 12L),
                SiblingGroup(CategoryType.INCOME, null) to listOf(20L),
                SiblingGroup(CategoryType.TRANSFER, null) to listOf(30L),
            ),
            CategoryOrderLogic.groups(tree),
        )
    }

    @Test fun canReorderNeedsTwoSiblings() {
        val tree = CategoryTree(
            listOf(
                cat(1), cat(2),
                cat(20, CategoryType.INCOME), cat(21, CategoryType.INCOME, parent = 20),
                cat(30, CategoryType.TRANSFER),
            ),
        )
        assertTrue(CategoryOrderLogic.canReorder(tree, CategoryType.EXPENSE))
        assertFalse(CategoryOrderLogic.canReorder(tree, CategoryType.INCOME))
        assertFalse(CategoryOrderLogic.canReorder(tree, CategoryType.TRANSFER))
    }

    @Test fun applyDraftFollowsDraft() {
        val list = listOf(cat(1), cat(2), cat(3), cat(11, parent = 1), cat(12, parent = 1))
        val draft = mapOf(
            SiblingGroup(CategoryType.EXPENSE, null) to listOf(3L, 1L, 2L),
            SiblingGroup(CategoryType.EXPENSE, 1) to listOf(12L, 11L),
        )
        assertEquals(listOf(3L, 1L, 2L, 12L, 11L), CategoryOrderLogic.applyDraft(list, draft).map { it.id })
    }

    @Test fun applyDraftAppendsNewcomersAndDropsGone() {
        val list = listOf(cat(1), cat(3), cat(4), cat(20, CategoryType.INCOME), cat(21, CategoryType.INCOME))
        val draft = mapOf(SiblingGroup(CategoryType.EXPENSE, null) to listOf(3L, 2L, 1L))
        assertEquals(listOf(3L, 1L, 4L, 20L, 21L), CategoryOrderLogic.applyDraft(list, draft).map { it.id })
    }
}
