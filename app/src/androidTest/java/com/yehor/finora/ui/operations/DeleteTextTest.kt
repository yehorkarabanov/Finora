package com.yehor.finora.ui.operations

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Rule
import org.junit.Test

/** The question before a transaction is deleted. */
class DeleteTextTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")

    private fun change(name: String, minor: Long) = BalanceChange(Account(1, name, pln, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0), Money(minor, pln))

    private fun show(vararg changes: BalanceChange) = rule.setContent { PreviewTheme(dark = false) { Text(deleteText(changes.toList())) } }

    @Test
    fun severalAccountsHaveNoShares() {
        show(change("Parents", 300_000), change("My card", 100_000))
        rule.onNodeWithText("The expense will be deleted from every account. Balances will change:\nParents: +3\u00A0000.00 zł\nMy card: +1\u00A0000.00 zł").assertExists()
    }

    @Test
    fun aDebtIsAShare() {
        show(change("Parents", 300_000), change("My card", 100_000), change("Denys", -100_000))
        rule.onNodeWithText("The expense and its shares will be deleted.", substring = true).assertExists()
    }
}
