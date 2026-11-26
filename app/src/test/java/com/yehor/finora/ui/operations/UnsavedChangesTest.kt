package com.yehor.finora.ui.operations

import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class UnsavedChangesTest {
    private val D = LocalDate.of(2026, 5, 10)
    private val T = LocalTime.of(14, 0)
    private val base = TransactionEditUiState(selectedAccountId = 1, date = D, time = T)

    @Test fun noBaselineMeansNoChanges() = assertFalse(base.copy(amountText = "5").hasUnsavedChanges)
    @Test fun untouchedHasNoChanges() = assertFalse(base.withBaseline().hasUnsavedChanges)
    @Test fun typedAmountIsAChange() = assertTrue(base.withBaseline().copy(amountText = "12").hasUnsavedChanges)
    @Test fun changedBackIsNoChange() =
        assertFalse(base.withBaseline().copy(amountText = "12").copy(amountText = "").hasUnsavedChanges)
    @Test fun kindIsNotAChange() = assertFalse(base.withBaseline().copy(kind = TransactionKind.INCOME).hasUnsavedChanges)
    @Test fun dateAndTimeAreChanges() {
        assertTrue(base.withBaseline().copy(date = D.minusDays(1)).hasUnsavedChanges)
        assertTrue(base.withBaseline().copy(time = T.plusMinutes(5)).hasUnsavedChanges)
    }
    @Test fun tagsAndPendingTagsAreChanges() {
        assertTrue(base.withBaseline().copy(selectedTagIds = setOf(3)).hasUnsavedChanges)
        assertTrue(base.withBaseline().copy(pendingTagNames = listOf("trip")).hasUnsavedChanges)
    }
    @Test fun screenStateIsNoChange() = assertFalse(
        base.withBaseline().copy(
            showDeleteConfirm = true, createAnother = true, isOverflow = true,
            errors = setOf(TransactionDraftError.AMOUNT_INVALID), dateTouched = true,
        ).hasUnsavedChanges,
    )
    @Test fun prefillFromUntouchedTabRebases() =
        assertFalse(base.withBaseline().prefilled("", 7, null, null, "", rebase = true).hasUnsavedChanges)
    @Test fun prefillFromTypedTabIsAChange() =
        assertTrue(base.withBaseline().prefilled("12", 7, null, null, "", rebase = false).hasUnsavedChanges)
    @Test fun nextEntryHasNoChanges() {
        val next = base.withBaseline().copy(amountText = "12", description = "x").nextEntry(LocalTime.of(9, 30))
        assertFalse(next.hasUnsavedChanges)
        assertEquals(1L, next.selectedAccountId)
        assertEquals(D, next.date)
    }
}
