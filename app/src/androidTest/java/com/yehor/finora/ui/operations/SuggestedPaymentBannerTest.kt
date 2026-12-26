package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.capture.PaymentPrefill
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What the form says about a payment from a notification before anything is saved. */
class SuggestedPaymentBannerTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val paid = Money(1_000, CurrencyRegistry.get("EUR"))
    private val card = PickableAccount(Account(1, "My card", pln, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0), false)
    private var skipped = 0

    private fun show(state: TransactionEditUiState) = rule.setContent {
        PreviewTheme(dark = false) {
            Column(Modifier.requiredWidth(280.dp)) {
                ExpenseIncomeDetailsBody(state, ExpenseIncomeActions(onSkipSuggestion = { skipped++ }), rememberExpenseIncomePickerState(), null, null)
            }
        }
    }

    @Test
    fun anAmountThatWasNotRecalculated() {
        val prefill = PaymentPrefill(TransactionKind.EXPENSE, "10.00", null, null, "Lidl", 0, paid = paid, currency = paid.currency)
        show(TransactionEditUiState(amountText = "10.00", selectedAccountId = 1, accounts = listOf(card), suggested = prefill))
        rule.onNodeWithText("You paid 10.00 €. The amount is not recalculated, check it").assertExists()
    }

    @Test
    fun aPaymentThatIsThereAlready() {
        val lunch = RecordedAmount(5, TransactionKind.EXPENSE, setOf(Money(1_000, pln)), 0, "Lunch")
        show(TransactionEditUiState(amountText = "10.00", selectedAccountId = 1, accounts = listOf(card), alreadyRecorded = lunch))
        rule.onNodeWithText("Looks already added: Lunch", substring = true).assertExists()
        rule.onNodeWithText("Don’t add").performClick()
        rule.runOnIdle { assertEquals(1, skipped) }
    }
}
