package com.yehor.finora.ui.operations

import androidx.compose.ui.state.ToggleableState.Indeterminate
import androidx.compose.ui.state.ToggleableState.Off
import androidx.compose.ui.state.ToggleableState.On
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryChecksTest {
    private fun cat(id: Long, parent: Long? = null, type: CategoryType = CategoryType.EXPENSE) = Category(id, "c$id", null, null, type, parent, 0L)

    // 1 -> 2 -> 3; 1 -> 4; 5 alone; 6 -> 7 is income
    private val tree = CategoryTree(listOf(cat(1), cat(2, 1), cat(3, 2), cat(4, 1), cat(5), cat(6, null, CategoryType.INCOME), cat(7, 6, CategoryType.INCOME)))
    private val nothing = TransactionFilter()
    private fun TransactionFilter.record() = categoryIds to exactCategoryIds
    private fun TransactionFilter.state(id: Long) = tree.stateOf(id, chosenCategories(tree))

    @Test
    fun `a parent is chosen with everything under it, and a second tap takes it all away`() {
        val whole = nothing.toggleWhole(1, tree)
        assertEquals(setOf(1L) to emptySet<Long>(), whole.record())
        assertEquals(listOf(On, On, On, On, Off), listOf(1L, 2, 3, 4, 5).map { whole.state(it) })
        assertEquals(nothing, whole.toggleWhole(1, tree))
    }

    @Test
    fun `without one subcategory the others stay, and so does the parent's own`() {
        val rest = nothing.toggleWhole(1, tree).toggleWhole(4, tree)
        assertEquals(setOf(1L, 2L) to setOf(1L), rest.record())
        assertEquals(listOf(Indeterminate, On, On, Off), listOf(1L, 2, 3, 4).map { rest.state(it) })
    }

    @Test
    fun `without one of the third level both parents have a dash`() {
        val rest = nothing.toggleWhole(1, tree).toggleWhole(3, tree)
        assertEquals(setOf(1L, 2L, 4L) to setOf(1L, 2L), rest.record())
        assertEquals(listOf(Indeterminate, Indeterminate, Off, On), listOf(1L, 2, 3, 4).map { rest.state(it) })
    }

    @Test
    fun `all the parts together are the whole again`() {
        val parts = nothing.toggleWhole(4, tree).toggleWhole(2, tree)
        assertEquals(Indeterminate, parts.state(1))
        assertEquals(setOf(1L) to emptySet<Long>(), parts.toggleOwn(1, tree).record())
    }

    @Test
    fun `a dash becomes the whole`() = assertEquals(setOf(1L) to emptySet<Long>(), nothing.toggleWhole(4, tree).toggleWhole(1, tree).record())

    @Test
    fun `no subcategory is the parent alone`() {
        val own = nothing.toggleOwn(1, tree)
        assertEquals(setOf(1L) to setOf(1L), own.record())
        assertEquals(nothing, own.toggleOwn(1, tree))
        assertEquals(setOf(2L, 4L) to emptySet<Long>(), nothing.toggleWhole(1, tree).toggleOwn(1, tree).record())
    }

    @Test
    fun `an old filter in which every category is exact is read as it was meant`() {
        val old = TransactionFilter(categoryIds = setOf(1, 5), categoryExact = true)
        assertEquals(setOf(1L, 5L), old.chosenCategories(tree))
        val next = old.toggleWhole(4, tree)
        assertEquals(setOf(1L, 4L, 5L) to setOf(1L), next.record())
        assertEquals(false, next.categoryExact)
    }

    @Test
    fun `the rest of the filter and the other kind stay`() {
        val start = TransactionFilter(categoryIds = setOf(6), tagIds = setOf(9), includeUncategorized = true)
        val next = start.toggleWhole(5, tree)
        assertEquals(setOf(5L, 6L), next.categoryIds)
        assertEquals(start.copy(categoryIds = next.categoryIds), next)
        assertEquals(TransactionFilter(tagIds = setOf(9)), next.withoutCategories())
    }

    @Test
    fun `an open parent ends with its own row, on every level`() {
        val rows = categoryChecks(tree, CategoryType.EXPENSE, setOf(1L, 3L), setOf(1L, 2L))
        assertEquals(
            listOf("1/0", "2/1", "3/2", "2/2 own", "4/1", "1/1 own", "5/0"),
            rows.map { "${it.category.id}/${it.level}" + if (it.own) " own" else "" },
        )
        assertEquals(listOf(Indeterminate, Indeterminate, On, Off, Off, On, Off), rows.map { it.state })
        assertEquals(listOf(true, true, null, null, null, null, null), rows.map { it.open })
    }

    @Test
    fun `a search is flat and says the parent`() {
        val rows = categoryChecks(tree, CategoryType.EXPENSE, emptySet(), emptySet(), " C3 ")
        assertEquals(listOf(Triple(3L, 0, "c2")), rows.map { Triple(it.category.id, it.level, it.parentName) })
    }

    @Test
    fun `it opens on what is chosen in part`() {
        assertEquals(setOf(1L, 2L), TransactionFilter(categoryIds = setOf(3)).partlyChosen(tree))
        assertEquals(setOf(1L), TransactionFilter(categoryIds = setOf(1), exactCategoryIds = setOf(1)).partlyChosen(tree))
        assertEquals(emptySet<Long>(), TransactionFilter(categoryIds = setOf(1)).partlyChosen(tree))
    }

    @Test
    fun `income is first only when nothing else is asked for`() {
        assertEquals(CategoryType.EXPENSE, nothing.firstKind(tree))
        assertEquals(CategoryType.INCOME, TransactionFilter(types = setOf(OperationType.INCOME)).firstKind(tree))
    }
}
