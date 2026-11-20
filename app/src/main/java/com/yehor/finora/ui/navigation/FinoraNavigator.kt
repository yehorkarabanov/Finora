package com.yehor.finora.ui.navigation

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * One history per tab and the current tab; plain logic, no Compose UI.
 *
 * [stacks] hold [NavKey] because that is what `rememberNavBackStack` returns; every key put in is a
 * [FinoraRoute].
 */
class FinoraNavigator(
    private val stacks: Map<Tab, NavBackStack<NavKey>>,
    private val currentTabState: MutableState<Tab>,
) {
    constructor(stacks: Map<Tab, NavBackStack<NavKey>>, initialTab: Tab = HOME) :
        this(stacks, mutableStateOf(initialTab))

    private val reselects = Tab.entries.associateWith { newReselectChannel() }

    var currentTab: Tab
        get() = currentTabState.value
        private set(value) {
            currentTabState.value = value
        }

    val currentRoute: FinoraRoute get() = stacks.getValue(currentTab).last() as FinoraRoute

    /** Pushes onto the current tab: sub-screens, presets and "More" screens alike. */
    fun navigate(route: FinoraRoute) {
        stacks.getValue(currentTab).add(route)
    }

    fun replaceTop(route: FinoraRoute) {
        val stack = stacks.getValue(currentTab)
        stack[stack.lastIndex] = route
    }

    /** Pops a sub-screen; at a non-Home root goes to Home (that history stays). At the Home root: nothing. */
    fun goBack() {
        val stack = stacks.getValue(currentTab)
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            currentTab != HOME -> currentTab = HOME
        }
    }

    fun selectTab(tab: Tab) {
        if (tab == currentTab) reselect(tab) else currentTab = tab
    }

    /** Pops [tab] to its root, then tells the root to reset. The pop goes first: the event waits for the root. */
    fun reselect(tab: Tab) {
        val stack = stacks.getValue(tab)
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        reselects.getValue(tab).trySend(Unit)
    }

    fun reselectEvents(tab: Tab): ReceiveChannel<Unit> = reselects.getValue(tab)

    /** Home history plus the current tab's, when it is not Home. The rest is kept but not shown. */
    fun visibleEntries(): List<Pair<Tab, List<FinoraRoute>>> =
        listOf(HOME, currentTab).distinct().map { it to history(it) }

    /** The keys of [tab]'s history, root first. */
    fun history(tab: Tab): List<FinoraRoute> = stacks.getValue(tab).map { it as FinoraRoute }

    private companion object {
        val HOME = Tab.DASHBOARD
    }
}
