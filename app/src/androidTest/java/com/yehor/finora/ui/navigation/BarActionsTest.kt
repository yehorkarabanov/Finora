package com.yehor.finora.ui.navigation

import java.time.LocalDate
import com.yehor.finora.ui.common.TransactionLine
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.navigation.watchesFingers
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.operations.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The middle of the row over the card with the kinds: 4 + 100 + 4 + 28, in dp over the tabs. */
private const val OVER_CARD = 136f

/** Holding a tab, on the bar as the shell sets it up. */
class BarActionsTest {
    @get:Rule
    val rule = createComposeRule()

    private val navigator = FinoraNavigator(Tab.entries.associateWith { NavBackStack<NavKey>(it.root) })
    private lateinit var bar: BarState

    private fun show(style: StyleId = StyleId.NOTHING, canTransfer: Boolean = true, repeat: RepeatOffer? = null, today: LocalDate = LocalDate.of(2027, 1, 1)) = rule.setContent {
        PreviewTheme(dark = false, style) {
            bar = rememberBarState()
            Box(Modifier.requiredSize(360.dp, 640.dp).watchesFingers(bar).testTag("page")) {
                FinoraNavBar(
                    navBarItems(tabActions(navigator, canTransfer, repeat, today)), navigator.currentTab.ordinal,
                    onSelect = { navigator.selectTab(Tab.entries[it]) },
                    onLongSelect = { navigator.quickAction(Tab.entries[it]) },
                    modifier = Modifier.align(Alignment.BottomCenter), state = bar,
                )
            }
        }
    }

    private fun tab(tab: Tab) = rule.onNode(hasContentDescription(InstrumentationRegistry.getInstrumentation().targetContext.getString(tab.label)) and isSelectable())

    /** Holds the tab under it; the rows of the menu are 32, 92 and 152dp over it. */
    private fun TouchInjectionScope.hold() {
        down(Offset(centerX, 24.dp.toPx()))
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        move()
    }

    private fun TouchInjectionScope.slideUp(by: Float) = moveTo(Offset(centerX, -by.dp.toPx()))

    private val nowhere = Tab.DASHBOARD.root

