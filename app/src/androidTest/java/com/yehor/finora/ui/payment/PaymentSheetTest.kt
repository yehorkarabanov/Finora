package com.yehor.finora.ui.payment

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PaymentSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val bill = Money(400_000, pln)
    private val rates = RateTable(mapOf(CurrencyPair(pln, eur) to RateQuote(BigDecimal("0.25"), LocalDate.of(2026, 12, 23), 0)))
    private var result: PaymentDraft? = null

    private fun account(id: Long, name: String, currency: Currency = pln) = Account(id, name, currency, AccountType.BANK, "bank", null, null, AccountStatus.ACTIVE, 0)

    private val parents = account(1, "Parents")
    private val card = PickableAccount(account(2, "My card"), false)
    private val cash = PickableAccount(account(3, "Cash"), false)
    private val quarter = SplitDraft(ShareRule.Equal, listOf(SplitPerson(2, ShareRule.Fraction(4))))

    private fun show(initial: SplitDraft? = null, others: List<PickableAccount> = listOf(card, cash), balances: Map<Long, Money> = emptyMap()) = rule.setContent {
        PreviewTheme(dark = false) {
            PaymentSheet(bill, parents, initial, others, AccountPickerData(), rates, balances, onDone = { result = it }, onDismiss = {})
        }
    }

    private val isButton = SemanticsMatcher("button") { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
    private fun press(vararg keys: String) = keys.forEach { rule.onNode(hasText(it) and isButton).performClick() }
    private fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun count(text: String, substring: Boolean = false) = rule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().size
    /** By its name: on a narrow screen the middle of a row is its amount. */
    private fun tick(name: String) = text(name).performClick()

    private val done get() = rule.onNodeWithText("Done")

    @Test
    fun aQuarterFromTheCard() {
        show()
        text("Pay 4\u00A0000 zł").assertExists()
        tick("My card")
        assertEquals(2, count("equally"))
        rule.onAllNodesWithText("2\u00A0000.00 zł").fetchSemanticsNodes().let { assertEquals(2, it.size) }
        rule.onNode(hasText("2\u00A0000.00 zł") and isButton and inRowOf("My card")).performClick()
        text("From My card").assertExists()
        press("¼")
        text("3\u00A0000.00 zł").assertExists()
        done.performClick()
        text("the rest").assertExists()
        text("Taken from accounts").assertExists()
        text("4\u00A0000.00 zł").assertExists()
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(1, quarter), result) }
    }

    private fun inRowOf(name: String) = SemanticsMatcher("in the row of $name") { node ->
        generateSequence(node) { it.parent }.any { parent -> parent.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true }
    }

    @Test
    fun whatIsLeftFollowsTheParts() {
        show(quarter, balances = mapOf(1L to Money(850_000, pln), 2L to Money(80_000, pln), 3L to Money(10_000, pln)))
        text("5\u00A0500.00 zł left").assertExists()
        text("below zero: -200.00 zł").assertExists()
        assertEquals("nothing about an account that doesn't pay", 1, count("below zero", substring = true))
        rule.onNode(hasText("1\u00A0000.00 zł") and isButton).performClick()
        press("⅓")
        text("below zero: -533.33 zł").assertExists()
    }

    @Test
    fun untickingTheMainAccountPromotesTheNext() {
        show(SplitDraft(ShareRule.Equal, listOf(SplitPerson(2), SplitPerson(3))))
        tick("Parents")
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Equal, listOf(SplitPerson(3)))), result) }
    }

    @Test
    fun whatTheMainAccountPaidGoesToTheNext() {
        show(quarter)
        tick("Parents")
        assertEquals("on its pill and in the footer", 2, count("4\u00A0000.00 zł"))
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Equal, emptyList())), result) }
    }

    @Test
    fun anAccountInTheBillsCurrencyTakesOver() {
        val revolut = PickableAccount(account(4, "Revolut", eur), false)
        val typed = SplitPerson(3, ShareRule.exact("500", bill))
        show(SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, ShareRule.Fraction(4)), typed)), listOf(revolut, cash))
        tick("Parents")
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(3, SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, ShareRule.Fraction(4))))), result) }
    }

    @Test
    fun oneForeignAccountPaysWhatIsShown() {
        show(quarter, listOf(PickableAccount(account(2, "Revolut", eur), false)))
        tick("Parents")
        rule.onNodeWithText("1\u00A0000.00 € will be taken", substring = true).assertExists()
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Equal, emptyList()), Money(100_000, eur)), result) }
    }

    @Test
    fun theBillKeepsItsCurrencyWithSeveralAccounts() {
        val revolut = PickableAccount(account(2, "Revolut", eur), false)
        val second = PickableAccount(account(4, "Second euro", eur), false)
        show(quarter, listOf(revolut, second))
        tick("Parents")
        // Two accounts in euros can't pay a bill in złoty without one that has it, so Parents are back.
        tick("Second euro")
        done.performClick()
        rule.runOnIdle { assertEquals(1L to listOf(2L, 4L), result!!.let { it.mainId to it.parts.people.map { p -> p.accountId } }) }
    }

    @Test
    fun somebodyAlwaysPays() {
        show()
        tick("Parents")
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(1, SplitDraft(ShareRule.Equal, emptyList())), result) }
        tick("My card")
        tick("Parents")
        tick("My card")
        assertEquals("Parents pay again", 2, count("4\u00A0000.00 zł"))
    }

    @Test
    fun oneAccountLeftPaysEverything() {
        show(quarter)
        tick("My card")
        done.performClick()
        rule.runOnIdle { assertEquals(PaymentDraft(1, SplitDraft(ShareRule.Equal, emptyList())), result) }
    }

    @Test
    fun nobodyNewCanBeAdded() {
        show()
        val field = rule.onNode(hasSetTextAction())
        field.performTextInput("Igor")
        rule.onNodeWithText("Nothing found").assertExists()
        rule.onNodeWithText("Add “", substring = true).assertDoesNotExist()
        text("Me").assertDoesNotExist()
    }

    @Test
    fun theMainAccountIsFoundToo() {
        show()
        rule.onNode(hasSetTextAction()).performTextInput("Par")
        rule.onNodeWithText("Parents").assertExists()
        rule.onNodeWithText("Cash").assertDoesNotExist()
        rule.onNodeWithText("Nothing found").assertDoesNotExist()
    }

    @Test
    fun partsAboveTheBillBlockDone() {
        show(SplitDraft(ShareRule.Equal, listOf(SplitPerson(2, ShareRule.exact("4500", bill)))))
        text("The parts exceed the amount by 500.00 zł").assertExists()
        done.assertIsNotEnabled()
    }

    @Test
    fun aForeignAccountShowsWhatIsTaken() {
        show(quarter, listOf(PickableAccount(account(2, "Revolut", eur), false)))
        rule.onNodeWithText("250.00 € will be taken, rate 0.25", substring = true).assertExists()
        rule.onNode(hasText("1\u00A0000.00 zł") and isButton).performClick()
        text("Taken in its currency").assertExists()
        done.assertIsEnabled()
    }

    @Test
    fun withoutARateTheAmountIsTyped() {
        show(quarter, listOf(PickableAccount(account(2, "Dollars", CurrencyRegistry.get("USD")), false)))
        rule.onNodeWithText("Enter the amount for the account").assertExists()
        done.assertIsNotEnabled()
    }
}
