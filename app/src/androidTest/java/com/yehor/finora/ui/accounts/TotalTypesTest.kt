package com.yehor.finora.ui.accounts

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TotalTypesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val pln = CurrencyRegistry.get("PLN")
    private val shown = mutableListOf<Set<AccountType>>()
    private val saved = mutableListOf<Set<AccountType>>()
    private var restores = 0

    private fun account(id: Long, name: String, type: AccountType, minor: Long, code: String = "PLN") = AccountWithBalance(
        Account(id, name, CurrencyRegistry.get(code), type, null, null, null, AccountStatus.ACTIVE, 0),
        Balance.Value(Money(minor, CurrencyRegistry.get(code))),
        true,
    )

    private val example = listOf(
        account(1, "Main card", AccountType.BANK, 320_000), account(2, "Cash wallet", AccountType.CASH, 30_000),
        account(3, "Savings jar", AccountType.SAVINGS, 100_000), account(4, "Broker", AccountType.INVESTMENT, 1_200_000),
        account(5, "Denys", AccountType.DEBT, 3_500), account(6, "Anna", AccountType.DEBT, 12_000),
        account(7, "Vadym", AccountType.DEBT, -4_000), account(8, "Max", AccountType.DEBT, 0),
    )

    private fun state(counted: Set<AccountType> = TotalTypes.DEFAULT, temporary: Boolean = false, active: List<AccountWithBalance> = example) =
        AccountsUiState(
            loading = false,
            active = active,
            valuation = ValuationCardLogic.build(active, pln, RateTable.EMPTY, 0, counted, temporary),
            displayCurrency = pln,
            layout = AccountLayout(settledIds = setOf(8)),
        )

    private var current by mutableStateOf(state())

    private fun show(state: AccountsUiState) {
        current = state
        rule.setContent {
            PreviewTheme(dark = false) {
                AccountsContent(
                    current, onOpen = {}, onAdd = {}, onAddTransfer = {}, onRestore = {},
                    onShowTotal = { shown += it },
                    onSaveTotalTypes = { saved += it },
                    onRestoreTotal = { restores++ },
                )
            }
        }
    }

    private fun text(text: String) = rule.onNodeWithText(text)

    private fun openSheet() {
        rule.onNodeWithText("4\u00A0500.00", substring = true).performClick()
        text("What counts in the total").assertExists()
    }

    private val both = setOf(AccountType.BANK, AccountType.CASH, AccountType.SAVINGS)

    @Test
    fun theHeaderNamesWhatIsNotCounted() {
        show(state())
        text("3 of 7 accounts").assertExists()
        text("Not included: Investments 12\u00A0000 · Debts +115").assertExists()
    }

    @Test
    fun everythingCountedReadsAsBefore() {
        show(state(counted = AccountType.entries.toSet()))
        text("7 accounts").assertExists()
        rule.onNodeWithText("Not included", substring = true).assertDoesNotExist()
    }

    @Test
    fun aSumWithAMissingRateIsNamedWithoutANumber() {
        show(state(active = example + account(9, "Yuki", AccountType.DEBT, 5_000, "JPY")))
        text("Not included: Investments 12\u00A0000 · Debts").assertExists()
    }

    @Test
    fun showNowReportsTheTickedTypes() {
        show(state())
        openSheet()
        text("+115.00 zł").assertExists()
        text("Debts").performScrollTo().performClick()
        text("Show now").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(both + AccountType.DEBT), shown) }
        assertEquals(emptyList<Any>(), saved)
        text("What counts in the total").assertDoesNotExist()
    }

    @Test
    fun byDefaultReportsTheTickedTypes() {
        show(state())
        openSheet()
        text("Cash").performScrollTo().performClick()
        text("By default").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(both - AccountType.CASH), saved) }
        assertEquals(emptyList<Any>(), shown)
    }

    @Test
    fun closingTheSheetChangesNothing() {
        show(state())
        openSheet()
        text("Debts").performScrollTo().performClick()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(emptyList<Any>(), shown + saved)
    }

    @Test
    fun nothingTickedTurnsBothButtonsOff() {
        show(state())
        openSheet()
        text("All types").performClick() // partial → all
        text("All types").performClick() // all → none
        text("Show now").performScrollTo().assertIsNotEnabled()
        text("By default").assertIsNotEnabled()
        text("Bank").performScrollTo().performClick()
        text("Show now").performScrollTo().assertIsEnabled()
    }

    @Test
    fun aTemporaryTotalSaysSoAndCanBeRestored() {
        show(state(counted = setOf(AccountType.BANK), temporary = true))
        text("Shown temporarily").assertExists()
        rule.onNodeWithText("Not included", substring = true).assertDoesNotExist()
        text("Restore").performClick()
        rule.runOnIdle { assertEquals(1, restores) }
    }
}
