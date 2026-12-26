package com.yehor.finora.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.search.NameMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountPickerTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val selected = mutableListOf<Long>()
    private val added = mutableListOf<Pair<String, String>>()

    private var names = NameMatcher()

    private fun account(id: Long, name: String, type: AccountType) =
        PickableAccount(Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0), false)

    private val card = account(1, "Main card", AccountType.BANK)
    private val denys = account(2, "Denys", AccountType.DEBT)
    private val max = account(3, "Max", AccountType.DEBT)

    private fun show(
        accounts: List<PickableAccount> = listOf(card, denys, max),
        canAdd: Boolean = true,
        selectedId: Long? = null,
        several: SeveralAccountsOption? = null,
    ) = rule.setContent {
        PreviewTheme(dark = false) {
            AccountPickerContent(
                accounts = accounts,
                data = AccountPickerData(AccountLayout(settledIds = setOf(3)), recentCurrencies = listOf(eur), names = names),
                selectedAccountId = selectedId,
                onSelect = { selected += it },
                newDebt = if (canAdd) NewDebtOption(pln) { name, currency -> added += name to currency.code } else null,
                several = several,
            )
        }
    }

    private val field get() = rule.onNode(hasSetTextAction())

    private fun type(text: String) = field.performTextInput(text)

    @Test
    fun groupsWithoutSettledDebts() {
        show()
        rule.onNodeWithText("ACCOUNTS").assertExists()
        rule.onNodeWithText("DEBTS").assertExists()
        rule.onNodeWithText("Max").assertDoesNotExist()
        rule.onNodeWithText("Denys").performClick()
        rule.runOnIdle { assertEquals(listOf(2L), selected) }
    }

    @Test
    fun typingNarrowsTheListAndFindsSettledOnes() {
        show()
        type("ma")
        rule.onNodeWithText("Denys").assertDoesNotExist()
        rule.onNodeWithText("ACCOUNTS").assertDoesNotExist()
        rule.onNodeWithText("Bank · PLN").assertExists()
        rule.onNodeWithText("Debt · PLN").assertExists()
        rule.onNodeWithText("Max").performClick()
        rule.runOnIdle { assertEquals(listOf(3L), selected) }
    }

    @Test
    fun aPersonIsFoundInAnotherAlphabet() {
        names = runBlocking { IcuNameMatcher(Dispatchers.Default).get() }
        show()
        type("Денис")
        val found = rule.onNodeWithText("Denys")
        assertTrue(found.getUnclippedBoundsInRoot().top < rule.onNodeWithText("Add “Денис”").getUnclippedBoundsInRoot().top)
        rule.onNodeWithText("Main card").assertDoesNotExist()
        found.performClick()
        rule.runOnIdle { assertEquals(listOf(2L), selected) }
    }

    @Test
    fun aNewPersonIsAddedUnderTheMatches() {
        show()
        type("  Den  ")
        val add = rule.onNodeWithText("Add “Den”")
        assertTrue(rule.onNodeWithText("Denys").getUnclippedBoundsInRoot().top < add.getUnclippedBoundsInRoot().top)
        add.performClick()
        rule.runOnIdle { assertEquals(listOf("Den" to "PLN"), added) }
    }

    @Test
    fun thePillChangesTheirCurrency() {
        show()
        type("Igor")
        rule.onNodeWithText("PLN").performClick()
        rule.onNodeWithText("EUR", substring = true).performClick()
        rule.onNodeWithText("Add “Igor”").performClick()
        rule.runOnIdle { assertEquals(listOf("Igor" to "EUR"), added) }
    }

    @Test
    fun newDebtPutsTheCursorInTheField() {
        show(accounts = listOf(card))
        field.assertIsNotFocused()
        rule.onNodeWithText("New debt").performScrollTo().performClick()
        field.assertIsFocused()
        assertEquals(emptyList<Any>(), added)
    }

    @Test
    fun severalAccountsAreAnActionOfTheirGroup() {
        var opened = 0
        show(several = SeveralAccountsOption(note = null) { opened++ })
        // Beside the title, above every account: it is not one of them.
        val action = rule.onNodeWithText("Several")
        assertTrue(bounds("Several").bottom <= bounds("Main card").top)
        // Its whole target opens it, though it reaches past the title.
        action.assertHeightIsAtLeast(48.dp).performTouchInput {
            click(Offset(centerX, top + 2.dp.toPx()))
            click(Offset(centerX, bottom - 2.dp.toPx()))
        }
        rule.runOnIdle { assertEquals(2 to emptyList<Long>(), opened to selected) }
    }

    @Test
    fun everyGroupTitleHasTheSameGaps() {
        show(several = SeveralAccountsOption(note = null) {})
        val search = field.getUnclippedBoundsInRoot()
        val card = rule.onNodeWithText("Main card").getUnclippedBoundsInRoot()
        val person = rule.onNodeWithText("Denys").getUnclippedBoundsInRoot()
        val accounts = bounds("ACCOUNTS")
        val debts = bounds("DEBTS")
        assertEquals((accounts.top - search.bottom).value, (debts.top - card.bottom).value, 0.5f)
        assertEquals((card.top - accounts.bottom).value, (person.top - debts.bottom).value, 0.5f)
    }

    /** Of the text itself, not of the row or the button it is in. */
    private fun bounds(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun theActionIsThereWithoutDebtsToo() {
        show(accounts = listOf(card), canAdd = false, several = SeveralAccountsOption(note = null) {})
        rule.onNodeWithText("ACCOUNTS").assertExists()
        rule.onNodeWithText("Several").assertExists()
    }

    @Test
    fun severalAccountsNeedAnAmount() {
        var opened = 0
        show(several = SeveralAccountsOption(note = "Enter the amount first") { opened++ })
        rule.onNodeWithText("Enter the amount first").assertDoesNotExist()
        rule.onNodeWithText("Several").performClick()
        rule.onNodeWithText("Enter the amount first").assertExists()
        rule.runOnIdle { assertEquals(0, opened) }
    }

    @Test
    fun severalAccountsAreOnlyOfferedWhereTheyCanPay() {
        show()
        rule.onNodeWithText("Several").assertDoesNotExist()
    }

    @Test
    fun spacesAreNotAName() {
        show()
        type("   ")
        rule.onAllNodesWithText("Add", substring = true).fetchSemanticsNodes().let { assertEquals(0, it.size) }
        rule.onNodeWithText("Denys").assertExists()
    }

    @Test
    fun aNameTooLongForAnAccountCannotBeAdded() {
        show()
        type("a".repeat(51))
        rule.onNodeWithText("Name is too long (50 characters at most)").assertExists()
        rule.onNodeWithText("Add “", substring = true).performClick()
        rule.runOnIdle { assertEquals(emptyList<Any>(), added) }
    }

    @Test
    fun withoutAddingItOnlySearches() {
        show(canAdd = false)
        rule.onNodeWithText("Search").assertExists()
        rule.onNodeWithText("New debt").assertDoesNotExist()
        type("Igor")
        rule.onNodeWithText("Add “", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Nothing found").assertExists()
    }

    @Test
    fun aPersonNotSavedYetIsMarked() {
        val igor = PickableAccount(NewDebt(-2, "Igor", pln, 0xFFDC2626).toAccount(), false)
        show(accounts = listOf(card, denys, igor), selectedId = -2)
        rule.onNodeWithText("Igor").assertExists()
        rule.onNodeWithText("new", useUnmergedTree = true).assertExists()
    }
}
