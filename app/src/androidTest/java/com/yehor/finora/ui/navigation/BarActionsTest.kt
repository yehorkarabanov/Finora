package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.operations.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Holding a tab, on the bar as the shell sets it up. */
class BarActionsTest {
    @get:Rule
    val rule = createComposeRule()

    private val navigator = FinoraNavigator(Tab.entries.associateWith { NavBackStack<NavKey>(it.root) })
    private lateinit var bar: BarState

    private fun show(style: StyleId = StyleId.NOTHING, canTransfer: Boolean = true) = rule.setContent {
        PreviewTheme(dark = false, style) {
            bar = rememberBarState()
            Box(Modifier.requiredSize(360.dp, 640.dp)) {
                FinoraNavBar(
                    navBarItems(addActions(navigator, canTransfer)), navigator.currentTab.ordinal,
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
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(32f) }
        rule.runOnIdle {
            assertEquals("nothing before it is let go", nowhere, navigator.currentRoute)
            assertNotNull(bar.hold.tab)
        }
        tab(Tab.TRANSACTIONS).performTouchInput { up() }
        rule.runOnIdle {
            assertEquals(TransactionNew(EditorMode.EXPENSE), navigator.currentRoute)
            assertEquals(Tab.DASHBOARD, navigator.currentTab)
            assertNull(bar.hold.tab)
        }
    }

    @Test
    fun theFurtherOnesAreIncomeAndTransfer() {
        show()
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(92f); up() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.INCOME), navigator.currentRoute) }
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(152f); up() }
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
            tab(Tab.TRANSACTIONS).performTouchInput { hold(); end() }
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
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); moveTo(Offset(centerX + 200.dp.toPx(), -32.dp.toPx())); up() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.EXPENSE), navigator.currentRoute) }
    }

    @Test
    fun backOnTheTabsOrOverTheTopNothingRuns() {
        show()
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(32f); slideUp(-28f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(400f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }

    @Test
    fun aShortTapOpensTheTab() {
        show()
        tab(Tab.TRANSACTIONS).performClick()
        rule.runOnIdle { assertEquals(Tab.TRANSACTIONS.root, navigator.currentRoute) }
    }

    @Test
    fun holdingTheOtherTabsDoesWhatItDid() {
        show()
        tab(Tab.ACCOUNTS).performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(AccountNew, navigator.currentRoute) }
        tab(Tab.DASHBOARD).performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(TransactionNew(EditorMode.EXPENSE), navigator.currentRoute) }
        tab(Tab.STATISTICS).performTouchInput { longClick() }
        rule.runOnIdle { assertNotNull(navigator.quickActionEvents(Tab.STATISTICS).tryReceive().getOrNull()) }
    }

    @Test
    fun talkBackHasTheThreeAsActions() {
        show()
        val node = tab(Tab.TRANSACTIONS).fetchSemanticsNode()
        val actions = node.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Expense", "Income", "Transfer"), actions.map { it.label })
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

    @Test
    fun transferNeedsAnAccount() {
        show(canTransfer = false)
        tab(Tab.TRANSACTIONS).performTouchInput { hold(); slideUp(152f); up() }
        rule.runOnIdle { assertEquals(nowhere, navigator.currentRoute) }
    }
}