    @Test
    fun slidingToAnActionOpensItsForm() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(32f) }
        rule.runOnIdle {
            assertEquals("nothing before it is let go", nowhere, navigator.currentRoute)
            assertNotNull(bar.hold.tab)
        }
        tab(Tab.DASHBOARD).performTouchInput { up() }
        rule.runOnIdle {
            assertEquals(TransactionNew(EditorMode.EXPENSE), navigator.currentRoute)
            assertEquals(Tab.DASHBOARD, navigator.currentTab)
            assertNull(bar.hold.tab)
        }
    }

    @Test
    fun theFurtherOnesAreIncomeAndTransfer() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(92f); up() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.INCOME), navigator.currentRoute) }
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(152f); up() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.TRANSFER), navigator.currentRoute) }
    }

    @Test
    fun lettingGoElsewhereDoesNothing() {
        show()
        val endings = listOf<TouchInjectionScope.() -> Unit>(
            { up() },
            { slideUp(32f); slideUp(400f); up() },
            { slideUp(32f); cancel() },
            { slideUp(32f); down(1, Offset(centerX + 5, 10f)); up(1); up(0) },
        )
        endings.forEachIndexed { index, end ->
            tab(Tab.DASHBOARD).performTouchInput { hold(); end() }
            rule.runOnIdle {
                assertEquals("$index", nowhere, navigator.currentRoute)
                assertEquals("$index", Tab.DASHBOARD, navigator.currentTab)
                assertNull("$index", bar.hold.tab)
            }
        }
    }

    @Test
    fun whereTheFingerIsSidewaysDoesNotMatter() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); moveTo(Offset(centerX + 200.dp.toPx(), -32.dp.toPx())); up() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.EXPENSE), navigator.currentRoute) }
    }

    @Test
    fun backOnTheTabsOrOverTheTopNothingRuns() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(32f); slideUp(-28f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(400f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }

    /** A finger on the page is on nothing of the held tab. */
    @Test
    fun aSecondFingerAnywhereClosesTheMenu() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(32f) }
        rule.onNodeWithTag("page").performTouchInput { down(1, Offset(10f, 10f)) }
        rule.runOnIdle { assertNull(bar.hold.tab) }
        rule.onNodeWithTag("page").performTouchInput { up(1) }
        tab(Tab.DASHBOARD).performTouchInput { up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }

    @Test
    fun twoHeldTabsRunNothing() {
        show()
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(32f) }
        tab(Tab.ACCOUNTS).performTouchInput { down(1, center); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100); move() }
        rule.runOnIdle { assertNull("no second menu", bar.hold.tab) }
        tab(Tab.ACCOUNTS).performTouchInput { up(1) }
        tab(Tab.DASHBOARD).performTouchInput { up() }
        rule.runOnIdle {
            assertEquals(nowhere, navigator.currentRoute)
            assertEquals(Tab.DASHBOARD, navigator.currentTab)
        }
    }

    @Test
    fun aShortTapOpensTheTab() {
        show()
        tab(Tab.TRANSACTIONS).performClick()
        rule.runOnIdle { assertEquals(Tab.TRANSACTIONS.root, navigator.currentRoute) }
    }

    @Test
    fun holdingAnyTabRaisesItsActions() {
        show()
        val expected = mapOf(
            Tab.DASHBOARD to listOf("Expense", "Income", "Transfer", "Recurring"),
            // Nothing to repeat: a screen reader is not offered what cannot be done.
            Tab.TRANSACTIONS to listOf("Expense", "Income", "Transfer", "Recurring", "Search"),
            Tab.ACCOUNTS to listOf("New account", "Transfer", "New event"),
            Tab.STATISTICS to listOf("This month, January\u00A02027", "Last month, December\u00A02026", "Choose period"),
        )
        expected.forEach { (of, names) -> assertEquals(of.name, names, tab(of).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }) }
    }

    @Test
    fun theLastOperationIsRepeated() {
        val source = RepeatSource(7, OperationType.EXPENSE)
        show(repeat = RepeatOffer(source, TransactionLine("Groceries", "-12.00 · Cash")))
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(OVER_CARD + 60f); up() }
        rule.runOnIdle { assertEquals(repeatLastRoute(source), navigator.currentRoute) }
    }

    /** A screen reader does not see the second line of a row. */
    @Test
    fun talkBackSaysWhatWouldBeRepeated() {
        show(repeat = RepeatOffer(RepeatSource(7, OperationType.EXPENSE), TransactionLine("Groceries", "-12.00 · Cash")))
        val labels = tab(Tab.TRANSACTIONS).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Expense", "Income", "Transfer", "Recurring", "Search", "Repeat last, Groceries · -12.00 · Cash"), labels)
    }

    @Test
    fun nothingToRepeatIsDimmed() {
        show()
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(OVER_CARD + 60f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }

    @Test
    fun theMonthsAskTheStatistics() {
        show()
        tab(Tab.STATISTICS).performTouchInput { hold(); slideUp(92f); up() }
        rule.runOnIdle {
            assertEquals(Tab.STATISTICS.root, navigator.currentRoute)
            assertEquals(1, navigator.monthRequests.tryReceive().getOrNull())
        }
    }

    @Test
    fun talkBackHasThemAllAsActions() {
        show()
        val node = tab(Tab.DASHBOARD).fetchSemanticsNode()
        val actions = node.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Expense", "Income", "Transfer", "Recurring"), actions.map { it.label })
        rule.runOnIdle { actions[1].action() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.INCOME), navigator.currentRoute) }
    }

    @Test
    fun inFinoraHoldingOperationsOpensTheSearch() {
        show(StyleId.FINORA)
        tab(Tab.TRANSACTIONS).performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(Tab.TRANSACTIONS.root, navigator.currentRoute)
            assertNotNull(navigator.quickActionEvents(Tab.TRANSACTIONS).tryReceive().getOrNull())
        }
    }

    /** The card with the kinds is the nearest, and as wide as the tabs: over a tab is the kind with its number. */
    @Test
    fun theKindsOfAnOperationArePickedSideways() {
        show()
        val routes = listOf(TransactionNew(EditorMode.EXPENSE), TransactionNew(EditorMode.INCOME), TransactionNew(EditorMode.TRANSFER), RecurringNew)
        routes.forEachIndexed { index, route ->
            tab(Tab.TRANSACTIONS).performTouchInput { hold(); moveTo(Offset(centerX + width * (index - 1), -50.dp.toPx())); up() }
            rule.runOnIdle {
                assertEquals(route, navigator.currentRoute)
                navigator.goBack()
            }
        }
    }

    @Test
    fun theSearchIsOverTheCard() {
        show()
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(OVER_CARD); up() }
        rule.runOnIdle { assertNotNull(navigator.quickActionEvents(Tab.TRANSACTIONS).tryReceive().getOrNull()) }
    }

    @Test
    fun transferNeedsAnAccount() {
        show(canTransfer = false)
        tab(Tab.DASHBOARD).performTouchInput { hold(); slideUp(152f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }
}
