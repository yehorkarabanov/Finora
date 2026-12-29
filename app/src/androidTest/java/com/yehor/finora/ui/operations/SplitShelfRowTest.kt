package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The "Split" row in the details of an expense. */
class SplitShelfRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val bill = Money(18_000, pln)
    private var results = mutableListOf<SplitDraft?>()

    private fun account(id: Long, name: String, type: AccountType) =
        PickableAccount(Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0), false)

    private val card = account(1, "Main card", AccountType.BANK)
    private val denys = account(2, "Denys", AccountType.DEBT)
    private val anna = account(3, "Anna", AccountType.DEBT)

    private fun show(amount: String, split: SplitDraft?, accountId: Long = 1, fontScale: Float = 1f) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                val state = TransactionEditUiState(
                    amountText = amount, selectedAccountId = accountId, accounts = listOf(card, denys, anna),
                    split = split, splitPeople = listOf(denys, anna).filter { it.account.id != accountId },
                )
                val actions = ExpenseIncomeActions(onSplitChange = { draft, _ -> results += draft })
                val pickers = rememberExpenseIncomePickerState()
                Column(Modifier.requiredWidth(280.dp).verticalScroll(rememberScrollState())) {
                    ExpenseIncomeDetailsBody(state, actions, pickers, null, null)
                }
                ExpenseIncomePickers(state, actions, pickers, null)
            }
        }
    }

    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun exact(text: String) = ShareRule.exact(text, bill)
    private fun split(vararg people: SplitPerson) = SplitDraft(ShareRule.Equal, people.toList())

    @Test
    fun itIsTheLastRow() {
        show("180", null)
        val tags = node("Tags").fetchSemanticsNode().positionInRoot.y
        assertTrue(node("Split").fetchSemanticsNode().positionInRoot.y > tags)
        node("With whom").assertExists()
    }

    @Test
    fun withoutAnAmountItSaysWhatIsMissing() {
        show("", null)
        node("Enter the amount first").assertExists()
        rule.onNodeWithText("Split").performScrollTo().performClick()
        rule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun fromADebtItIsTheDebtTransfer() {
        show("100", null, accountId = 2)
        node("Split").assertDoesNotExist()
        assertTrue(node("Debt transfer").fetchSemanticsNode().positionInRoot.y > node("Tags").fetchSemanticsNode().positionInRoot.y)
        rule.onNodeWithText("Debt transfer").performScrollTo().performClick()
        node("My debt").assertExists()
        node("Denys in total").assertExists()
        rule.onNodeWithText("Anna").performClick()
        node("200.00 zł").assertExists()
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals(listOf(split(SplitPerson(3, DebtTransfer.part(Money(10_000, pln))))), results.toList()) }
    }

    @Test
    fun theDebtTransferIsSummedUp() {
        show("100", split(SplitPerson(3, DebtTransfer.part(Money(4_000, pln)))), accountId = 2)
        node("+40.00 zł").assertExists()
        node("Anna\u00A040").assertExists()
    }

    @Test
    fun withoutADebtOfMineTheTransferCanStillBeOpened() {
        show("", null, accountId = 2)
        rule.onNodeWithText("Debt transfer").performScrollTo().performClick()
        rule.onNodeWithText("Done").assertExists()
    }

    @Test
    fun itSumsTheSplitUp() {
        show("180", split(SplitPerson(2), SplitPerson(3)))
        node("my share 60.00 zł").assertExists()
        node("Denys\u00A060 · Anna\u00A060").assertExists()
    }

    @Test
    fun itSaysWhatWasNotRecalculated() {
        show("210", split(SplitPerson(2, exact("80")), SplitPerson(3)))
        node("my share 65.00 zł").assertExists()
        node("Denys\u00A080 · Anna\u00A065").assertExists()
        node("Denys: 80 zł not recalculated").assertExists()
    }

    @Test
    fun itSaysWhenATypedShareGotAnotherCurrency() {
        // 40 € were typed for a bill of 67 €, which is paid in złoty now.
        val typed = ShareRule.exact("40", Money(6_700, CurrencyRegistry.get("EUR")))
        show("286", split(SplitPerson(2, typed)))
        node("Denys: 40 € became 40 zł. Check the amount").assertExists()
    }

    @Test
    fun itSaysHowMuchIsTooMuch() {
        show("180", split(SplitPerson(2, exact("80")), SplitPerson(3, exact("120"))))
        node("Shares exceed the total by 20.00 zł").assertExists()
    }

    @Test
    fun closingTheSheetChangesNothing() {
        show("180", split(SplitPerson(2)))
        rule.onNodeWithText("Split").performScrollTo().performClick()
        rule.onNodeWithText("Split 180 zł").assertExists()
        rule.onNodeWithText("Anna").performClick()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Split 180 zł")).fetchSemanticsNodes().isEmpty() }
        assertTrue(results.isEmpty())
    }

    @Test
    fun doneReportsTheSplit() {
        show("180", split(SplitPerson(2)))
        rule.onNodeWithText("Split").performScrollTo().performClick()
        rule.onNodeWithText("Anna").performClick()
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals(listOf(split(SplitPerson(2), SplitPerson(3))), results.toList()) }
    }

    @Test
    fun largeTextKeepsTheAmounts() {
        show("180", split(SplitPerson(2, exact("80")), SplitPerson(3)), fontScale = 2f)
        val summary = "my share 50.00 zł\nDenys\u00A080 · Anna\u00A050"
        val layout = mutableListOf<TextLayoutResult>().also {
            node(summary).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it)
        }.single()
        assertFalse((0 until layout.lineCount).any { layout.isLineEllipsized(it) })
        assertEquals(summary.length, layout.getLineEnd(layout.lineCount - 1))
    }
}
