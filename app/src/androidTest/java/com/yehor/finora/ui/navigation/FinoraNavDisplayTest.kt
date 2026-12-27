package com.yehor.finora.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.withAnimations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [FinoraNavDisplay] with fake screens (no Hilt, no database). Each fake screen shows its key and a
 * `rememberSaveable` counter, and holds a [FakeViewModel] from its entry's store.
 */
@RunWith(AndroidJUnit4::class)
class FinoraNavDisplayTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var navigator: FinoraNavigator

    /** The view model of the screen shown last for each key, as a string. */
    private val viewModels = mutableMapOf<String, FakeViewModel>()

    /** How many re-tap events each tab root has received. */
    private val reselects = mutableMapOf<Tab, Int>()

    @Composable
    private fun Host() {
        val state = rememberNavigationState()
        navigator = state.navigator
        FinoraNavDisplay(navigator, ::fakeEntry)
    }

    private fun fakeEntry(route: FinoraRoute): NavEntry<FinoraRoute> = NavEntry(route) {
        val root = Tab.entries.firstOrNull { it.root == route }
        if (root != null) {
            LaunchedEffect(root) {
                for (event in navigator.reselectEvents(root)) reselects[root] = (reselects[root] ?: 0) + 1
            }
        }
        FakeScreen(route) { viewModels[route.toString()] = it }
    }

    private fun act(block: FinoraNavigator.() -> Unit) {
        rule.runOnIdle { navigator.block() }
        rule.waitForIdle()
    }

    private fun assertShowing(route: FinoraRoute, count: Int) {
        rule.onNodeWithTag(ROUTE_TAG).assertTextEquals(route.toString())
        rule.onNodeWithTag(COUNT_TAG).assertTextEquals(count.toString())
    }

    private fun tap(times: Int) = repeat(times) { rule.onNodeWithTag(COUNT_TAG).performClick() }

    @Test
    fun sameKeyTwiceInOneStack() {
        rule.setContent { Host() }
        act { navigate(TransactionEdit(1)) }
        tap(1)
        act { navigate(RecurringDetail(2)) }
        act { navigate(TransactionEdit(1)) }
        assertShowing(TransactionEdit(1), 0)
        tap(2)

        act { goBack() }
        assertShowing(RecurringDetail(2), 0)
        act { goBack() }
        assertShowing(TransactionEdit(1), 1)
    }

    @Test
    fun sameKeyInTwoStacks() {
        rule.setContent { Host() }
        act { navigate(AccountDetail(5)) }
        tap(1)
        act { selectTab(Tab.ACCOUNTS) }
        act { navigate(AccountDetail(5)) }
        tap(2)

        act { selectTab(Tab.DASHBOARD) }
        assertShowing(AccountDetail(5), 1)
        act { selectTab(Tab.ACCOUNTS) }
        assertShowing(AccountDetail(5), 2)
    }

    @Test
    fun hiddenTabRootKeepsRememberSaveableAcrossSwitchAndRotation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Host() }
        act { selectTab(Tab.ACCOUNTS) }
        tap(3)
        act { selectTab(Tab.TRANSACTIONS) }

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertShowing(TransactionsRoute, 0)
        act { selectTab(Tab.ACCOUNTS) }
        assertShowing(AccountsRoute, 3)
    }

    @Test
    fun hiddenTabViewModelSurvivesAndPoppedOneIsCleared() {
        rule.setContent { Host() }
        act { selectTab(Tab.ACCOUNTS) }
        act { navigate(AccountDetail(7)) }
        val detail = rule.runOnIdle { viewModels.getValue(AccountDetail(7).toString()) }

        act { selectTab(Tab.TRANSACTIONS) }
        assertFalse(detail.cleared)
        act { selectTab(Tab.ACCOUNTS) }
        assertShowing(AccountDetail(7), 0)
        assertSame(detail, rule.runOnIdle { viewModels.getValue(AccountDetail(7).toString()) })

        act { goBack() }
        assertShowing(AccountsRoute, 0)
        assertTrue(detail.cleared)
    }

    @Test
    fun reselectEventIsDeliveredOnceToARootThatReenters() {
        rule.setContent { Host() }
        act { selectTab(Tab.TRANSACTIONS) }
        act { navigate(TransactionEdit(1)) }

        // The re-tap pops to the root, which is not drawn yet; it gets the event when it comes back.
        act { selectTab(Tab.TRANSACTIONS) }
        assertShowing(TransactionsRoute, 0)
        assertEquals(1, reselects[Tab.TRANSACTIONS])

        act { selectTab(Tab.ACCOUNTS) }
        act { selectTab(Tab.TRANSACTIONS) }
        assertEquals(1, reselects[Tab.TRANSACTIONS])

        act { selectTab(Tab.TRANSACTIONS) }
        assertEquals(2, reselects[Tab.TRANSACTIONS])
    }

    /** The next tab must leave at once also while the slide before is still ending. */
    @Test
    fun aSwipeBackSlidesAtOnceWheneverItComes() = withAnimations(on = true) {
        rule.setContent { Host() }
        rule.mainClock.autoAdvance = false
        val width = rule.onRoot().fetchSemanticsNode().size.width
        for (after in listOf(100L, 250L, 400L, 550L, 1_000L)) {
            swipe(SwipeDirection.NEXT, thenWait = after)
            swipe(SwipeDirection.PREVIOUS, thenWait = 250)
            val left = rule.onNode(hasTestTag(ROUTE_TAG) and hasText(DashboardRoute.toString())).fetchSemanticsNode().positionInRoot.x
            assertTrue("$after ms after a swipe the way back had $left of $width px to go", left > -width / 4f)
            rule.mainClock.advanceTimeBy(1_500)
            assertShowing(DashboardRoute, 0)
        }
    }

    @Test
    fun aTabPickedRightAfterASwipeOpensAtOnce() = withAnimations(on = true) {
        rule.setContent { Host() }
        rule.mainClock.autoAdvance = false
        swipe(SwipeDirection.NEXT, thenWait = 450)
        rule.runOnUiThread { navigator.selectTab(Tab.DASHBOARD) }
        rule.mainClock.advanceTimeBy(400)
        assertShowing(DashboardRoute, 0)
        assertEquals(0f, rule.onNodeWithTag(ROUTE_TAG).fetchSemanticsNode().positionInRoot.x)
    }

    private fun swipe(direction: SwipeDirection, thenWait: Long) {
        rule.runOnUiThread { navigator.swipeTab(direction) }
        rule.mainClock.advanceTimeBy(thenWait)
    }

    private companion object {
        const val ROUTE_TAG = "route"
        const val COUNT_TAG = "count"
    }
}

class FakeViewModel : ViewModel() {
    var cleared = false
        private set

    override fun onCleared() {
        cleared = true
    }
}

@Composable
private fun FakeScreen(route: FinoraRoute, onViewModel: (FakeViewModel) -> Unit) {
    var count by rememberSaveable { mutableIntStateOf(0) }
    val viewModel = viewModel { FakeViewModel() }
    SideEffect { onViewModel(viewModel) }
    Column {
        Text(route.toString(), Modifier.testTag("route"))
        Text(count.toString(), Modifier.testTag("count").clickable { count++ })
    }
}
