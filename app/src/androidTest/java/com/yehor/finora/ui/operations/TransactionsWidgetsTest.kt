package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.common.EmptySearchEffect
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionsWidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val usd = CurrencyRegistry.get("USD")
    private val card = Account(1, "Card", usd, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)
    private val listState = LazyListState()
    private var month by mutableStateOf<MonthSummary?>(null)
    private var searchOpen by mutableStateOf(false)
    private var unavailable = 0
    private var asked: LocalDate? = null
    private val opening = DayOpening()

    private fun monthOf(income: Long, expense: Long) =
        MonthSummary(YearMonth.of(2026, 12), listOf(CurrencySummary(usd, Money(income, usd), Money(expense, usd), 48)), null, usd)

    /** A long today, and yesterday. */
    private val rows = buildList {
        fun entry(id: Long) = TransactionListRow.Entry(
            TransactionItem(id, OperationType.EXPENSE, 0, "Entry $id", null, emptyList(), emptyList(), listOf(TransactionEntryView(card, Money(-100, usd))), 0, 0),
        )
        add(TransactionListRow.Header(DayGroup.Today))
        (1L..20L).forEach { add(entry(it)) }
        add(TransactionListRow.Header(DayGroup.Yesterday))
        (21L..40L).forEach { add(entry(it)) }
    }
    private val source = RowSource(rows.size, rows::getOrNull, rows::getOrNull, endReached = true)

    private fun show(state: TransactionsUiState = TransactionsUiState(), fontScale: Float = 1f) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                Box(Modifier.requiredWidth(320.dp).height(600.dp)) {
                    TransactionsContent(
                        state = state, source = source, isLoading = false, searchInput = "", listState = listState, searchFocus = FocusRequester(),
                        onSearchInput = {}, onFilterChange = {}, onClearFilters = {}, onOpenSort = {}, onOpenDate = {}, onOpenCategories = {},
                        onOpenTags = {}, onOpenSection = {}, onAdd = {}, onOpenTransaction = {}, onExportCsv = {},
                        onDay = { asked = it }, opening = opening, month = month, searchOpen = searchOpen, onToggleSearch = { searchOpen = !searchOpen }, onAmountUnavailable = { unavailable++ },
                    )
                }
            }
        }
    }

    @Test
    fun theDayStaysWhileItsEntriesScroll() {
        show()
        rule.onNodeWithContentDescription("Today", substring = true).assertIsDisplayed()
        // The totals, the day and ten entries.
        rule.runOnIdle { runBlocking { listState.scrollToItem(12) } }
        rule.onNodeWithContentDescription("Today", substring = true).assertIsDisplayed()
        rule.runOnIdle { runBlocking { listState.scrollToItem(33) } }
        rule.onNodeWithContentDescription("Yesterday", substring = true).assertIsDisplayed()
    }

    @Test
    fun theDateOfADayAsksForAnother() {
        show()
        rule.onNodeWithContentDescription("Today", substring = true).performClick()
        rule.runOnIdle { assertEquals(LocalDate.now(), asked) }
    }

    @Test
    fun theDaysOpenAndThenStandWhereTheyBelong() {
        rule.mainClock.autoAdvance = false
        opening.expect()
        opening.onRows(rows)
        show()
        rule.mainClock.advanceTimeByFrame()
        val row = rule.onNodeWithText("Entry 3", useUnmergedTree = true)
        val before = row.getUnclippedBoundsInRoot().top
        rule.runOnUiThread { assertTrue(opening.isRunning) }
        rule.runOnUiThread { opening.end() }
        rule.mainClock.advanceTimeByFrame()
        assertTrue("it came down", row.getUnclippedBoundsInRoot().top > before)
    }

    @Test
    fun aTouchEndsTheOpening() {
        rule.mainClock.autoAdvance = false
        opening.expect()
        opening.onRows(rows)
        show()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithContentDescription("Today", substring = true).performTouchInput { down(center) }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnUiThread { assertFalse(opening.isRunning) }
    }

    @Test
    fun totalsThatComeLaterAreSeen() {
        show()
        rule.onNodeWithText("December").assertDoesNotExist()
        rule.runOnIdle { month = monthOf(266_000, 142_000) }
        rule.onNodeWithText("December", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("48 transactions", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun theSearchIsAButtonUntilItIsOpened() {
        show()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        rule.onNodeWithContentDescription("Search transactions").performClick()
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Hide search").performClick()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun anEmptySearchClosesWithTheKeyboard() {
        var keyboard by mutableStateOf(false)
        var empty by mutableStateOf(true)
        var closed = 0
        rule.setContent { EmptySearchEffect(keyboard, empty) { closed++ } }
        rule.runOnIdle { assertEquals("before the keyboard has come", 0, closed) }
        rule.runOnIdle { keyboard = true }
        rule.runOnIdle { assertEquals(0, closed) }
        rule.runOnIdle { keyboard = false }
        rule.runOnIdle { assertEquals(1, closed) }
        // With a text in it the field stays, until the text is cleared.
        rule.runOnIdle { keyboard = true; empty = false }
        rule.waitForIdle()
        rule.runOnIdle { keyboard = false }
        rule.runOnIdle { assertEquals(1, closed) }
        rule.runOnIdle { empty = true }
        rule.runOnIdle { assertEquals(2, closed) }
    }

    @Test
    fun theDimmedAmountSaysWhyEachTime() {
        show()
        rule.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText("Date range"))).performScrollToNode(hasText("Amount"))
        repeat(2) { rule.onNodeWithText("Amount").performClick() }
        rule.runOnIdle { assertEquals(2, unavailable) }
    }

    @Test
    fun onlyExpensesAreSaidOnce() {
        month = monthOf(0, 142_000)
        show()
        rule.onNodeWithText("December", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Income", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun largeTextKeepsBothSums() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                PreviewTheme(dark = false, StyleId.NOTHING) {
                    Column(Modifier.requiredWidth(280.dp)) {
                        SummaryWidget(TransactionsUiState(filter = TransactionFilter()), monthOf(1_234_567_89, 9_876_543_21))
                    }
                }
            }
        }
        listOf("1\u00A0234\u00A0567.89", "9\u00A0876\u00A0543.21").forEach { sum ->
            val node = rule.onNodeWithText(sum, substring = true, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
            val layout = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            assertEquals(1, layout.lineCount)
            assertFalse(sum, layout.isLineEllipsized(0))
        }
    }
}
