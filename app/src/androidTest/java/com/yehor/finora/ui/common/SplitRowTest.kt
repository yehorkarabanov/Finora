package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.operations.SummaryCard
import com.yehor.finora.ui.operations.TransactionsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** The forms a shared expense takes in lists. */
class SplitRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private var income = Color.Unspecified

    private fun account(id: Long, name: String, type: AccountType = AccountType.DEBT) =
        Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val card = account(1, "Main card", AccountType.BANK)

    private fun bill(vararg names: String, share: Long = 6_000, mine: Long = 6_000): TransactionItem {
        val shares = names.mapIndexed { i, name -> ExpenseShare(account(i + 2L, name), Money(share, pln), Money(share, pln), ShareRule.Equal, null) }
        val total = mine + shares.sumOf { it.share.amountMinor }
        return TransactionItem(
            1, OperationType.EXPENSE, 0, "Restaurant", null, emptyList(), emptyList(),
            listOf(TransactionEntryView(card, Money(-total, pln))) + shares.map { TransactionEntryView(it.account, it.recorded) }, 0, 0,
            split = ExpenseSplit(Money(total, pln), Money(mine, pln), ShareRule.Equal, shares),
        )
    }

    private fun show(item: TransactionItem, accounts: Set<Long> = emptySet(), lines: Boolean = true, fontScale: Float = 1f, onClick: () -> Unit = {}) =
        rule.setContent {
            PreviewTheme(dark = false) {
                income = com.yehor.finora.designsystem.theme.LocalFinanceColors.current.income
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Column(Modifier.requiredWidth(280.dp)) {
                        TransactionRow(item, onClick, accountIds = accounts, showShares = lines)
                    }
                }
            }
        }

    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    private fun layoutOf(text: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
        node(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it)
    }.single()

    @Test
    fun theListShowsEveryShare() {
        var clicks = 0
        show(bill("Denys", "Anna"), onClick = { clicks++ })
        listOf("-180.00 zł", "My share", "60.00 zł", "Denys", "Anna").forEach { node(it).assertExists() }
        rule.onNodeWithText("Restaurant").performClick()
        rule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun elsewhereItIsOneLine() {
        show(bill("Denys", "Anna"), lines = false)
        node("My share 60 · Denys, Anna").assertExists()
        node("Denys").assertDoesNotExist()
    }

    @Test
    fun aDebtShowsOnlyItsShare() {
        show(bill("Denys", "Anna"), accounts = setOf(2))
        node("of 180 zł · Main card").assertExists()
        node("-180.00 zł").assertDoesNotExist()
        node("Anna").assertDoesNotExist()
        assertNotEquals(income, layoutOf("+60.00 zł").layoutInput.style.color)
    }

    /** Vadym paid for me and for Igor. */
    private fun transfer(mine: Long = 10_000, note: String? = null): TransactionItem {
        val vadym = account(9, "Vadym")
        return bill("Igor", share = 10_000, mine = mine).let { item ->
            item.copy(description = note, entries = item.entries.map { if (it.account.id == card.id) it.copy(account = vadym) else it })
        }
    }

    @Test
    fun aDebtTransferSaysWhoseDebtWentThroughMe() {
        show(transfer())
        listOf("-200.00 zł", "Vadym", "My share", "Igor · debt transfer").forEach { node(it).assertExists() }
        rule.onAllNodes(androidx.compose.ui.test.hasText("100.00 zł"), useUnmergedTree = true).assertCountEquals(1)
        node("+100.00 zł").assertExists()
    }

    @Test
    fun whoOwesMeForATransferSeesWhoPaid() {
        show(transfer(), accounts = setOf(2))
        listOf("Debt transfer", "Vadym", "+100.00 zł").forEach { node(it).assertExists() }
        node("My share").assertDoesNotExist()
    }

    @Test
    fun aTransferWithANoteIsStillOne() {
        show(transfer(note = "Dinner"), accounts = setOf(2))
        listOf("Dinner", "Debt transfer · Vadym").forEach { node(it).assertExists() }
    }

    @Test
    fun aDebtMovedByAnEventSaysWhoseDebtChanged() {
        val (vadym, igor) = listOf(account(9, "Vadym"), account(2, "Igor"))
        show(
            TransactionItem(
                1, OperationType.TRANSFER, 0, "New Year", null, emptyList(), emptyList(),
                listOf(TransactionEntryView(vadym, Money(-4_000, pln)), TransactionEntryView(igor, Money(4_000, pln))), 0, 0, movedIn = "New Year",
            ),
        )
        listOf("Debt transfer", "Igor +40, Vadym −40 · New Year", "40.00 zł").forEach { node(it).assertExists() }
        node("Vadym → Igor").assertDoesNotExist()
    }

    @Test
    fun aTransferWithNothingOfMineIsNoSpending() {
        show(transfer(mine = 0))
        listOf("Debt transfer", "Vadym", "Igor · debt transfer").forEach { node(it).assertExists() }
        node("Uncategorized").assertDoesNotExist()
    }

    @Test
    fun severalDebtsShowTheirSum() {
        show(bill("Denys", "Anna", "Max"), accounts = setOf(2, 3))
        node("+120.00 zł").assertExists()
        node("Denys").assertExists()
        node("Anna").assertExists()
        node("Max").assertDoesNotExist()
        node("My share").assertDoesNotExist()
    }

    @Test
    fun anotherCurrencyShowsBothAmounts() {
        val item = bill("Denys")
        val share = item.split!!.shares.single().copy(share = Money(2_000, eur), recorded = Money(8_540, pln))
        show(item.copy(split = item.split!!.copy(shares = listOf(share))))
        node("20.00 € → +85.40 zł").assertExists()
    }

    @Test
    fun noAmountIsCutWithLargeText() {
        show(bill("Denys", "Anna Maria Kowalska", "Max", "Igor", "Vadym", share = 123_456_78, mine = 98_765_43), fontScale = 2f)
        listOf("98765.43 zł").forEach { assertFalse(it, layoutOf(it).hasVisualOverflow) }
        val lines = rule.onAllNodes(androidx.compose.ui.test.hasText("+123456.78 zł"), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(5, lines.size)
        lines.forEach { line ->
            val layout = mutableListOf<TextLayoutResult>().also { line.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            assertFalse(layout.hasVisualOverflow)
        }
    }

    @Test
    fun myShareIsWholeInTheShortFormWithLargeText() {
        show(bill("Denys", "Anna"), lines = false, fontScale = 2f)
        assertFalse(layoutOf("My share 60 · Denys, Anna").let { it.isLineEllipsized(it.lineCount - 1) })
    }

    private fun summary(others: Long, debts: Long, vararg chosen: Long) = rule.setContent {
        PreviewTheme(dark = false) {
            SummaryCard(
                TransactionsUiState(
                    filter = TransactionFilter(accountIds = chosen.toSet()),
                    accounts = listOf(card, account(2, "Denys"), account(3, "Anna")),
                    summary = listOf(CurrencySummary(pln, Money(0, pln), Money(10_000, pln), 3, Money(others, pln), Money(debts, pln))),
                ),
            )
        }
    }

    @Test
    fun summaryNamesWhatWasPaidForOthers() {
        summary(14_500, 0)
        node("Paid for others").assertExists()
        node("−145.00 zł").assertExists()
    }

    @Test
    fun summaryOfADebt() {
        summary(0, 8_500, 2)
        node("Paid for Denys").assertExists()
        node("+85.00 zł").assertExists()
        node("Paid for others").assertDoesNotExist()
    }
}
