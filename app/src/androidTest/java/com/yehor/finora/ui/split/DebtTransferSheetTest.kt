package com.yehor.finora.ui.split

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What the sheet does with taps is in `SplitSheetStateTest`; the row that opens it is in `SplitShelfRowTest`. */
class DebtTransferSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val pln = CurrencyRegistry.get("PLN")
    private val vadym = debt(9, "Vadym")
    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private var result: Pair<SplitDraft?, List<NewDebt>>? = null

    private fun debt(id: Long, name: String) = Account(id, name, pln, AccountType.DEBT, "person", null, null, AccountStatus.ACTIVE, 0)
    private fun part(minor: Long) = DebtTransfer.part(Money(minor, pln))

    /** By default in the space that a 320×640 screen leaves inside a sheet. */
    private fun show(mine: Long, names: List<String> = listOf("Igor", "Anna"), ticked: Int = 0, fontScale: Float = 1f, prepare: SplitSheetState.() -> Unit = {}) {
        val people = names.mapIndexed { i, name -> debt(i + 1L, name) }
        val added = people.take(ticked).map { SplitPerson(it.id, part(mine)) }
        val state = SplitSheetState(Money(mine, pln), SplitDraft(ShareRule.Equal, added).takeIf { ticked > 0 }, people, BillMode.ADDED).apply(prepare)
        rule.setContent {
            PreviewTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(Modifier.requiredSize(280.dp, 552.dp).testTag("sheet")) {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                            DebtTransferSheetContent(state, vadym, AccountPickerData(), RateTable.EMPTY, { split, new -> result = split to new })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun press(vararg keys: String) = keys.forEach { rule.onNode(hasText(it) and isButton).performClick() }
    private val done get() = rule.onNodeWithText("Done")

    @Test
    fun withNothingOfMineTheAmountIsTypedAtOnce() {
        show(mine = 0)
        rule.onNodeWithText("Igor").performClick()
        press("7", "0")
        // The first one closes the keypad.
        done.performClick()
        text("Vadym in total").assertExists()
        text("0.00 zł").assertExists()
        done.performClick()
        rule.runOnIdle { assertEquals(SplitDraft(ShareRule.Equal, listOf(SplitPerson(1, part(7_000)))) to emptyList<NewDebt>(), result) }
    }

    @Test
    fun somebodyNewIsAddedWithTheirDebt() {
        show(mine = 10_000)
        rule.onNode(hasSetTextAction()).performTextInput("Max")
        rule.onNodeWithText("Max", substring = true, useUnmergedTree = false).assertExists()
        rule.onNode(hasText("Max", substring = true) and !hasSetTextAction()).performClick()
        text("200.00 zł").assertExists()
        done.performClick()
        rule.runOnIdle {
            val (split, new) = checkNotNull(result)
            assertEquals(listOf("Max"), new.map { it.name })
            assertEquals(listOf(SplitPerson(new.single().id, part(10_000))), split?.people)
        }
    }

    /** Whatever is open, the last person can be scrolled to and "Done" is whole. */
    private fun fits(fontScale: Float, editing: Boolean) {
        show(1_234_567, listOf("Igor", "Anna", "Max", "Denys", "Oleksandra"), ticked = 5, fontScale = fontScale) { if (editing) open(1) }
        if (editing) listOf("7", "0", "5").forEach { rule.onNode(hasText(it) and isButton).assertIsDisplayed() }
        rule.onNodeWithText("Oleksandra").performScrollTo().assertIsDisplayed()
        done.assertIsDisplayed()
        val sheet = rule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        val button = done.fetchSemanticsNode().boundsInRoot
        assertTrue("$button in $sheet", button.bottom <= sheet.bottom + 1 && button.height >= 47 * rule.density.density)
    }

    @Test fun smallScreen() = fits(1f, editing = false)
    @Test fun smallScreenLargeText() = fits(2f, editing = false)
    @Test fun smallScreenKeypad() = fits(1f, editing = true)
    @Test fun smallScreenKeypadLargeText() = fits(2f, editing = true)
}
