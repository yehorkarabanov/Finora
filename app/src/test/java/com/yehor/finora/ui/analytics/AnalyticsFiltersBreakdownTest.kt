package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsFiltersBreakdownTest {

    private val categories = listOf(
        Category(1, "Food", null, null, CategoryType.EXPENSE, null, 0),
        Category(2, "Groceries", null, null, CategoryType.EXPENSE, 1, 0),
        Category(3, "Fun", null, null, CategoryType.EXPENSE, null, 0),
    )
    private val base = TransactionFilter(from = 1_000L, toExclusive = 2_000L, accountIds = setOf(5L))

    @Test fun topLevelKeepsTheBase() =
        assertEquals(base, AnalyticsFilters.breakdownBase(base, categories, emptyList()))

    @Test fun drilledUsesTheDeepestCategory() =
        assertEquals(setOf(2L), AnalyticsFilters.breakdownBase(base, categories, listOf(1L, 2L)).categoryIds)

    @Test fun unknownPathFallsBackToBase() =
        assertEquals(base, AnalyticsFilters.breakdownBase(base, categories, listOf(99L)))

    @Test fun keepsPeriodAndAccounts() {
        val result = AnalyticsFilters.breakdownBase(base, categories, listOf(1L))
        assertEquals(base.from, result.from)
        assertEquals(base.toExclusive, result.toExclusive)
        assertEquals(base.accountIds, result.accountIds)
    }
}
