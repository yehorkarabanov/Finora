package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountChecklistTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")

    private fun account(id: Long, name: String, type: AccountType) =
        Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val card = account(1, "Main card", AccountType.BANK)
    private val denys = account(2, "Denys", AccountType.DEBT)
    private val max = account(3, "Max", AccountType.DEBT)
    private val olga = account(4, "Olga", AccountType.DEBT)
    private val everyone = listOf(card, denys, max, olga)
    private val debtsFirst = AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(3, 4))

    private var excluded by mutableStateOf(emptySet<Long>())

    private fun show(accounts: List<Account> = everyone, layout: AccountLayout = debtsFirst) = rule.setContent {
        PreviewTheme(dark = false) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AccountsPill(accounts, excluded, onClick = {})
                AccountChecklist(accounts, layout, excluded, { excluded = it })
            }
        }
    }

    private fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top

    @Test
    fun groupsFollowTheOwnersOrderAndSettledDebtsShareTheLastRow() {
        show()
        assertTrue(top("DEBTS") < top("Denys"))
        assertTrue(top("Denys") < top("Settled"))
        assertTrue(top("Settled") < top("ACCOUNTS"))
        assertTrue(top("ACCOUNTS") < top("Main card"))
        rule.onNodeWithText("2 accounts").assertExists()
        rule.onNodeWithText("Max").assertDoesNotExist()
    }

    @Test
    fun withoutDebtsTheListLooksAsBefore() {
        show(listOf(card), AccountLayout())
        rule.onNodeWithText("ACCOUNTS").assertDoesNotExist()
        rule.onNodeWithText("DEBTS").assertDoesNotExist()
        rule.onNodeWithText("Main card", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theSettledCheckboxSwitchesAllOfThem() {
        show()
        rule.onNodeWithText("Settled").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(setOf(3L, 4L), excluded) }
        rule.onNodeWithText("Settled").performClick()
        rule.runOnIdle { assertEquals(emptySet<Long>(), excluded) }
    }

    @Test
    fun oneSettledDebtCanBeChosen() {
        show()
        rule.onNodeWithContentDescription("Expand").performScrollTo().performClick()
        rule.onNodeWithText("Max").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(setOf(3L), excluded) }
        rule.onNodeWithText("Olga").assertExists()
        // Partly chosen: it stays open, so the choice is never hidden.
        rule.onNodeWithContentDescription("Collapse").assertIsNotEnabled()
    }

    @Test
    fun aPartialChoiceOpensTheRowByItself() {
        excluded = setOf(4)
        show()
        rule.onNodeWithText("Max").assertExists()
        rule.onNodeWithText("Olga").assertExists()
    }

    @Test
    fun allAccountsSwitchesTheSettledOnesToo() {
        show()
        val all = rule.onNodeWithText("Denys").let { rule.onNodeWithText("All accounts", useUnmergedTree = false) }
        rule.runOnIdle { assertEquals(emptySet<Long>(), excluded) }
        excluded = setOf(1)
        rule.waitForIdle()
        all.performClick()
        rule.runOnIdle { assertEquals("everything again", emptySet<Long>(), excluded) }
    }

    @Test
    fun thePillNamesAChosenDebtThatWasSettled() {
        excluded = setOf(1, 2, 4)
        show()
        // The pill and the opened row.
        rule.onNodeWithText("1 account").assertDoesNotExist()
        assertEquals(2, rule.onAllNodesWithText("Max").fetchSemanticsNodes().size)
    }
}
