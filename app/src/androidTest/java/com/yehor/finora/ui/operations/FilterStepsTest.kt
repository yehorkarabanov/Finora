package com.yehor.finora.ui.operations

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.TransactionFilter
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The filter sheet that changes in place, in its real window. */
@RunWith(AndroidJUnit4::class)
class FilterStepsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val pln = CurrencyRegistry.get("PLN")
    private val accounts = listOf("Main", "Cash").mapIndexed { i, name ->
        Account(i + 1L, name, pln, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, i.toLong())
    }
    private val applied = mutableListOf<TransactionFilter>()
    private var closed = 0

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)
    private fun tap(id: Int) = rule.onNodeWithText(text(id)).performClick()

    // The keyboard of the system stays closed: it opens in its own time and lifts the sheet, so a tap on "Reset" could land
    // beside it or on "Done".
    @OptIn(ExperimentalComposeUiApi::class)
    private fun show(sections: Set<FilterSection> = setOf(FilterSection.TYPE, FilterSection.ACCOUNT, FilterSection.CATEGORY, FilterSection.DATE)) = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
                TransactionFilterSheet(TransactionFilter(), accounts, AccountLayout(), previewCategories, emptyList(), null, { applied += it }, { closed++ }, sections)
            }
        }
    }

    @Test
    fun everythingIsAppliedByTheLastDone() {
        show()
        tap(R.string.transaction_kind_expense)
        tap(R.string.filter_accounts)
        rule.onNodeWithText("Cash").performClick()
        tap(R.string.selector_done)
        tap(R.string.filter_categories)
        rule.onNodeWithText("Groceries").performClick()
        rule.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        rule.onNodeWithText("Main").assertIsDisplayed()
        rule.onNodeWithText("Groceries").assertIsDisplayed()
        rule.runOnIdle { assertEquals(0, applied.size + closed) }
        tap(R.string.selector_done)
        rule.runOnIdle {
            assertEquals(listOf(TransactionFilter(types = setOf(OperationType.EXPENSE), accountIds = setOf(1), categoryIds = setOf(1))), applied)
            assertEquals(1, closed)
        }
    }

    @Test
    fun systemBackLeavesTheStepAndNotTheSheet() {
        show()
        tap(R.string.filter_accounts)
        rule.onNodeWithText("Cash").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.onNodeWithText(text(R.string.filter_title)).assertIsDisplayed()
        rule.runOnIdle { assertEquals(0, closed) }
    }

    @Test
    fun resetIsThereOnlyWithSomethingToReset() {
        show()
        rule.onNodeWithText(text(R.string.filter_reset)).assertDoesNotExist()
        tap(R.string.transaction_kind_income)
        tap(R.string.filter_reset)
        rule.onNodeWithText(text(R.string.filter_reset)).assertDoesNotExist()
        tap(R.string.selector_done)
        rule.runOnIdle { assertEquals(listOf(TransactionFilter()), applied) }
    }

    @Test
    fun anAmountIsTypedAndTakenBack() {
        show(setOf(FilterSection.AMOUNT))
        rule.onNodeWithContentDescription(text(R.string.filter_amount_from)).performTextInput("100")
        rule.onAllNodes(hasText(pln.symbol)).onFirst().assertIsDisplayed()
        tap(R.string.filter_reset)
        rule.onNodeWithContentDescription(text(R.string.filter_amount_to)).performTextInput("5")
        tap(R.string.selector_done)
        rule.runOnIdle { assertEquals(listOf(AmountRange(pln, null, 500)), applied.map { it.amount }) }
    }
}
