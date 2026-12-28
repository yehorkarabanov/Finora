package com.yehor.finora.ui.accounts

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The page of an account in a look with widgets. */
class AccountDetailLooksTest {
    @get:Rule
    val rule = createComposeRule()

    private val usd = CurrencyRegistry.get("USD")
    private val done = mutableListOf<String>()

    private fun show(status: AccountStatus = AccountStatus.ACTIVE) = rule.setContent {
        PreviewTheme(dark = false, StyleId.NOTHING) {
            AccountDetailContent(
                state = AccountDetailUiState.Loaded(
                    detail = AccountDetail(Account(1, "Main card", usd, AccountType.BANK, null, null, null, status, 0), Balance.Value(Money(4_620_000, usd)), null, null),
                    trend = AccountTrend(listOf(1, 3, 2), 324_000),
                ),
                onBack = {}, onEdit = {}, onTransfer = { done += "transfer" }, onAddExpense = { done += "expense" }, onAddIncome = { done += "income" },
                onOpenTransaction = {}, onShowAllTransactions = {}, onOpenStatistics = { done += "statistics" }, onSetArchived = {}, onDelete = {},
            )
        }
    }

    @Test
    fun theFiguresAreSaidInWords() {
        show()
        rule.onNodeWithText("Bank | USD").assertExists()
        rule.onNodeWithContentDescription("Current balance, 46\u00A0200.00 $").assertExists()
        rule.onNodeWithContentDescription("+3\u00A0240.00 $ this month").assertExists()
        rule.onNodeWithContentDescription("No initial balance").assertExists()
    }

    @Test
    fun theFourActionsAreOnTheirCard() {
        show()
        listOf("Expense", "Income", "Transfer", "Statistics").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.runOnIdle { assertEquals(listOf("expense", "income", "transfer", "statistics"), done) }
    }

    @Test
    fun anArchivedAccountOnlyHasItsStatistics() {
        show(AccountStatus.ARCHIVED)
        listOf("Expense", "Income", "Transfer").forEach { rule.onNodeWithText(it).assertIsNotEnabled() }
        rule.onNodeWithText("Statistics").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf("statistics"), done) }
    }
}
