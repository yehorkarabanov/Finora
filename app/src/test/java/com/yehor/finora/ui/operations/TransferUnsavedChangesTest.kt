package com.yehor.finora.ui.operations

import com.yehor.finora.domain.operation.TransferDraftError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TransferUnsavedChangesTest {
    private val D = LocalDate.of(2026, 5, 10)
    private val T = LocalTime.of(14, 0)
    private val base = TransferEditUiState(sourceAccountId = 1, selectedCategoryId = 4, date = D, time = T)

    @Test fun noBaselineMeansNoChanges() = assertFalse(base.copy(sentText = "5").hasUnsavedChanges)
    @Test fun untouchedHasNoChanges() = assertFalse(base.withBaseline().hasUnsavedChanges)
    @Test fun sentAmountIsAChange() = assertTrue(base.withBaseline().copy(sentText = "12").hasUnsavedChanges)
    @Test fun destAccountIsAChange() = assertTrue(base.withBaseline().copy(destAccountId = 2).hasUnsavedChanges)
    @Test fun relinkAloneIsNoChange() = assertFalse(base.withBaseline().copy(receivedLinked = false).hasUnsavedChanges)
    @Test fun screenStateIsNoChange() = assertFalse(
        base.withBaseline().copy(
            showDeleteConfirm = true, isOverflow = true,
            errors = setOf(TransferDraftError.SAME_ACCOUNTS), dateTouched = true,
        ).hasUnsavedChanges,
    )
    @Test fun prefillFromTypedTabIsAChange() =
        assertTrue(base.withBaseline().prefilled("12", 7, null, null, "").hasUnsavedChanges)
    @Test fun rebaseOnlyWhenNeitherTabHasChanges() {
        assertTrue(rebaseOnSwitch(leavingHasChanges = false, targetHasChanges = false))
        assertFalse(rebaseOnSwitch(leavingHasChanges = true, targetHasChanges = false))
        assertFalse(rebaseOnSwitch(leavingHasChanges = false, targetHasChanges = true))
        assertFalse(rebaseOnSwitch(leavingHasChanges = true, targetHasChanges = true))
    }
}
