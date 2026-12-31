package com.yehor.finora.ui.accounts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDeletion
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountDeleteDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val calls = mutableListOf<String>()

    private fun account(id: Long, name: String, type: AccountType, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id, name, pln, type, null, null, null, status, 0)

    private val card = account(1, "Main card", AccountType.BANK)
    private val denys = account(2, "Denys", AccountType.DEBT)
    private val anna = account(3, "Anna", AccountType.DEBT)
    private val denysDeletion = AccountDeletion(2, listOf(Money(8_500, pln)), 1, 0, 0, listOf(BalanceChange(card, Money(-5_000, pln))))

    private fun show(account: Account, deletion: AccountDeletion, schedules: Int = 0, fontScale: Float = 1f) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AccountDeleteDialog(
                    account, deletion, schedules,
                    onDelete = { calls += "delete" }, onArchive = { calls += "archive" }, onDismiss = { calls += "cancel" },
                )
            }
        }
    }

    @Test
    fun aDebtWithShares() {
        show(denys, denysDeletion)
        rule.onNodeWithText("Delete the account Denys?").assertExists()
        rule.onNodeWithText("2 expenses stay. Denys's share, 85.00 zł, becomes yours, so your spending grows by as much.").assertExists()
        rule.onNodeWithText("1 transfer is deleted. Main card: -50.00 zł.").assertExists()
        rule.onNodeWithText("To keep the history, archive the account instead.").assertExists()
        listOf("Archive", "Cancel", "Delete").forEach { rule.onNodeWithText(it).performClick() }
        rule.runOnIdle { assertEquals(listOf("archive", "cancel", "delete"), calls) }
    }

    @Test
    fun severalCurrenciesAndNothingElseDeleted() {
        show(denys, AccountDeletion(1, listOf(Money(8_500, pln), Money(2_000, eur))))
        rule.onNodeWithText("1 expense stays. Denys's share, 85.00 zł and 20.00 €, becomes yours, so your spending grows by as much.").assertExists()
        rule.onNodeWithText("deleted.", substring = true).assertDoesNotExist()
    }

    @Test
    fun anArchivedDebtHasNoArchiveButton() {
        show(account(2, "Denys", AccountType.DEBT, AccountStatus.ARCHIVED), denysDeletion)
        rule.onNodeWithText("Archive").assertDoesNotExist()
        rule.onNodeWithText("To keep the history", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Delete").performClick()
        rule.runOnIdle { assertEquals(listOf("delete"), calls) }
    }

    @Test
    fun thePayingAccountNamesTheDebts() {
        show(card, AccountDeletion(0, emptyList(), 1, 3, 2, listOf(BalanceChange(denys, Money(-3_500, pln)), BalanceChange(anna, Money(-6_000, pln)))), schedules = 1)
        rule.onNodeWithText("This account has 4 transactions.", substring = true).assertExists()
        rule.onNodeWithText("2 of the expenses are shared, so debts change too: Denys: -35.00 zł, Anna: -60.00 zł.").assertExists()
        rule.onNodeWithText("1 recurring schedule", substring = true).assertExists()
    }

    @Test
    fun partsOfPaymentsStayWithTheOthers() {
        show(card, AccountDeletion(deletedParts = 2, deletedSplits = 1, balanceChanges = listOf(BalanceChange(denys, Money(-100_000, pln)))))
        rule.onNodeWithText("The account and its initial balance will be deleted.").assertExists()
        rule.onNodeWithText("2 expenses paid from several accounts stay without this account's part.").assertExists()
        rule.onNodeWithText("1 of the expenses is shared, so debts change too: Denys: -1\u00A0000.00 zł.").assertExists()
    }

    @Test
    fun aTransferTakesTheOtherBalanceAlong() {
        // Vadym paid 40 for me and got them back: without him the card has them again.
        show(account(4, "Vadym", AccountType.DEBT), AccountDeletion(deletedTransfers = 1, deletedOther = 1, balanceChanges = listOf(BalanceChange(card, Money(4_000, pln)))))
        rule.onNodeWithText("Delete account?").assertExists()
        rule.onNodeWithText("This account has 2 transactions.", substring = true).assertExists()
        rule.onNodeWithText("Balances will change: Main card: +40.00 zł.").assertExists()
        rule.onNodeWithText("Archive").performClick()
        rule.runOnIdle { assertEquals(listOf("archive"), calls) }
    }

    @Test
    fun anAccountThatChangesNothingElse() {
        show(card, AccountDeletion(deletedOther = 1))
        rule.onNodeWithText("Balances will change", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Archive").assertDoesNotExist()
        rule.onNodeWithText("Delete").performClick()
        rule.runOnIdle { assertEquals(listOf("delete"), calls) }
    }

    @Test
    fun buttonsStayInSightWithLargeText() {
        show(denys, denysDeletion, fontScale = 2f)
        listOf("Delete", "Archive", "Cancel").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }
}
