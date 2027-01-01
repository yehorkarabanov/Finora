package com.yehor.finora.ui.split

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SplitSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val bill = Money(18_000, pln)
    private val euros = Money(6_000, eur)
    // Of this year: a date of another one is written with its year.
    private val latest = RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote(BigDecimal("4.27"), LocalDate.of(LocalDate.now().year, 12, 23), 0)))

    private var result: Pair<SplitDraft?, List<NewDebt>>? = null
    private var dismissed = 0
    private var style = StyleId.FINORA

    private fun debt(id: Long, name: String) =
        PickableAccount(Account(id, name, pln, AccountType.DEBT, "person", null, null, AccountStatus.ACTIVE, 0), false)

    private val people = listOf(debt(1, "Denys"), debt(2, "Anna"), debt(3, "Max"))
    private val both = SplitDraft(ShareRule.Equal, listOf(SplitPerson(1), SplitPerson(2)))

    @Composable
    private fun Sheet(total: Money, initial: SplitDraft?, rates: RateTable, people: List<PickableAccount> = this.people) {
        PreviewTheme(dark = false, style = style) {
            SplitSheet(
                total, initial, people,
                AccountPickerData(AccountLayout(settledIds = setOf(3)), names = runBlocking { IcuNameMatcher(Dispatchers.Default).get() }),
                rates,
                onDone = { split, new -> result = split to new },
                onDismiss = { dismissed++ },
            )
        }
    }

    private fun show(total: Money = bill, initial: SplitDraft? = both, rates: RateTable = latest) = rule.setContent { Sheet(total, initial, rates) }

    private fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun count(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun press(vararg keys: String) = keys.forEach { rule.onNode(hasText(it) and isButton).performClick() }

    /** Not by its place: the keyboard that has just opened may still be moving the sheet, and the tap would hit another row. */
    private fun choose(row: String) = rule.onNodeWithText(row).performSemanticsAction(SemanticsActions.OnClick)

    private val isButton = SemanticsMatcher("button") { it.config.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.Button }

    private fun openShareOf(name: String, amount: String) =
        rule.onNode(hasText(amount) and isButton and hasRow(name)).performClick()

    /** The amount pill that belongs to [name]'s row. */
    private fun hasRow(name: String) = SemanticsMatcher("in the row of $name") { node ->
        generateSequence(node) { it.parent }.any { parent -> parent.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true }
    }

    private val done get() = rule.onNodeWithText("Done")

    @Test
    fun startsWithMeAndSplitsEqually() {
        show(initial = null)
        text("Split 180 zł").assertExists()
        assertEquals(2, count("180.00 zł"))
        rule.onNodeWithText("Max").assertExists()
        rule.onNodeWithText("Denys").performClick()
        rule.onNodeWithText("Anna").performClick()
        assertEquals(4, count("60.00 zł"))
        assertEquals(3, count("equally"))
        done.performClick()
        rule.runOnIdle { assertEquals(both to emptyList<NewDebt>(), result) }
    }

    @Test
    fun nobodyElseMeansNoSplit() {
        show()
        rule.onNodeWithText("Denys").performClick()
        rule.onNodeWithText("Anna").performClick()
        done.performClick()
        rule.runOnIdle { assertEquals(null to emptyList<NewDebt>(), result) }
    }

    @Test
    fun findsAndAddsPeople() {
        show(initial = null)
        val field = rule.onNode(hasSetTextAction())
        field.performTextInput("Денис")
        rule.onNodeWithText("Anna").assertDoesNotExist()
        rule.onNodeWithText("Add “Денис”").assertExists()
        choose("Denys")
        rule.onNodeWithText("Anna").assertExists()
        assertEquals(3, count("90.00 zł"))
        field.performTextInput("Igor")
        choose("Add “Igor”")
        done.performClick()
        rule.runOnIdle {
            val (split, new) = result!!
            assertEquals("Igor", new.single().name)
            assertEquals(pln, new.single().currency)
            assertEquals(listOf(1L, new.single().id), split!!.people.map { it.accountId })
        }
    }

    @Test
    fun keypadSetsAShare() {
        show()
        openShareOf("Denys", "60.00 zł")
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        text("My share").assertDoesNotExist()
        text("Denys's share").assertExists()
        press("½")
        assertEquals(2, count("45.00 zł"))
        press("8", "0")
        assertEquals(2, count("50.00 zł"))
        text("exact amount").assertExists()
        press("Equal")
        assertEquals(3, count("equally"))
        rule.onNodeWithText("%").performClick()
        press("2", "5")
        text("25%").assertExists()
        // Done closes the keypad first, then the sheet.
        done.performClick()
        rule.runOnIdle { assertEquals(null, result) }
        text("My share").assertExists()
        done.performClick()
        rule.runOnIdle { assertEquals(ShareRule.percent("25"), result!!.first!!.people.first().rule) }
    }

    /** The line of dots over the bill must not take the room of the row that the keypad is about. */
    @Test
    fun theEditedRowIsWholeInBothLooks() {
        style = StyleId.NOTHING
        show()
        openShareOf("Anna", "60.00 zł")
        rule.waitForIdle()
        val row = rule.onNodeWithText("Anna").fetchSemanticsNode()
        assertEquals("all of it is seen", row.size.height.toFloat(), row.boundsInRoot.height, 1f)
    }

    @Test
    fun calculatorWorksInAShare() {
        show()
        openShareOf("Denys", "60.00 zł")
        rule.onNodeWithContentDescription("Calculator").performClick()
        rule.onNodeWithContentDescription("Clear").performClick()
        press("3", "5")
        rule.onNodeWithContentDescription("Plus").performClick()
        press("1", "2")
        rule.onNodeWithContentDescription("Plus").performClick()
        press("8")
        rule.onNodeWithContentDescription("Equals").performClick()
        done.performClick()
        done.performClick()
        rule.runOnIdle { assertEquals(ShareRule.exact("55", bill), result!!.first!!.people.first().rule) }
    }

    @Test
    fun divisionByZeroPutsTheShareBack() {
        show()
        openShareOf("Denys", "60.00 zł")
        rule.onNodeWithContentDescription("Calculator").performClick()
        rule.onNodeWithContentDescription("Divide").performClick()
        press("0")
        done.assertIsNotEnabled()
        rule.onNodeWithContentDescription("Close calculator").performClick()
        done.assertIsEnabled()
        assertEquals(3, count("equally"))
    }

    @Test
    fun aTapBetweenTheDigitsPlacesTheCaret() {
        show(initial = both.copy(people = listOf(SplitPerson(1, ShareRule.exact("86.5", bill)), SplitPerson(2))))
        openShareOf("Denys", "86.50 zł")
        val big = rule.onNode(hasText("86.5 zł"), useUnmergedTree = true)
        val layout = mutableListOf<TextLayoutResult>().also { big.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        val at = layout.getCursorRect(2)
        big.performTouchInput { click(Offset(at.left, at.center.y)) }
        rule.onNodeWithContentDescription("Delete last digit").performClick()
        press("5")
        text("85.5 zł").assertExists()
        text("85.50 zł").assertExists()
    }

    @Test
    fun backClosesTheKeypadThenTheSheet() {
        show()
        openShareOf("Denys", "60.00 zł")
        rule.onNodeWithContentDescription("Calculator").performClick()
        val back = { InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); rule.waitForIdle() }
        back()
        rule.onNodeWithContentDescription("Calculator").assertExists()
        back()
        text("My share").assertExists()
        assertEquals(0, dismissed)
        back()
        rule.waitUntil(5_000) { dismissed == 1 }
        assertEquals(null, result)
    }

    @Test
    fun sharesOverTheTotal() {
        show(initial = SplitDraft(ShareRule.Equal, listOf(SplitPerson(1, ShareRule.exact("80", bill)), SplitPerson(2, ShareRule.exact("120", bill)))))
        text("Shares exceed the total by 20.00 zł").assertExists()
        done.assertIsNotEnabled()
        rule.onNodeWithText("Anna").performClick()
        done.assertIsEnabled()
    }

    @Test
    fun aTypedShareAfterTheTotalChanged() {
        show(total = Money(21_000, pln), initial = SplitDraft(ShareRule.Equal, listOf(SplitPerson(1, ShareRule.exact("80", bill)), SplitPerson(2))))
        text("not recalculated").assertExists()
        assertEquals(3, count("65.00 zł"))
    }

    @Test
    fun anotherCurrency() {
        show(total = euros)
        assertEquals(2, count("85.40 zł will be recorded, rate 4.27 from 23 Dec"))
        openShareOf("Denys", "20.00 €")
        rule.onNodeWithText("Recorded as debt").performClick()
        rule.onNodeWithText("At the rate: 85.40 zł").assertExists()
        press("8", "6")
        text("86.00 zł will be recorded").assertExists()
        rule.onNodeWithText("At the rate: 85.40 zł").performClick()
        assertEquals(2, count("85.40 zł will be recorded, rate 4.27 from 23 Dec"))
        press("8", "6")
        done.performClick()
        done.performClick()
        rule.runOnIdle { assertEquals(Recorded.Typed(Money(8_600, pln), Money(2_000, eur)), result!!.first!!.people.first().recorded) }
    }

    @Test
    fun withoutARateTheAmountIsRequired() {
        show(total = euros, initial = both.copy(people = both.people.take(1)), rates = RateTable.EMPTY)
        text("Enter the amount for the debt").assertExists()
        done.assertIsNotEnabled()
        openShareOf("Denys", "30.00 €")
        rule.onNodeWithText("Recorded as debt").performClick()
        rule.onNodeWithText("At the rate", substring = true).assertDoesNotExist()
        press("9", "9")
        done.assertIsEnabled()
    }

    @Test
    fun survivesRotation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Sheet(bill, both, latest) }
        rule.onNodeWithText("Max").performClick()
        openShareOf("Denys", "45.00 zł")
        press("8", "0")
        restoration.emulateSavedInstanceStateRestore()
        text("Denys's share").assertExists()
        text("80 zł").assertExists()
        press("5")
        done.performClick()
        // 805 of 180 is far too much, so the typed text was really continued.
        text("Shares exceed the total by 625.00 zł").assertExists()
    }

    private fun small(fontScale: Float, total: Money, startEditing: Long? = 1) {
        val five = (1L..5L).map { debt(it, listOf("Denys", "Anna", "Max", "Igor", "Vadym")[it.toInt() - 1]) }
        val state = SplitSheetState(total, SplitDraft(ShareRule.Equal, five.map { SplitPerson(it.account.id) }), five.map { it.account })
        if (startEditing != null) state.open(startEditing)
        rule.setContent {
            PreviewTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    // What a 320×640 screen leaves inside the sheet: handle, status bar and side padding taken off.
                    Box(Modifier.requiredSize(280.dp, 552.dp).testTag("sheet")) {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                            SplitSheetContent(state, AccountPickerData(), latest, onDone = { _, _ -> })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        if (startEditing != null) {
            listOf("7", "0", "5").forEach { rule.onNode(hasText(it) and isButton).assertIsDisplayed() }
            rule.onNodeWithText("Vadym").performScrollTo().assertIsDisplayed()
        }
        done.assertIsDisplayed()
        val sheet = rule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        val button = done.fetchSemanticsNode().boundsInRoot
        assertTrue("$button in $sheet", button.bottom <= sheet.bottom + 1 && button.height >= 47 * rule.density.density)
    }

    @Test fun smallScreen() = small(1f, bill)
    @Test fun smallScreenLargeText() = small(2f, bill)
    @Test fun smallScreenOtherCurrency() = small(1f, euros)
    @Test fun smallScreenOtherCurrencyLargeText() = small(2f, euros)
    @Test fun smallScreenListLargeText() = small(2f, euros, startEditing = null)


    /** Who has a part of the bill has dots of their color over the list, at once, and none once they are taken out. */
    @Test
    fun theLineFollowsTheShares() {
        val anna = 0xFFDB2777
        val people = listOf(debt(1, "Denys"), debt(2, "Anna").let { it.copy(account = it.account.copy(color = anna)) })
        val state = SplitSheetState(bill, both, people.map { it.account })
        var ink = Color.Unspecified
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                ink = MaterialTheme.finance.accent(anna)
                Box(Modifier.background(Color.Black)) { SplitSheetContent(state, AccountPickerData(), latest, onDone = { _, _ -> }) }
            }
        }
        fun dots(): Int {
            // Over the list, where her row has the color too.
            val list = rule.onNodeWithText("Me").fetchSemanticsNode().boundsInRoot.top.toInt()
            val page = rule.onRoot().captureToImage().toPixelMap()
            return (0 until list).sumOf { y -> (0 until page.width).count { x -> page[x, y].near(ink) } }
        }
        assertTrue("she has dots", dots() > 20)
        rule.onNodeWithText("Anna").performClick()
        assertEquals(0, dots())
    }

    private fun Color.near(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) < 0.05f
}
