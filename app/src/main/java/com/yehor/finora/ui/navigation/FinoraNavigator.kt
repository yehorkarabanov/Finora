package com.yehor.finora.ui.navigation

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.ui.operations.EditorMode
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * One history per tab and the current tab; plain logic, no Compose UI.
 *
 * [stacks] hold [NavKey] because that is what `rememberNavBackStack` returns; every key put in is a
 * [FinoraRoute].
 *
 * [tabVisit] tells one visit of a tab from the next: it grows whenever another tab opens.
 *
 * [tabSlide] is the direction of the last [swipeTab], a transition hint only; any other navigation clears it.
 *
 * [tabTurn] tells one slide from the next: it grows with every [swipeTab], and when a tab is picked right after one.
 */
class FinoraNavigator(
    private val stacks: Map<Tab, NavBackStack<NavKey>>,
    private val currentTabState: MutableState<Tab>,
    private val tabVisitState: MutableIntState = mutableIntStateOf(0),
) {
    constructor(stacks: Map<Tab, NavBackStack<NavKey>>, initialTab: Tab = HOME) :
        this(stacks, mutableStateOf(initialTab))

    private val reselects = Tab.entries.associateWith { newReselectChannel() }
    private val quickActions = Tab.entries.associateWith { newReselectChannel() }

    private val tabSlideState: MutableState<SwipeDirection?> = mutableStateOf(null)
    private val tabTurnState: MutableIntState = mutableIntStateOf(0)

    var currentTab: Tab
        get() = currentTabState.value
        private set(value) {
            if (value != currentTabState.value) tabVisitState.intValue++
            currentTabState.value = value
        }

    /** The number of the current visit. Screens inside a tab, a re-tap and a rotation belong to the same visit. */
    val tabVisit: Int get() = tabVisitState.intValue

    val currentRoute: FinoraRoute get() = stacks.getValue(currentTab).last() as FinoraRoute

    /** True when the current tab shows its own root screen, with nothing pushed on top. */
    val isAtTabRoot: Boolean get() = currentRoute == currentTab.root

    /** Direction of the last [swipeTab], or `null` after any other navigation. */
    val tabSlide: SwipeDirection? get() = tabSlideState.value

    /** The number of the last slide between tabs. Going back never changes it: see [TabSceneStrategy]. */
    val tabTurn: Int get() = tabTurnState.intValue

    /** Moves one tab in [direction], keeping the target tab's history. Returns `false` and changes nothing at an end. */
    fun swipeTab(direction: SwipeDirection): Boolean {
        val target = currentTab.neighbour(direction) ?: return false
        currentTab = target
        tabTurnState.intValue++
        tabSlideState.value = direction
        return true
    }

    /** Pushes onto the current tab: sub-screens, presets and "More" screens alike. */
    fun navigate(route: FinoraRoute) {
        clearTabSlide()
        stacks.getValue(currentTab).add(route)
    }

    fun replaceTop(route: FinoraRoute) {
        clearTabSlide()
        val stack = stacks.getValue(currentTab)
        stack[stack.lastIndex] = route
    }

    /** Pops a sub-screen; at a non-Home root goes to Home (that history stays). At the Home root: nothing. */
    fun goBack() {
        clearTabSlide()
        val stack = stacks.getValue(currentTab)
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            currentTab != HOME -> currentTab = HOME
        }
    }

    fun selectTab(tab: Tab) {
        if (tabSlide != null && tab != currentTab) tabTurnState.intValue++
        clearTabSlide()
        if (tab == currentTab) reselect(tab) else currentTab = tab
    }

    /** Pops [tab] to its root, then tells the root to reset. The pop goes first: the event waits for the root. */
    fun reselect(tab: Tab) {
        clearTabSlide()
        popToRoot(tab)
        reselects.getValue(tab).trySend(Unit)
    }

    fun reselectEvents(tab: Tab): ReceiveChannel<Unit> = reselects.getValue(tab)

    /**
     * Long-press on a tab: switches to [tab], pops it to its root and runs its quick action. Unlike [reselect] it
     * sends no reselect event. Dashboard and Accounts open a form; the others signal their screen.
     */
    fun quickAction(tab: Tab) {
        clearTabSlide()
        currentTab = tab
        popToRoot(tab)
        when (tab) {
            Tab.DASHBOARD -> navigate(TransactionNew(EditorMode.EXPENSE))
            Tab.ACCOUNTS -> navigate(AccountNew)
            Tab.TRANSACTIONS, Tab.STATISTICS -> quickActions.getValue(tab).trySend(Unit)
        }
    }

    fun quickActionEvents(tab: Tab): ReceiveChannel<Unit> = quickActions.getValue(tab)

    private val months = Channel<Int>(Channel.CONFLATED)

    /** How many months back the statistics are asked to show. */
    val monthRequests: ReceiveChannel<Int> = months

    fun showMonth(monthsBack: Int) {
        clearTabSlide()
        currentTab = Tab.STATISTICS
        popToRoot(Tab.STATISTICS)
        months.trySend(monthsBack)
    }

    /** Home history plus the current tab's, when it is not Home. The rest is kept but not shown. */
    fun visibleEntries(): List<Pair<Tab, List<FinoraRoute>>> =
        listOf(HOME, currentTab).distinct().map { it to history(it) }

    /** The keys of [tab]'s history, root first. */
    fun history(tab: Tab): List<FinoraRoute> = stacks.getValue(tab).map { it as FinoraRoute }

    private fun popToRoot(tab: Tab) {
        val stack = stacks.getValue(tab)
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    private fun clearTabSlide() {
        tabSlideState.value = null
    }

    private companion object {
        val HOME = Tab.DASHBOARD
    }
}
