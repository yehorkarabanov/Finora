package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** The account row of an expense that several accounts pay. */
class PaymentShelfRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val bill = Money(400_000, pln)
    private val results = mutableListOf<PaymentDraft>()

    private fun account(id: Long, name: String, type: AccountType = AccountType.BANK, currency: Currency = pln) =
        PickableAccount(Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0), false)

    private val parents = account(1, "Parents")
    private val card = account(2, "My card")
    private val euro = account(3, "Revolut", currency = eur)
    private val denys = account(4, "Denys", AccountType.DEBT)
    private val quarter = SplitPerson(2, ShareRule.Fraction(4))

    private fun exact(text: String) = ShareRule.exact(text, bill)

    private fun show(amount: String, vararg others: SplitPerson, debt: String? = null, fontScale: Float = 1f, balances: List<Money> = emptyList(), isEdit: Boolean = false) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                val state = TransactionEditUiState(
                    isEdit = isEdit, balances = balances.withIndex().associate { (i, money) -> i + 1L to money },
                    amountText = amount, selectedAccountId = 1, accounts = listOf(parents, card, euro, denys),
                    payment = SplitDraft(ShareRule.Equal, others.toList()).takeIf { others.isNotEmpty() },
                    paymentMain = parents.account, paymentAccounts = listOf(card, euro),
                    split = debt?.let { SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, exact(it)))) }, splitPeople = listOf(denys),
                )
                val actions = ExpenseIncomeActions(onPaymentChange = { results += it })
                val pickers = rememberExpenseIncomePickerState()
                Column(Modifier.requiredWidth(280.dp).verticalScroll(rememberScrollState())) {
                    ExpenseIncomeDetailsBody(state, actions, pickers, null, null)
                }
                ExpenseIncomePickers(state, actions, pickers, null)
            }
        }
    }

    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    @Test
    fun itSaysWhoPaysWhatAndOpensTheSheet() {
        show("4000", quarter, debt = "1000")
        node("Accounts").assertExists()
        node("2 accounts").assertExists()
        node("Parents\u00A03\u00A0000 · My card\u00A01\u00A0000").assertExists()
        node("my share 3\u00A0000.00 zł").assertExists()
        node("Accounts").performClick()
        node("Pay 4\u00A0000 zł").assertExists()
        // By its name: on a narrow screen the middle of a row is its amount.
        node("My card").performClick()
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals(listOf(PaymentDraft(1, SplitDraft(ShareRule.Equal, emptyList()))), results) }
    }

    @Test
    fun itSaysWhatIsLeftOnEachAccount() {
        show("4000", quarter, balances = listOf(Money(850_000, pln), Money(80_000, pln)))
        node("Parents\u00A03\u00A0000 · 5\u00A0500.00 zł left").assertExists()
        node("My card\u00A01\u00A0000 · below zero: -200.00 zł").assertExists()
        node("Parents\u00A03\u00A0000 · My card\u00A01\u00A0000").assertDoesNotExist()
    }

    @Test
    fun anAccountWhoseBalanceIsNotKnownIsStillListed() {
        show("4000", quarter, balances = listOf(Money(850_000, pln)))
        node("Parents\u00A03\u00A0000 · 5\u00A0500.00 zł left").assertExists()
        node("My card\u00A01\u00A0000").assertExists()
    }

    @Test
    fun aSavedPaymentIsInTheBalancesAlready() {
        show("4000", quarter, balances = listOf(Money(550_000, pln), Money(80_000, pln)), isEdit = true)
        node("Parents\u00A03\u00A0000 · My card\u00A01\u00A0000").assertExists()
    }

    @Test
    fun nothingIsLeftWhileThePartsDoNotFit() {
        show("900", SplitPerson(2, exact("1000")), balances = listOf(Money(850_000, pln), Money(80_000, pln)))
        rule.onNodeWithText("below zero", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun oneAccountOpensThePicker() {
        show("4000")
        node("Account").performClick()
        rule.onNodeWithText("Several").performClick()
        node("Pay 4\u00A0000 zł").assertExists()
    }

    @Test
    fun withoutAnAmountNothingIsDivided() {
        show("", quarter)
        node("2 accounts").assertExists()
        // Here and in the "Split" row.
        rule.onAllNodesWithText("Enter the amount first", useUnmergedTree = true).assertCountEquals(2)
        node("Accounts").performClick()
        rule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun aTypedPartThatWasLeftBehind() {
        show("4400", SplitPerson(2, exact("1000")))
        node("Parents\u00A03\u00A0400 · My card\u00A01\u00A0000").assertExists()
        node("My card: 1\u00A0000 zł not recalculated").assertExists()
    }

    @Test
    fun partsAboveTheAmount() {
        show("900", SplitPerson(2, exact("1000")))
        node("The parts exceed the amount by 100.00 zł").assertExists()
    }

    @Test
    fun anAmountToType() {
        show("4000", SplitPerson(3, ShareRule.Fraction(4)))
        node("Revolut: enter the amount for the account").assertExists()
    }

    @Test
    fun anAccountInAnotherCurrencySaysWhatItPays() {
        show("4000", SplitPerson(3, ShareRule.Fraction(4), Recorded.Typed(Money(23_400, eur), Money(100_000, pln))), debt = "3500")
        node("Parents\u00A03\u00A0000 · Revolut\u00A01\u00A0000\u00A0zł\u00A0→ 234\u00A0€").assertExists()
        node("The amounts are too small to divide between the accounts").assertDoesNotExist()
    }

    @Test
    fun anAmountTooSmallToDivide() {
        show("4000", SplitPerson(3, ShareRule.Fraction(4), Recorded.Typed(Money(1, eur), Money(100_000, pln))), debt = "3500")
        node("The amounts are too small to divide between the accounts").assertExists()
    }

    @Test
    fun aMainAccountThatPaysNothing() {
        show("4000", SplitPerson(3, exact("4000"), Recorded.Typed(Money(93_600, eur), Money(400_000, pln))))
        node("Nothing is taken from Parents: untick it").assertExists()
    }

    @Test
    fun nothingIsCutWithLargeText() {
        show("4000", quarter, fontScale = 2f)
        listOf("Accounts", "2 accounts\nParents\u00A03\u00A0000 · My card\u00A01\u00A0000").forEach { text ->
            node(text).performScrollTo()
            val layout = mutableListOf<TextLayoutResult>().also {
                node(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it)
            }.single()
            assertFalse(text, (0 until layout.lineCount).any { layout.isLineEllipsized(it) })
            assertEquals(text.length, layout.getLineEnd(layout.lineCount - 1))
        }
    }
}
