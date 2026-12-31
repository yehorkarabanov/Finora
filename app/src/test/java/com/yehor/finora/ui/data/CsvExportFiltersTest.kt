package com.yehor.finora.ui.data

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.exportedEntry
import com.yehor.finora.domain.tag.TagMatchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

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
    fun removeLastCategoryClearsDirectOnly() {
        val filter = TransactionFilter(categoryIds = setOf(1L), categoryExact = true).removeCategory(1L)
        assertFalse(filter.categoryExact)
        assertFalse(filter.isActive)
    }

    @Test
    fun removeCategoryKeepsDirectOnlyWhileOthersRemain() {
        val filter = TransactionFilter(categoryIds = setOf(1L, 2L), categoryExact = true).removeCategory(1L)
        assertTrue(filter.categoryExact)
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

    @Test
    fun whatTheAmountOfAnOperationIsInTheFile() {
        fun entry(type: OperationType, vararg minor: Long) = minor.toList().exportedEntry(type) { it }
        assertEquals("what left the account, not what came", -500L, entry(OperationType.TRANSFER, 12L, -500L))
        assertEquals("what was paid, not a share of it", -900L, entry(OperationType.EXPENSE, 300L, -900L, 300L))
        assertEquals(700L, entry(OperationType.INCOME, 700L))
        assertEquals(null, entry(OperationType.EXPENSE))
    }

    private val zone = ZoneId.of("Europe/Kyiv")
    private val noInitial = "without starting balances"

    private fun at(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun summaryTextZero() {
        assertEquals(null, summarySubtitle(ExportSummary.EMPTY, zone, Locale.ENGLISH, noInitial))
    }

    @Test
    fun summaryTextSpan() {
        val summary = ExportSummary(412, at(2026, 1, 3), at(2026, 11, 26), listOf("UAH", "USD"))
        assertEquals(
            "3 Jan – 26 Nov 2026 · UAH, USD · without starting balances",
            summarySubtitle(summary, zone, Locale.ENGLISH, noInitial),
        )
    }

    @Test
    fun summaryTextSpanAcrossYears() {
        val summary = ExportSummary(5, at(2025, 12, 30), at(2026, 1, 2), listOf("EUR"))
        assertEquals(
            "30 Dec 2025 – 2 Jan 2026 · EUR · without starting balances",
            summarySubtitle(summary, zone, Locale.ENGLISH, noInitial),
        )
    }

    @Test
    fun summaryTextSameDay() {
        val summary = ExportSummary(2, at(2026, 11, 26), at(2026, 11, 26) + 3_600_000, listOf("USD"))
        assertEquals(
            "26 Nov 2026 · USD · without starting balances",
            summarySubtitle(summary, zone, Locale.ENGLISH, noInitial),
        )
    }

    @Test
    fun summaryTextUsesZoneForDay() {
        // 23:30 UTC on 2 Mar is already 3 Mar in Kyiv.
        val late = LocalDate.of(2026, 3, 2).atTime(23, 30).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val summary = ExportSummary(1, late, late, listOf("UAH"))
        assertEquals(
            "3 Mar 2026 · UAH · without starting balances",
            summarySubtitle(summary, zone, Locale.ENGLISH, noInitial),
        )
    }
}
