package com.yehor.finora.ui.analytics

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatisticsAccountsTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val opened = mutableListOf<Long>()
    private var plain = Color.Unspecified
    private var income = Color.Unspecified

    private fun view(id: Long, name: String, type: AccountType, net: Long, status: AccountStatus = AccountStatus.ACTIVE) =
        AccountPeriodView(
            Account(id, name, pln, type, null, null, null, status, 0),
            AccountPeriodRow(id, Money(0, pln), Money(0, pln), Money(net, pln)),
        )

    private fun show(vararg rows: AccountPeriodView, layout: AccountLayout) = rule.setContent {
        PreviewTheme(dark = false) {
            plain = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
            income = androidx.compose.material3.MaterialTheme.finance.income
            LazyColumn { accountItems(rows.toList(), layout, inWidgets = false, onOpen = { opened += it }) }
        }
    }

    private fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top

    private fun colorOf(text: String): Color {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!(results)
        val layout = results.single()
        return layout.layoutInput.text.spanStyles.firstOrNull { it.item.color != Color.Unspecified }?.item?.color
            ?: layout.layoutInput.style.color
    }

    private val debtsFirst = AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(3))

    @Test
    fun debtsAreAGroupWithSettledOnesFolded() {
        show(
            view(1, "Main card", AccountType.BANK, 0), view(2, "Denys", AccountType.DEBT, 0), view(3, "Max", AccountType.DEBT, 0),
            layout = debtsFirst,
        )
        assertTrue(top("DEBTS") < top("Denys"))
        assertTrue(top("Settled") < top("ACCOUNTS"))
        rule.onNodeWithText("Max").assertDoesNotExist()
        rule.onNodeWithText("Settled").performClick()
        rule.onNodeWithText("Max").performClick()
        rule.runOnIdle { assertEquals(listOf(3L), opened) }
    }

    @Test
    fun lendingIsNotColoredAsIncome() {
        show(
            view(1, "Main card", AccountType.BANK, 12_300), view(2, "Denys", AccountType.DEBT, 10_000),
            layout = AccountLayout(),
        )
        assertEquals(income, colorOf("123.00"))
        assertEquals(plain, colorOf("100.00"))
    }

    @Test
    fun withoutDebtsThereAreNoTitles() {
        show(view(1, "Main card", AccountType.BANK, 0), layout = AccountLayout())
        rule.onNodeWithText("ACCOUNTS").assertDoesNotExist()
    }
}
