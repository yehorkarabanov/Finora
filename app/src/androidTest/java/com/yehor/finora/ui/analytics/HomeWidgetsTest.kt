package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.operation.TransactionFilter
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeWidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val done = mutableListOf<String>()
    private val opened = mutableListOf<TransactionFilter>()
    private lateinit var list: LazyListState

    private fun show(sample: HomeSample, width: Dp = 360.dp, height: Dp = 800.dp, fontScale: Float = 1f) = rule.setContent {
        list = rememberLazyListState()
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                Box(Modifier.requiredSize(width, height).testTag("home")) {
                    val (state, figures) = sampleHome(sample)
                    DashboardContent(
                        state = state,
                        actions = DashboardActions(
                            onAddTransaction = { done += "expense" }, onAddIncome = { done += "income" }, onAddTransfer = { done += "transfer" },
                            onAddAccount = { done += "account" }, onOpenTransactions = { opened += it }, onOpenTransaction = {}, onOpenSchedule = {}, onOpenRecurring = { done += "recurring" },
                            onRestore = { done += "restore" },
                        ),
                        chartFor = { MutableStateFlow(requireNotNull(state.chart)) },
                        onMode = {}, onShow = {}, onRange = { _, _ -> }, onAccountsChange = {},
                        listState = list,
                        figures = MutableStateFlow(figures),
                    )
                }
            }
        }
    }

    private fun words(text: String): SemanticsNodeInteraction = rule.onAllNodes(hasText(text) or hasContentDescription(text, substring = true)).onFirst()

    private fun scrollTo(text: String) {
        // The page itself: the squares and the chart scroll sideways inside of it.
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text) or hasContentDescription(text, substring = true))
    }

    @Test
    fun everythingOfTodaysHomeIsThere() {
        show(HomeSample.FULL)
        listOf("Days", "Total", "Spending by day", "Income", "Expense", "Transfer", "Recurring", "Days without spending", "Food", "Upcoming").forEach { scrollTo(it) }
    }

    @Test
    fun theFourActionsAreVisibleOnASmallPhone() {
        show(HomeSample.FULL)
        // The bar and its room take the last 88dp of the screen.
        val end = rule.onNodeWithTag("home").getUnclippedBoundsInRoot().bottom - 88.dp
        listOf("Transfer", "Recurring").forEach {
            val bottom = words(it).getUnclippedBoundsInRoot().bottom
            assertTrue("$it ends at $bottom, the bar begins at $end", bottom <= end)
        }
        words("Recurring").performClick()
        rule.runOnIdle { assertEquals(listOf("recurring"), done) }
    }

    @Test
    fun withoutAccountsThereAreTwoWaysToBegin() {
        show(HomeSample.NO_ACCOUNTS)
        rule.onNode(hasText("Total")).assertDoesNotExist()
        words("Add account").performClick()
        words("Restore from backup").performClick()
        rule.runOnIdle { assertEquals(listOf("account", "restore"), done) }
    }

    @Test
    fun noSpendingIsSaid() {
        show(HomeSample.EMPTY)
        words("No spending yet").assertExists()
    }

    @Test
    fun aMissingRateIsADash() {
        show(HomeSample.NO_RATE)
        words("—").assertExists()
        rule.onNode(hasText("No spending yet")).assertDoesNotExist()
    }

    @Test
    fun atTwoTimesItIsOneColumn() {
        show(HomeSample.FULL, height = 4000.dp, fontScale = 2f)
        val square = words("Spending by day").getUnclippedBoundsInRoot()
        val chart = words("On 10 Nov").getUnclippedBoundsInRoot()
        // One of the actions is called the same, and stands below the chart.
        listOf("Income", "Expense").forEach {
            val pill = words(it).getUnclippedBoundsInRoot()
            assertTrue("$it under the square and above the chart", pill.top >= square.bottom && pill.bottom <= chart.top)
            assertTrue("$it is ${pill.height} high", pill.height >= 40.dp)
        }
    }

    @Test
    fun theChangeIsReadAsWords() {
        show(HomeSample.FULL)
        scrollTo("Spending vs last month, 12% more")
    }

    @Test
    fun theCardsOpenTheirOperations() {
        show(HomeSample.FULL)
        listOf("Income", "Expense", "Spending by day", "Food").forEach { scrollTo(it); words(it).performClick() }
        rule.runOnIdle {
            val (income, expense) = OperationType.INCOME to OperationType.EXPENSE
            assertEquals(listOf(setOf(income), setOf(expense), setOf(expense), setOf(expense)), opened.map { it.types })
            assertEquals(listOf(emptySet(), emptySet(), emptySet(), setOf(1L)), opened.map { it.categoryIds })
            assertTrue("all of them of the period", opened.all { it.from != null && it.toExclusive != null })
        }
    }

    @Test
    fun aSwipedCategoryOpensItself() {
        show(HomeSample.FULL)
        scrollTo("Food")
        words("Food").performTouchInput { swipeLeft() }
        words("Housing").performClick()
        rule.runOnIdle { assertEquals(listOf(setOf(2L)), opened.map { it.categoryIds }) }
    }
}
