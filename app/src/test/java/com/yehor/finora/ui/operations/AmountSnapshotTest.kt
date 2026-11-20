package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountSnapshotTest {

    @Test
    fun expenseRestoreSetsAmount() {
        val calls = mutableListOf<String>()
        val actions = ExpenseIncomeActions(onAmountChange = { calls += "amount($it)" })
        AmountSnapshot("64.20", null, false).restore(actions)
        assertEquals(listOf("amount(64.20)"), calls)
    }

    @Test
    fun linkedTransferRestoreRelinks() {
        val calls = mutableListOf<String>()
        val actions = transferActions(calls)
        AmountSnapshot("10", "10", true).restore(actions)
        assertEquals(listOf("sent(10)", "relink"), calls)
    }

    @Test
    fun unlinkedTransferRestoresBoth() {
        val calls = mutableListOf<String>()
        val actions = transferActions(calls)
        AmountSnapshot("10", "9.50", false).restore(actions)
        assertEquals(listOf("sent(10)", "received(9.50)"), calls)
    }

    @Test
    fun snapshotsReadTheStateFields() {
        assertEquals(AmountSnapshot("5", null, false), TransactionEditUiState(amountText = "5").amountSnapshot())
        assertEquals(
            AmountSnapshot("1", "2", false),
            TransferEditUiState(sentText = "1", receivedText = "2", receivedLinked = false).amountSnapshot(),
        )
    }

    private fun transferActions(calls: MutableList<String>) = TransferFormActions(
        onSentChange = { calls += "sent($it)" },
        onReceivedChange = { calls += "received($it)" },
        onRelinkReceived = { calls += "relink" },
    )
}
