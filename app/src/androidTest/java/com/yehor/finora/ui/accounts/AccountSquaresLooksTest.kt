package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Accounts of a look with widgets: squares and a card with the total. */
class AccountSquaresLooksTest {
    @get:Rule
    val rule = createComposeRule()

    private val usd = CurrencyRegistry.get("USD")
    private val opened = mutableListOf<Long>()
    private var starts = 0
    private var restores = 0
    private val begun = mutableListOf<String>()
    private var current by mutableStateOf(AccountsUiState())

    private fun account(id: Long, name: String, minor: Long = 1_000, type: AccountType = AccountType.BANK) =
        AccountWithBalance(Account(id, name, usd, type, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(minor, usd)), true)

    private fun state(vararg active: AccountWithBalance, temporary: Boolean = false) = AccountsUiState(
        loading = false,
        active = active.toList(),
        valuation = ValuationCardLogic.build(active.toList(), usd, RateTable.EMPTY, 0, TotalTypes.DEFAULT, temporary),
        displayCurrency = usd,
        trends = active.associate { it.account.id to AccountTrend(listOf(1, 3, 2), -61_230) },
    )

    private fun show(state: AccountsUiState, fontScale: Float = 1f) {
        current = state
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PreviewTheme(dark = false, StyleId.NOTHING) {
                    Box(Modifier.requiredSize(360.dp, 800.dp)) {
                        AccountsContent(
                            current, onOpen = { opened += it }, onAdd = { begun += "account" }, onAddTransfer = {}, onRestore = {},
                            onRestoreBackup = { begun += "restore" },
                            onStartReorder = { starts++; current = current.copy(reordering = true) },
                            onFinishReorder = { current = current.copy(reordering = false) },
                            onRestoreTotal = { restores++ },
                        )
                    }
                }
            }
        }
    }

    private fun square(name: String) = rule.onNodeWithContentDescription("$name, ", substring = true)

    private val five = arrayOf(account(1, "Card"), account(2, "Cash"), account(3, "Jar"), account(4, "Stocks"), account(5, "Mono"))

    @Test
    fun theLastOddSquareIsAsWideAsTheList() {
        show(state(*five))
        val first = square("Card").getUnclippedBoundsInRoot()
        val last = square("Mono").getUnclippedBoundsInRoot()
        assertEquals((first.width * 2 + WidgetGap).value, last.width.value, 1f)
    }

    @Test
    fun talkBackSaysTypeAndCurrency() {
        show(state(account(1, "Card", 421_840)))
        rule.onNodeWithContentDescription("Card, bank, ${Money(421_840, usd).format()}, ${Money(-61_230, usd).format()} this month").performClick()
        rule.runOnIdle { assertEquals(listOf(1L), opened) }
    }

    @Test
    fun aLongNameIsCutAndALongBalanceIsNot() {
        show(state(account(1, "A very long name of an account that nobody could read", 123_456_789_012), account(2, "Cash")))
        val (short, long) = listOf("Cash", "A very long name of an account that nobody could read").map { square(it).getUnclippedBoundsInRoot() }
        assertEquals(short.width.value, long.width.value, 0.5f)
        assertEquals("as high as its neighbour", short.height.value, long.height.value, 0.5f)
    }

    @Test
    fun withoutAccountsThereAreTwoWaysToBegin() {
        show(AccountsUiState(loading = false))
        rule.onNodeWithText("No accounts yet").assertIsDisplayed()
        rule.onNodeWithText("Add account").assertIsDisplayed().performClick()
        rule.onNodeWithText("Restore from backup").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(listOf("account", "restore"), begun) }
    }

    @Test
    fun reorderingShowsTheListAndDoneTheSquares() {
        show(state(*five).copy(reordering = true))
        rule.onNodeWithText("Card · USD").assertIsDisplayed()
        square("Card").assertDoesNotExist()
        rule.onNodeWithText("Done").performClick()
        square("Card").assertIsDisplayed()
    }

    @Test
    fun atTwoTimesThereIsOneColumn() {
        show(state(account(1, "Card"), account(2, "Cash")), fontScale = 2f)
        assertTrue(square("Cash").getUnclippedBoundsInRoot().top >= square("Card").getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun holdingASquareStartsReordering() {
        show(state(*five))
        square("Cash").performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(1, starts) }
    }

    @Test
    fun theTotalStillOpensItsTypes() {
        show(state(account(1, "Card"), account(2, "Cash", 2_500), account(3, "Broker", 1_200_000, AccountType.INVESTMENT)))
        rule.onNodeWithText("Not included: Investments 12\u00A0000").assertExists()
        rule.onNodeWithText("2 of 3 accounts").assertExists()
        rule.onNodeWithText("35.00", substring = true).performClick()
        rule.onNodeWithText("What counts in the total").assertExists()
    }

    @Test
    fun aTotalForNowCanBeRestored() {
        show(state(account(1, "Card"), temporary = true))
        rule.onNodeWithText("Restore").performClick()
        rule.runOnIdle { assertEquals(1, restores) }
    }
}
