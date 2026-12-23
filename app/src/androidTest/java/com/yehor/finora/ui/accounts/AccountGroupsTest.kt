package com.yehor.finora.ui.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountGroupsTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val opened = mutableListOf<Long>()
    private val groupMoves = mutableListOf<Pair<Int, Int>>()
    private var transfers = 0

    private fun account(id: Long, name: String, type: AccountType, minor: Long) =
        AccountWithBalance(Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(minor, pln)), true)

    private val card = account(1, "Main card", AccountType.BANK, 320_000)
    private val denys = account(2, "Denys", AccountType.DEBT, 15_500)
    private val vadym = account(3, "Vadym", AccountType.DEBT, -4_000)
    private val max = account(4, "Max", AccountType.DEBT, 0)
    private val olga = account(5, "Olga", AccountType.DEBT, 0)

    private fun state(
        vararg accounts: AccountWithBalance,
        order: List<AccountGroup> = listOf(AccountGroup.ACCOUNTS, AccountGroup.DEBTS),
        reordering: Boolean = false,
    ) = AccountsUiState(
        loading = false,
        active = accounts.toList(),
        layout = AccountLayout(order, accounts.filter { it.settled }.map { it.account.id }.toSet()),
        debtTotals = debtTotals(accounts.filter { it.account.type == AccountType.DEBT }, pln, RateTable.EMPTY, 0),
        reordering = reordering,
    )

    private var current by mutableStateOf(AccountsUiState())

    private fun show(state: AccountsUiState) {
        current = state
        rule.setContent {
            PreviewTheme(dark = false) {
                AccountsContent(
                    current,
                    onOpen = { opened += it },
                    onAdd = {},
                    onAddTransfer = { transfers++ },
                    onRestore = {},
                    onStartReorder = { current = current.copy(reordering = true) },
                    onMoveGroup = { from, to -> groupMoves += from to to },
                )
            }
        }
    }

    private fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top

    private fun assertAbsent(text: String) = rule.onNodeWithText(text).assertDoesNotExist()

    @Test
    fun withoutDebtsThereAreNoTitles() {
        show(state(card))
        rule.onNodeWithText("Main card", useUnmergedTree = true).assertExists()
        assertAbsent("ACCOUNTS")
        assertAbsent("DEBTS")
    }

    @Test
    fun debtsAreAGroupWithBothSums() {
        show(state(card, denys, vadym))
        assertTrue(top("ACCOUNTS") < top("Main card"))
        assertTrue(top("Main card") < top("DEBTS"))
        rule.onNodeWithText("+155 · -40 zł").assertExists()
        assertTrue(top("Denys") < top("Vadym"))
        // The bank has a "this month" change (a dash here), a debt doesn't.
        rule.onAllNodesWithText("—", useUnmergedTree = true).fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test
    fun debtsPutFirstAreDrawnFirst() {
        show(state(card, denys, order = listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS)))
        assertTrue(top("Denys") < top("ACCOUNTS"))
    }

    @Test
    fun settledDebtsOpenInPlace() {
        show(state(card, denys, max, olga))
        rule.onNodeWithText("Settled").assertExists()
        rule.onNodeWithText("2 accounts").assertExists()
        assertAbsent("Max")
        rule.onNodeWithText("Settled").performClick()
        rule.onNodeWithText("Max").performClick()
        rule.runOnIdle { assertEquals(listOf(4L), opened) }
    }

    @Test
    fun whenEveryDebtIsSettledOnlyTheirRowIsLeft() {
        show(state(card, max))
        rule.onNodeWithText("DEBTS").assertExists()
        rule.onNodeWithText("Settled").assertExists()
        rule.onNodeWithText("zł · ", substring = true).assertDoesNotExist()
    }

    @Test
    fun groupsMoveInReorderModeAndSettledDebtsAreHidden() {
        show(state(card, denys, vadym, max, reordering = true))
        assertAbsent("Settled")
        assertAbsent("+155 · -40 zł")
        val actions = rule.onNodeWithText("DEBTS").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move up"), actions.map { it.label })
        rule.runOnIdle { actions.single().action() }
        assertEquals(listOf(1 to 0), groupMoves)
    }

    @Test
    fun aLongPressOnADebtStartsTheMode() {
        show(state(card, denys, vadym))
        rule.onNodeWithText("Denys").performTouchInput { longClick() }
        rule.onNodeWithText("Done").assertExists()
        rule.runOnIdle { assertEquals(emptyList<Long>(), opened) }
    }

    @Test
    fun oneAccountIsEnoughForATransfer() {
        show(state(card))
        rule.onNodeWithContentDescription("Add transfer").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1, transfers) }
    }
}
