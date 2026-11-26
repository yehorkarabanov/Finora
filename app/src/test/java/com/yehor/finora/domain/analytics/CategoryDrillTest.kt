package com.yehor.finora.domain.analytics

import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryDrillTest {

    private val pln = CurrencyRegistry.get("PLN")

    private val tree = CategoryTree(
        listOf(
            Category(1, "Health", null, null, CategoryType.EXPENSE, null, 0),
            Category(5, "Other", null, null, CategoryType.EXPENSE, null, 0),
            Category(2, "Pharmacy", null, null, CategoryType.EXPENSE, 1, 0),
            Category(3, "Doctor", null, null, CategoryType.EXPENSE, 1, 0),
            Category(4, "Dentist", null, null, CategoryType.EXPENSE, 1, 0),
        ),
    )

    private fun cell(minor: Long, excluded: Set<com.yehor.finora.domain.money.Currency> = emptySet()) = Cell(
        estimate = Estimate(minor, pln, EstimateBasis.NATIVE), operationCount = 1, excluded = excluded,
        overflowed = false, oldestFetchedAt = null,
    )

    @Test
    fun zeroChildrenAreListedByName() {
        val rows = CategoryDrill.emptyChildren(tree, mapOf(2L to cell(100)), listOf(1))
        assertEquals(listOf(4L, 3L), rows.map { it.categoryId })
        assertTrue(rows.all { it.cell == Cell.NONE && !it.isDirect })
    }

    @Test
    fun topLevelHasNoEmptyChildren() {
        assertTrue(CategoryDrill.emptyChildren(tree, emptyMap(), emptyList()).isEmpty())
    }

    @Test
    fun aPartialChildIsNotEmpty() {
        val partial = cell(0, excluded = setOf(CurrencyRegistry.get("USD")))
        val rows = CategoryDrill.emptyChildren(tree, mapOf(2L to cell(100), 3L to partial), listOf(1))
        assertEquals(listOf(4L), rows.map { it.categoryId })
    }
}
