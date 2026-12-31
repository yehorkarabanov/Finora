package com.yehor.finora.ui.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.ui.operations.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinoraNavigatorTest {

    private val stacks: Map<Tab, NavBackStack<NavKey>> =
        Tab.entries.associateWith { NavBackStack<NavKey>(it.root) }

    private val navigator = FinoraNavigator(stacks)

    private fun stack(tab: Tab): List<NavKey> = stacks.getValue(tab).toList()

    @Test
    fun `navigate pushes onto current tab and preset keeps the tab`() {
        navigator.selectTab(Tab.TRANSACTIONS)
        val preset = TransactionsPreset.forAccount(1)

        navigator.navigate(preset)

        assertEquals(Tab.TRANSACTIONS, navigator.currentTab)
        assertEquals(listOf(TransactionsRoute, preset), stack(Tab.TRANSACTIONS))
        assertEquals(listOf<NavKey>(DashboardRoute), stack(Tab.DASHBOARD))
        assertEquals(listOf<NavKey>(AccountsRoute), stack(Tab.ACCOUNTS))
        assertEquals(preset, navigator.currentRoute)
    }

    @Test
    fun `more screen opened from home lives in home stack`() {
        navigator.navigate(Categories)

        assertEquals(listOf(DashboardRoute, Categories), stack(Tab.DASHBOARD))
    }

    @Test
    fun `goBack pops sub-screen`() {
        navigator.navigate(Categories)

        navigator.goBack()

        assertEquals(listOf<NavKey>(DashboardRoute), stack(Tab.DASHBOARD))
        assertEquals(Tab.DASHBOARD, navigator.currentTab)
    }

    @Test
    fun `goBack from non-home root selects Home and keeps that tab's stack`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))
        navigator.goBack()
        navigator.goBack()

        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertEquals(listOf<NavKey>(AccountsRoute), stack(Tab.ACCOUNTS))

        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))
        navigator.selectTab(Tab.DASHBOARD)
        assertEquals(listOf(AccountsRoute, AccountDetail(5)), stack(Tab.ACCOUNTS))
    }

    @Test
    fun `goBack at Home root changes nothing`() {
        navigator.goBack()

        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertEquals(listOf<NavKey>(DashboardRoute), stack(Tab.DASHBOARD))
    }

    @Test
    fun `accounts to account to home to accounts shows account`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))
        navigator.selectTab(Tab.DASHBOARD)
        navigator.selectTab(Tab.ACCOUNTS)

        assertEquals(AccountDetail(5), navigator.currentRoute)
    }

    @Test
    fun `accounts to account to home then back exits`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))
        navigator.selectTab(Tab.DASHBOARD)

        navigator.goBack()

        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertEquals(DashboardRoute, navigator.currentRoute)
        assertEquals(listOf(AccountsRoute, AccountDetail(5)), stack(Tab.ACCOUNTS))
    }

    @Test
    fun `selectTab on current tab calls reselect`() {
        navigator.selectTab(Tab.TRANSACTIONS)
        navigator.navigate(TransactionsPreset.forTag(2))
        navigator.navigate(TransactionEdit(9))

        navigator.selectTab(Tab.TRANSACTIONS)

        assertEquals(listOf<NavKey>(TransactionsRoute), stack(Tab.TRANSACTIONS))
        val events = navigator.reselectEvents(Tab.TRANSACTIONS)
        assertEquals(Unit, events.tryReceive().getOrNull())
        assertNull(events.tryReceive().getOrNull())
    }

    @Test
    fun `reselect event survives until collected`() {
        navigator.reselect(Tab.STATISTICS)

        // The channel is asked for only now, after the event was sent.
        assertEquals(Unit, navigator.reselectEvents(Tab.STATISTICS).tryReceive().getOrNull())
    }

    @Test
    fun `two reselects before collection yield one event`() {
        navigator.reselect(Tab.DASHBOARD)
        navigator.reselect(Tab.DASHBOARD)

        val events = navigator.reselectEvents(Tab.DASHBOARD)
        assertEquals(Unit, events.tryReceive().getOrNull())
        assertNull(events.tryReceive().getOrNull())
    }

    @Test
    fun `reselect events are per tab`() {
        navigator.reselect(Tab.STATISTICS)

        assertNull(navigator.reselectEvents(Tab.DASHBOARD).tryReceive().getOrNull())
    }

    @Test
    fun `replaceTop swaps the last key`() {
        navigator.selectTab(Tab.TRANSACTIONS)
        navigator.navigate(TransactionEdit(9))

        navigator.replaceTop(TransactionNew(duplicateOf = 9))

        assertEquals(listOf(TransactionsRoute, TransactionNew(duplicateOf = 9)), stack(Tab.TRANSACTIONS))
    }

    @Test
    fun `visibleEntries is home plus current tab`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))

        assertEquals(
            listOf(
                Tab.DASHBOARD to listOf<FinoraRoute>(DashboardRoute),
                Tab.ACCOUNTS to listOf(AccountsRoute, AccountDetail(5)),
            ),
            navigator.visibleEntries(),
        )
    }

    @Test
    fun `visibleEntries is only home when current is home`() {
        navigator.navigate(Settings)

        assertEquals(
            listOf(Tab.DASHBOARD to listOf(DashboardRoute, Settings)),
            navigator.visibleEntries(),
        )
    }

    @Test
    fun `swipeTab next moves right and records the slide`() {
        assertTrue(navigator.swipeTab(SwipeDirection.NEXT))

        assertEquals(Tab.TRANSACTIONS, navigator.currentTab)
        assertEquals(SwipeDirection.NEXT, navigator.tabSlide)
    }

    @Test
    fun `swipeTab previous moves left`() {
        navigator.selectTab(Tab.ACCOUNTS)

        assertTrue(navigator.swipeTab(SwipeDirection.PREVIOUS))

        assertEquals(Tab.TRANSACTIONS, navigator.currentTab)
        assertEquals(SwipeDirection.PREVIOUS, navigator.tabSlide)
    }

    @Test
    fun `swipeTab past the ends does nothing`() {
        assertFalse(navigator.swipeTab(SwipeDirection.PREVIOUS))
        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertNull(navigator.tabSlide)

        navigator.selectTab(Tab.STATISTICS)

        assertFalse(navigator.swipeTab(SwipeDirection.NEXT))
        assertEquals(Tab.STATISTICS, navigator.currentTab)
        assertNull(navigator.tabSlide)
    }

    @Test
    fun `swipeTab keeps the target tab's history`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(5))
        navigator.selectTab(Tab.TRANSACTIONS)

        navigator.swipeTab(SwipeDirection.NEXT)

        assertEquals(AccountDetail(5), navigator.currentRoute)
    }

    @Test
    fun `selectTab clears the tab slide`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.selectTab(Tab.ACCOUNTS)

        assertNull(navigator.tabSlide)
    }

    @Test
    fun `every swipe is a turn of its own, and so is a tab picked right after one`() {
        assertEquals(0, navigator.tabTurn)
        navigator.swipeTab(SwipeDirection.NEXT)
        navigator.swipeTab(SwipeDirection.PREVIOUS)
        assertEquals(2, navigator.tabTurn)

        navigator.swipeTab(SwipeDirection.NEXT)
        navigator.selectTab(Tab.DASHBOARD)
        assertEquals(4, navigator.tabTurn)

        navigator.selectTab(Tab.ACCOUNTS)
        assertEquals(4, navigator.tabTurn)
    }

    @Test
    fun `going back is the same turn`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.goBack()

        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertEquals(1, navigator.tabTurn)
    }

    @Test
    fun `navigate clears the tab slide`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.navigate(Categories)

        assertNull(navigator.tabSlide)
    }

    @Test
    fun `goBack clears the tab slide`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.goBack()

        assertNull(navigator.tabSlide)
    }

    @Test
    fun `replaceTop clears the tab slide`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.replaceTop(Categories)

        assertNull(navigator.tabSlide)
    }

    @Test
    fun `reselect clears the tab slide`() {
        navigator.swipeTab(SwipeDirection.NEXT)

        navigator.reselect(Tab.TRANSACTIONS)

        assertNull(navigator.tabSlide)
    }

    @Test
    fun `isAtTabRoot only on the root of the current tab`() {
        assertTrue(navigator.isAtTabRoot)

        navigator.navigate(Categories)
        assertFalse(navigator.isAtTabRoot)

        navigator.selectTab(Tab.TRANSACTIONS)
        navigator.navigate(TransactionsPreset.forAccount(1))
        assertFalse(navigator.isAtTabRoot)

        navigator.navigate(TransactionEdit(3))
        assertFalse(navigator.isAtTabRoot)
    }

    @Test
    fun `quickAction on accounts pops to root and opens the account form`() {
        navigator.selectTab(Tab.ACCOUNTS)
        navigator.navigate(AccountDetail(1))
        navigator.selectTab(Tab.DASHBOARD)

        navigator.quickAction(Tab.ACCOUNTS)

        assertEquals(Tab.ACCOUNTS, navigator.currentTab)
        assertEquals(listOf(AccountsRoute, AccountNew), stack(Tab.ACCOUNTS))
    }

    @Test
    fun `quickAction on dashboard opens the expense editor`() {
        navigator.quickAction(Tab.DASHBOARD)

        assertEquals(Tab.DASHBOARD, navigator.currentTab)
        assertEquals(listOf(DashboardRoute, TransactionNew(EditorMode.EXPENSE)), stack(Tab.DASHBOARD))
    }

    @Test
    fun `quickAction on transactions signals the screen`() {
        navigator.quickAction(Tab.TRANSACTIONS)

        assertEquals(Tab.TRANSACTIONS, navigator.currentTab)
        assertEquals(listOf(TransactionsRoute), stack(Tab.TRANSACTIONS))
        assertTrue(navigator.quickActionEvents(Tab.TRANSACTIONS).tryReceive().isSuccess)
    }

    @Test
    fun `quickAction on statistics signals the screen`() {
        navigator.quickAction(Tab.STATISTICS)

        assertEquals(Tab.STATISTICS, navigator.currentTab)
        assertEquals(listOf(StatisticsRoute), stack(Tab.STATISTICS))
        assertTrue(navigator.quickActionEvents(Tab.STATISTICS).tryReceive().isSuccess)
    }

    @Test
    fun `showMonth goes to the statistics root and asks for the month`() {
        navigator.selectTab(Tab.STATISTICS)
        navigator.navigate(AccountDetail(1))
        navigator.selectTab(Tab.ACCOUNTS)

        navigator.showMonth(1)

        assertEquals(Tab.STATISTICS, navigator.currentTab)
        assertTrue(navigator.isAtTabRoot)
        assertEquals(1, navigator.monthRequests.tryReceive().getOrNull())
    }

    @Test
    fun `quickActionOnCurrentTabDoesNotSendReselect`() {
        navigator.selectTab(Tab.TRANSACTIONS)
        navigator.navigate(TransactionsPreset.forAccount(1))

        navigator.quickAction(Tab.TRANSACTIONS)

        assertEquals(listOf(TransactionsRoute), stack(Tab.TRANSACTIONS))
        assertTrue(navigator.reselectEvents(Tab.TRANSACTIONS).tryReceive().isFailure)
        assertTrue(navigator.quickActionEvents(Tab.TRANSACTIONS).tryReceive().isSuccess)
    }

    @Test
    fun `opening another tab is a new visit`() {
        fun visitAfter(action: () -> Unit): Int { val before = navigator.tabVisit; action(); return navigator.tabVisit - before }

        assertEquals(1, visitAfter { navigator.selectTab(Tab.ACCOUNTS) })
        assertEquals("a screen inside the tab", 0, visitAfter { navigator.navigate(AccountDetail(5)) })
        assertEquals(0, visitAfter { navigator.goBack() })
        assertEquals("a re-tap", 0, visitAfter { navigator.selectTab(Tab.ACCOUNTS) })
        assertEquals("a long press on the current tab", 0, visitAfter { navigator.quickAction(Tab.ACCOUNTS) })
        navigator.goBack()
        assertEquals("a swipe", 1, visitAfter { navigator.swipeTab(SwipeDirection.NEXT) })
        assertEquals("back to Home", 1, visitAfter { navigator.goBack() })
        assertEquals("already at Home", 0, visitAfter { navigator.goBack() })
    }
}
