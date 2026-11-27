package com.yehor.finora.ui.data

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.TagMatchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CsvExportFiltersTest {

    @Test
    fun toggleFromAllTurnsOneOff() {
        assertEquals(
            setOf(OperationType.EXPENSE, OperationType.TRANSFER),
            toggleType(emptySet(), OperationType.INCOME),
        )
    }

    @Test
    fun toggleThirdOnMeansAll() {
        assertEquals(
            emptySet<OperationType>(),
            toggleType(setOf(OperationType.EXPENSE, OperationType.TRANSFER), OperationType.INCOME),
        )
    }

    @Test
    fun lastTypeStaysOn() {
        assertEquals(
            setOf(OperationType.EXPENSE),
            toggleType(setOf(OperationType.EXPENSE), OperationType.EXPENSE),
        )
    }

    @Test
    fun toggleOffOneOfTwo() {
        assertEquals(
            setOf(OperationType.EXPENSE),
            toggleType(setOf(OperationType.EXPENSE, OperationType.INCOME), OperationType.INCOME),
        )
    }

    @Test
    fun isTypeOnEmptyMeansAll() {
        assertTrue(isTypeOn(emptySet(), OperationType.TRANSFER))
        assertFalse(isTypeOn(setOf(OperationType.EXPENSE), OperationType.TRANSFER))
    }

    @Test
    fun removeLastAccountMeansAll() {
        assertEquals(
            emptySet<Long>(),
            TransactionFilter(accountIds = setOf(5L)).removeAccount(5L).accountIds,
        )
    }

    @Test
    fun removeOneAccountKeepsOthers() {
        assertEquals(
            setOf(6L),
            TransactionFilter(accountIds = setOf(5L, 6L)).removeAccount(5L).accountIds,
        )
    }

    @Test
    fun removeAccountNotInSetLeavesFilterUnchanged() {
        val filter = TransactionFilter(accountIds = setOf(5L, 6L))
        assertEquals(filter, filter.removeAccount(9L))
    }

    @Test
    fun removeCategoryDropsExact() {
        val filter = TransactionFilter(categoryIds = setOf(1L, 2L), exactCategoryIds = setOf(2L))
            .removeCategory(2L)
        assertEquals(setOf(1L), filter.categoryIds)
        assertEquals(emptySet<Long>(), filter.exactCategoryIds)
    }

    @Test
    fun removeUncategorizedTurnsFlagOff() {
        assertFalse(TransactionFilter(includeUncategorized = true).removeUncategorized().includeUncategorized)
    }

    @Test
    fun removeLastTagResetsMode() {
        val filter = TransactionFilter(tagIds = setOf(3L), tagMode = TagMatchMode.ALL).removeTag(3L)
        assertEquals(emptySet<Long>(), filter.tagIds)
        assertEquals(TagMatchMode.ANY, filter.tagMode)
    }

    @Test
    fun removeOneTagKeepsMode() {
        val filter = TransactionFilter(tagIds = setOf(3L, 4L), tagMode = TagMatchMode.ALL).removeTag(3L)
        assertEquals(setOf(4L), filter.tagIds)
        assertEquals(TagMatchMode.ALL, filter.tagMode)
    }

    @Test
    fun clearPeriodNullsBoth() {
        val filter = TransactionFilter(from = 10L, toExclusive = 20L).clearPeriod()
        assertEquals(null, filter.from)
        assertEquals(null, filter.toExclusive)
    }
}
