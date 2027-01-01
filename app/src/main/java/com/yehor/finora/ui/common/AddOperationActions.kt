package com.yehor.finora.ui.common

import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.RecurringNew
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.operations.EditorMode

/** "Add expense / income / transfer": the same actions on Home, Transactions and account details; only Transactions has a new schedule too. */
class AddOperationActions(
    val onExpense: () -> Unit,
    val onIncome: () -> Unit,
    val onTransfer: () -> Unit,
    val onRecurring: () -> Unit,
) {
    companion object {
        /** Opens the transaction form through [navigate]; [sourceAccountId] preselects the account. */
        fun of(navigate: (FinoraRoute) -> Unit, sourceAccountId: Long? = null): AddOperationActions =
            AddOperationActions(
                onExpense = { navigate(TransactionNew(EditorMode.EXPENSE, sourceAccountId = sourceAccountId)) },
                onIncome = { navigate(TransactionNew(EditorMode.INCOME, sourceAccountId = sourceAccountId)) },
                onTransfer = { navigate(TransactionNew(EditorMode.TRANSFER, sourceAccountId = sourceAccountId)) },
                onRecurring = { navigate(RecurringNew) },
            )
    }
}
