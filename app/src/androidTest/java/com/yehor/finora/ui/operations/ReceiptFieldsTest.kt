package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.tag.Tag
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The details of an operation as a receipt: everything the sheet can do is there. */
class ReceiptFieldsTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private var edits = 0
    private var removedShares = 0
    private var swaps = 0
    private val targets = mutableListOf<TransferTarget>()
    private val stages = mutableListOf<EditorStage>()
    private val events = mutableListOf<Long?>()
    private lateinit var pickers: ExpenseIncomePickerState

    private fun account(id: Long, name: String, type: AccountType = AccountType.BANK, currency: Currency = pln) =
        Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val card = account(1, "Main card")
    private val cash = account(2, "Cash")
    private val denys = account(3, "Denys", AccountType.DEBT)
    private val anna = account(4, "Anna", AccountType.DEBT)
    private val euro = account(5, "Revolut", currency = eur)
    private val trip = Event(7, "Weekend", "A", 0, emptyList(), emptyList())

    private val expense = TransactionEditUiState(
        amountText = "180",
        selectedAccountId = 1,
        accounts = listOf(card, cash, denys, anna).map { PickableAccount(it, false) },
        balances = mapOf(1L to Money(31_200, pln)),
        categories = listOf(Category(1, "Food", "restaurant", null, CategoryType.EXPENSE, null, 0)),
        selectedCategoryId = 1,
        splitPeople = listOf(denys, anna).map { PickableAccount(it, false) },
        allTags = listOf(Tag(1, "Holiday", null, 0)),
    )
    private val transfer = TransferEditUiState(
        sourceAccountId = 1,
        destAccountId = 2,
        sentText = "100",
        receivedText = "100",
        allAccounts = listOf(card, cash, euro),
        balances = mapOf(1L to Money(31_200, pln), 2L to Money(5_000, pln)),
        categories = listOf(Category(1, "Between accounts", "home", null, CategoryType.TRANSFER, null, 0)),
        selectedCategoryId = 1,
    )
    private var state by mutableStateOf(expense)

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false, StyleId.NOTHING) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { content() }
        }
    }

    private fun showTransaction(initial: TransactionEditUiState, fontScale: Float = 1f) {
        state = initial
        show(fontScale) {
            val actions = ExpenseIncomeActions(
                onRemoveSplit = { removedShares++ },
                onToggleTag = { state = state.copy(selectedTagIds = state.selectedTagIds + it) },
                onEventChange = { events += it },
            )
            pickers = rememberExpenseIncomePickerState()
            Column(Modifier.requiredWidth(320.dp).verticalScroll(rememberScrollState())) {
                ExpenseIncomeDetailsBody(state, actions, pickers, null, null, onEditAmount = { edits++ })
            }
        }
    }

    private fun showTransfer(initial: TransferEditUiState, fontScale: Float = 1f) = show(fontScale) {
        Column(Modifier.requiredWidth(320.dp).verticalScroll(rememberScrollState())) {
            TransferDetailsBody(initial, TransferTarget.SENT, { targets += it }, { stages += it }, TransferFormActions(onSwap = { swaps++ }), rememberTransferPickerState(), null)
        }
    }

    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun split(vararg people: SplitPerson) = SplitDraft(ShareRule.Equal, people.toList())
    private fun exact(text: String) = ShareRule.exact(text, Money(18_000, pln))

    /** Each of [texts] is there, once. */
    private fun assertOnce(vararg texts: String) = texts.forEach { text ->
        assertEquals(text, 1, rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** Every text that is laid out is whole, and inside the 320dp of the form. */
    private fun assertNothingIsCut() {
        val written = SemanticsMatcher("has a text layout") { SemanticsActions.GetTextLayoutResult in it.config }
        val nodes = rule.onAllNodes(written, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.size > 5)
        val inScrolledRow = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        nodes.filterNot(inScrolledRow::matches).forEach { node ->
            val layout = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            val name = node.words()
            assertTrue("cut: $name", (0 until layout.lineCount).none { layout.isLineEllipsized(it) })
            assertTrue("higher than its place: $name", layout.multiParagraph.height <= node.size.height + 1f)
        }
    }

    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    @Test
    fun anExpenseHasEverythingOnce() {
        showTransaction(expense.copy(events = listOf(trip)))
        assertOnce("Merchant & Description", "Category", "Food", "Account", "Main card", "312.00 zł", "Left", "132.00 zł", "Tags", "Split", "Event")
    }

    @Test
    fun theHeadSaysTheDateAndAnotherDayIsAPill() {
        val today = LocalDate.now()
        showTransaction(expense.copy(date = today, time = LocalTime.of(9, 41)))
        fun head() = rule.onAllNodes(hasText("9:41", substring = true), useUnmergedTree = true)
        head().assertCountEquals(1)
        node("Other").assert(hasAnyAncestor(isNotSelected()))
        rule.runOnIdle { state = state.copy(date = today.minusDays(5)) }
        head().assertCountEquals(1)
        node("Other").assert(hasAnyAncestor(isSelected()))
    }

    @Test
    fun anIncomeHasNoSplit() {
        showTransaction(expense.copy(kind = TransactionKind.INCOME, categories = listOf(Category(1, "Salary", "home", null, CategoryType.INCOME, null, 0))))
        assertOnce("Category", "Salary", "Account", "Main card", "Becomes", "492.00 zł", "Tags")
        node("Split").assertDoesNotExist()
    }

    @Test
    fun aTransferHasEverythingOnce() {
        showTransfer(transfer)
        assertOnce("From", "Main card", "To", "Cash", "Left", "212.00 zł", "Becomes", "150.00 zł", "Category", "Between accounts", "Tags", "Description")
    }

    @Test
    fun aPressOnTheAmountGoesBackToIt() {
        showTransaction(expense)
        rule.onNode(SemanticsMatcher("edits the amount") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit amount" }).performClick()
        rule.runOnIdle { assertEquals(1, edits) }
    }

    @Test
    fun splitWithoutAnAmountSaysWhatIsMissing() {
        showTransaction(expense.copy(amountText = ""))
        node("Enter the amount first").assertExists()
        rule.onNodeWithText("Split").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(false, pickers.split) }
    }

    @Test
    fun theSplitButtonOpensThePicker() {
        showTransaction(expense)
        rule.onNodeWithText("Split").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(true, pickers.split) }
    }

    @Test
    fun aSplitFromADebtCanBeRemoved() {
        showTransaction(expense.copy(selectedAccountId = 3, split = split(SplitPerson(4)), splitPeople = listOf(PickableAccount(anna, false))))
        node("An expense from a debt can't be split").assertExists()
        rule.onNodeWithText("Remove shares").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, removedShares) }
    }

    @Test
    fun aSplitHasARowForEverybody() {
        showTransaction(expense.copy(split = split(SplitPerson(3, exact("80")), SplitPerson(4))))
        assertOnce("Denys", "80.00 zł", "Anna", "My share")
        assertEquals("Anna's and mine", 2, rule.onAllNodes(hasText("50.00 zł"), useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithText("Anna", substring = true).performScrollTo().performClick()
        rule.runOnIdle { assertEquals("the whole group opens", true, pickers.split) }
    }

    @Test
    fun itSaysWhatWasNotRecalculated() {
        showTransaction(expense.copy(amountText = "210", split = split(SplitPerson(3, exact("80")), SplitPerson(4))))
        node("Denys: 80 zł not recalculated").assertExists()
    }

    @Test
    fun itSaysWhenATypedShareGotAnotherCurrency() {
        showTransaction(expense.copy(amountText = "286", split = split(SplitPerson(3, ShareRule.exact("40", Money(6_700, eur))))))
        node("Denys: 40 € became 40 zł. Check the amount").assertExists()
    }

    @Test
    fun severalAccountsSayWhatIsLeftOnEach() {
        showTransaction(
            expense.copy(
                balances = mapOf(1L to Money(31_200, pln), 2L to Money(9_000, pln)),
                payment = split(SplitPerson(2, exact("60"))),
                paymentMain = card,
                paymentAccounts = listOf(PickableAccount(cash, false)),
            ),
        )
        assertOnce("Paid from", "Main card", "120.00 zł", "Cash", "60.00 zł")
        node("Account").assertDoesNotExist()
        rule.onNode(hasText("192.00 zł", substring = true), useUnmergedTree = true).assertExists()
        rule.onNode(hasText("30.00 zł", substring = true), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aTagTurnsTheButtonIntoARow() {
        showTransaction(expense)
        rule.onNodeWithText("Tags").performScrollTo().performClick()
        rule.onNodeWithText("Holiday").performScrollTo().performClick()
        rule.onNodeWithText("Done").performScrollTo().performClick()
        assertOnce("Tags", "Holiday")
        rule.runOnIdle { assertEquals(setOf(1L), state.selectedTagIds) }
    }

    @Test
    fun anExpenseThatIsInNoEventHasAButton() {
        showTransaction(expense.copy(events = listOf(trip)))
        node("Add to an event").assertDoesNotExist()
        rule.onNodeWithText("Event").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(true, pickers.event) }
    }

    @Test
    fun anExpenseInAnEventNamesIt() {
        showTransaction(expense.copy(events = listOf(trip), eventId = 7))
        assertOnce("Event", "Weekend")
        rule.onNodeWithText("Weekend", substring = true).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(true, pickers.event) }
    }

    @Test
    fun aShareThatAnEventWroteCannotBeMoved() {
        showTransaction(expense.copy(events = listOf(trip), writtenByEventId = 7))
        assertOnce("Event", "Weekend", "Your share of what someone else paid for")
        rule.onNode(hasText("Weekend") and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun anExpenseFromADebtCanLeaveItsEvent() {
        showTransaction(expense.copy(events = listOf(trip), eventId = 7, selectedAccountId = 3))
        rule.onNodeWithText("Remove from the event").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf<Long?>(null), events.toList()) }
    }

    @Test
    fun aDifferentAmountIsTypedOnTheKeypad() {
        showTransfer(transfer)
        rule.onNodeWithText("Different amount").performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(listOf(TransferTarget.RECEIVED), targets.toList())
            assertEquals(listOf(EditorStage.AMOUNT), stages.toList())
        }
    }

    @Test
    fun theAccountsCanBeSwapped() {
        showTransfer(transfer)
        rule.onNodeWithContentDescription("Swap", substring = true).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, swaps) }
    }

    @Test
    fun atLargeTextAnExpenseIsWhole() {
        showTransaction(expense.copy(events = listOf(trip), eventId = 7, split = split(SplitPerson(3), SplitPerson(4))), fontScale = 2f)
        assertNothingIsCut()
    }

    @Test
    fun atLargeTextATransferIsWhole() {
        showTransfer(transfer.copy(destAccountId = 5, receivedLinked = false, receivedText = "23.50"), fontScale = 2f)
        assertNothingIsCut()
    }
}
