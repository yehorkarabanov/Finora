package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.tag.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tags and accounts of the statistics where they are widgets. */
class StatisticsWidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val pln = CurrencyRegistry.get("PLN")
    private val opened = mutableListOf<Long>()
    private var picked by mutableStateOf(emptySet<Long>())
    private var choosing by mutableStateOf(false)

    private fun cell(minor: Long, count: Int) = Cell(Estimate(minor, pln, EstimateBasis.NATIVE), count, emptySet(), false, null)

    private fun showTags(vararg names: String) = rule.setContent {
        val tags = names.mapIndexed { i, name -> Tag(i + 1L, name, null, 0L) }
        val rows = rankTags(tags, tags.associate { it.id to cell(100_000 / it.id, 3) })
        PreviewTheme(dark = false, StyleId.NOTHING) {
            Column(Modifier.requiredWidth(320.dp).verticalScroll(rememberScrollState())) {
                TagRankingContent(
                    rows, picked, Measure.EXPENSE, true, "Tags in May", {}, "Tags in\nMay",
                    onOpen = { opened += it }, onPicked = { picked = it }, onCombine = {}, choosing = choosing, onChoosing = { choosing = it },
                )
            }
        }
    }

    private fun showAccounts(fontScale: Float, vararg rows: AccountPeriodView) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                LazyColumn(Modifier.requiredWidth(320.dp)) { accountItems(rows.toList(), AccountLayout(), inWidgets = true, onOpen = { opened += it }) }
            }
        }
    }

    private fun account(id: Long, name: String, income: Long, expense: Long, status: AccountStatus = AccountStatus.ACTIVE, net: Long = income - expense) =
        AccountPeriodView(
            Account(id, name, pln, AccountType.BANK, null, null, null, status, 0),
            AccountPeriodRow(id, Money(income, pln), Money(expense, pln), Money(net, pln)),
        )

    private fun layoutOf(text: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
        rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it)
    }.single()

    /** On one line, with room for all of it. */
    private fun assertWhole(text: String) = layoutOf(text).let {
        assertEquals(text, 1, it.lineCount)
        assertFalse(text, it.isLineEllipsized(0))
        assertTrue("$text is ${it.multiParagraph.maxIntrinsicWidth} wide in ${it.size}", it.multiParagraph.maxIntrinsicWidth <= it.size.width + 1)
    }

    @Test
    fun theTopTagOpensLikeTheOthers() {
        showTags("trip", "work", "gifts")
        rule.onNode(hasText("Top tag: trip")).performClick()
        rule.onNode(hasText("gifts")).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(1L, 3L), opened) }
    }

    @Test
    fun chooseBeginsWithNothingPickedAndCancelEndsIt() {
        showTags("trip", "work", "gifts")
        rule.onNodeWithText("Choose").performClick()
        rule.onNode(hasText("trip")).performClick()
        rule.onNode(hasText("gifts")).performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(setOf(1L, 3L), picked)
            assertEquals(emptyList<Long>(), opened)
        }
        rule.onNodeWithText("Cancel").performScrollTo().performClick()
        rule.onNodeWithText("Choose").performScrollTo().assertExists()
        rule.runOnIdle { assertEquals(emptySet<Long>(), picked) }
    }

    @Test
    fun aLongPressOnTheTopTagPicksIt() {
        showTags("trip", "work")
        rule.onNode(hasText("Top tag: trip")).performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(setOf(1L), picked) }
    }

    @Test
    fun oneTagHasNothingToChooseFrom() {
        showTags("trip")
        rule.onNodeWithText("Choose").assertDoesNotExist()
    }

    @Test
    fun theSecondLineOfAnAccountIsWhole() {
        showAccounts(1f, account(1, "Main card", 12_345_600, 9_876_500), account(2, "Wallet", 0, 0, net = 5_000), account(3, "Old", 0, 0, AccountStatus.ARCHIVED))
        listOf("+123\u00A0456 · −98\u00A0765", "Only transfers", "Archived · No activity").forEach { line ->
            assertWhole(line)
        }
        rule.onNode(hasText("Old")).performClick()
        rule.runOnIdle { assertEquals(listOf(3L), opened) }
    }

    @Test
    fun theSecondLineOfAnAccountIsWholeWithLargeText() {
        showAccounts(2f, account(1, "Main card", 420_000, 161_000))
        assertWhole("+4\u00A0200 · −1\u00A0610")
    }
}
