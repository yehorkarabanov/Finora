package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.joinedPayment
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The forms a payment from several accounts takes in lists. */
class PaymentRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val rentCategory = Category(1, "Rent", null, null, CategoryType.EXPENSE, null, 0)

    private fun account(id: Long, name: String, type: AccountType = AccountType.BANK, currency: Currency = pln) =
        Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val parents = account(1, "Parents")
    private val card = account(2, "My card")
    private val denys = account(3, "Denys", AccountType.DEBT)
    private val debt = ExpenseSplit(
        Money(300_000, pln), Money(200_000, pln), ShareRule.Equal,
        listOf(ExpenseShare(denys, Money(100_000, pln), Money(100_000, pln), ShareRule.exact(Money(100_000, pln), Money(300_000, pln)), null)),
    )

    private fun rent(split: ExpenseSplit? = debt, other: Account = card, paid: Long = 100_000, text: String? = "Apartment"): TransactionItem =
        TransactionItem(7, OperationType.EXPENSE, 0, text, rentCategory, emptyList(), emptyList(), emptyList(), 0, 0).joinedPayment(
            7,
            listOf(
                PaymentPart(7, parents, Money(300_000, pln), Money(300_000, pln), ShareRule.Equal, null, split),
                PaymentPart(8, other, Money(100_000, pln), Money(paid, other.currency), ShareRule.Fraction(4), null, null),
            ),
        )

    private fun show(item: TransactionItem, accounts: Set<Long> = emptySet(), lines: Boolean = true, fontScale: Float = 1f) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Column(Modifier.requiredWidth(280.dp)) {
                    TransactionRow(item, onClick = {}, accountIds = accounts, showShares = lines)
                }
            }
        }
    }

    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private val mark get() = rule.onNodeWithContentDescription("Paid from several accounts", useUnmergedTree = true)

    private fun layoutOf(text: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
        node(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it)
    }.single()

    @Test
    fun allAccountsThenTheDebts() {
        show(rent())
        listOf("Apartment", "-4\u00A0000.00 zł", "Rent").forEach { node(it).assertExists() }
        mark.assertExists()
        val lines = listOf("Parents", "My card", "My share", "Denys")
        val tops = lines.map { node(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        listOf("-3\u00A0000.00 zł", "-1\u00A0000.00 zł", "3\u00A0000.00 zł", "+1\u00A0000.00 zł").forEach { node(it).assertExists() }
    }

    @Test
    fun theAccountsStandApartFromTheShares() {
        show(rent())
        val (parents, card, mine, denys) = listOf("Parents", "My card", "My share", "Denys").map { node(it).getUnclippedBoundsInRoot() }
        assertEquals("inside a group", (card.top - parents.bottom).value, (denys.top - mine.bottom).value, 0.01f)
        assertTrue("between the groups", mine.top - card.bottom > card.top - parents.bottom)
        // Every line starts with its icon.
        assertTrue(parents.left > node("Apartment").getUnclippedBoundsInRoot().left)
    }

    @Test
    fun withoutDebtsThereAreOnlyTheAccounts() {
        show(rent(split = null))
        listOf("-4\u00A0000.00 zł", "-3\u00A0000.00 zł", "-1\u00A0000.00 zł").forEach { node(it).assertExists() }
        node("My share").assertDoesNotExist()
    }

    @Test
    fun oneAccountShowsAnOrdinaryRow() {
        show(rent(), accounts = setOf(2))
        listOf("-1\u00A0000.00 zł", "Rent · My card").forEach { node(it).assertExists() }
        listOf("Parents", "My card", "My share", "-4\u00A0000.00 zł").forEach { node(it).assertDoesNotExist() }
        mark.assertExists()
    }

    @Test
    fun theMainAccountShowsItsDebts() {
        show(rent(), accounts = setOf(1))
        listOf("-3\u00A0000.00 zł", "Rent · Parents", "2\u00A0000.00 zł", "+1\u00A0000.00 zł").forEach { node(it).assertExists() }
        node("-1\u00A0000.00 zł").assertDoesNotExist()
    }

    @Test
    fun aDebtShowsItsShareOfTheWholeBill() {
        show(rent(), accounts = setOf(3))
        listOf("+1\u00A0000.00 zł", "of 4\u00A0000 zł · Parents, My card").forEach { node(it).assertExists() }
        node("-3\u00A0000.00 zł").assertDoesNotExist()
    }

    @Test
    fun withoutTheMainAccountItsDebtIsNoShareOfTheOthers() {
        show(rent(), accounts = setOf(2, 3))
        listOf("Rent", "My card", "Denys", "+1\u00A0000.00 zł").forEach { node(it).assertExists() }
        rule.onAllNodesWithText("-1\u00A0000.00 zł", useUnmergedTree = true).assertCountEquals(2)
        node("My share").assertDoesNotExist()
    }

    @Test
    fun elsewhereItIsAnOrdinaryRowThen() {
        show(rent(), accounts = setOf(2, 3), lines = false)
        node("Rent · My card").assertExists()
    }

    @Test
    fun elsewhereItIsOneLine() {
        show(rent(split = null), lines = false)
        listOf("-4\u00A0000.00 zł", "Rent · Parents, My card").forEach { node(it).assertExists() }
        node("-3\u00A0000.00 zł").assertDoesNotExist()
        mark.assertExists()
    }

    @Test
    fun elsewhereWithADebtMyShareMatters() {
        show(rent(), lines = false)
        node("My share 3\u00A0000 · Denys").assertExists()
    }

    @Test
    fun aForeignAccountShowsBothAmounts() {
        show(rent(split = null, other = account(4, "Revolut", currency = eur), paid = 23_400))
        node("1\u00A0000.00 zł → -234.00 €").assertExists()
    }

    @Test
    fun aForeignAccountAloneShowsWhatItPaid() {
        show(rent(split = null, other = account(4, "Revolut", currency = eur), paid = 23_400), accounts = setOf(4))
        listOf("-234.00 €", "Rent · Revolut").forEach { node(it).assertExists() }
    }

    @Test
    fun withoutANoteTheTitleIsTheCategory() {
        show(rent(split = null, text = null), lines = false)
        listOf("Rent", "Parents, My card").forEach { node(it).assertExists() }
    }

    @Test
    fun anOrdinaryExpenseHasNoMark() {
        show(TransactionItem(1, OperationType.EXPENSE, 0, "Coffee", rentCategory, emptyList(), emptyList(), listOf(TransactionEntryView(card, Money(-1_500, pln))), 0, 0))
        mark.assertDoesNotExist()
        listOf("-15.00 zł", "Rent · My card").forEach { node(it).assertExists() }
    }

    /** The line of "Repeat last": the title may be cut there, so the amount and every paying account are apart from it. */
    @Test
    fun aPaymentIsSaidInALineWithAllItsAccounts() {
        val item = rent()
        lateinit var line: TransactionLine
        rule.setContent { PreviewTheme(dark = false) { line = transactionLine(item) } }
        rule.runOnIdle {
            assertEquals("Apartment", line.title)
            assertTrue(line.rest, line.rest.contains("4\u00A0000.00"))
            item.payment!!.parts.forEach { assertTrue(line.rest, it.account.name in line.rest) }
        }
    }

    @Test
    fun noAmountIsCutWithLargeText() {
        show(rent(), fontScale = 2f)
        listOf("-3\u00A0000.00 zł", "-1\u00A0000.00 zł", "3\u00A0000.00 zł", "+1\u00A0000.00 zł").forEach { assertFalse(it, layoutOf(it).hasVisualOverflow) }
    }

    @Test
    fun theAccountsAreWholeInTheShortFormWithLargeText() {
        show(rent(split = null), lines = false, fontScale = 2f)
        assertFalse(layoutOf("Rent · Parents, My card").let { it.isLineEllipsized(it.lineCount - 1) })
    }
}
