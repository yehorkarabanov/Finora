package com.yehor.finora.ui.navigation

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.ui.operations.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Test

class RepeatLastRouteTest {
    @Test fun expenseRepeatsAsExpenseDuplicate() =
        assertEquals(TransactionNew(EditorMode.EXPENSE, duplicateOf = 7), repeatLastRoute(RepeatSource(7, OperationType.EXPENSE)))

    @Test fun incomeRepeatsAsIncomeDuplicate() =
        assertEquals(TransactionNew(EditorMode.INCOME, duplicateOf = 8), repeatLastRoute(RepeatSource(8, OperationType.INCOME)))

    @Test fun transferRepeatsAsTransferDuplicate() =
        assertEquals(TransactionNew(EditorMode.TRANSFER, duplicateOf = 9), repeatLastRoute(RepeatSource(9, OperationType.TRANSFER)))
}
