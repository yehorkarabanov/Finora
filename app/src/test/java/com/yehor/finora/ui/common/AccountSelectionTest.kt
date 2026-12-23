package com.yehor.finora.ui.common

import androidx.compose.ui.state.ToggleableState
import com.yehor.finora.domain.operation.TransactionFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountSelectionTest {
    private val u = listOf(1L, 2L, 3L)

    @Test fun nothingExcludedGivesTheEmptyFilter() = assertEquals(emptySet<Long>(), AccountSelection.toFilterIds(emptySet(), u))
    @Test fun excludingOneGivesTheOthers() = assertEquals(setOf(1L, 3L), AccountSelection.toFilterIds(setOf(2L), u))
    @Test fun anAccountCreatedLaterIsIncluded() =
        assertEquals(setOf(1L, 3L, 4L), AccountSelection.toFilterIds(setOf(2L), u + 4L))
    @Test fun coveringEveryAccountMeansAll() = assertEquals(emptySet<Long>(), AccountSelection.normalize(setOf(1L, 2L, 3L), u))
    @Test
    fun noneIsKeptAndMatchesNoAccount() {
        assertEquals(AccountSelection.NONE, AccountSelection.normalize(AccountSelection.NONE, u))
        assertEquals(
            TransactionFilter.NO_ACCOUNT,
            AccountSelection.toFilterIds(AccountSelection.NONE, u)
        )
        assertEquals(false, AccountSelection.isIncluded(1L, AccountSelection.NONE))
    }
    @Test fun staleIdsAreDropped() = assertEquals(setOf(2L), AccountSelection.normalize(setOf(2L, 9L), u))
    @Test
    fun excludingTheLastIncludedGivesNone() =
        assertEquals(AccountSelection.NONE, AccountSelection.toggle(3L, setOf(1L, 2L), u))

    @Test
    fun includingOneFromNoneShowsOnlyIt() =
        assertEquals(setOf(1L, 3L), AccountSelection.toggle(2L, AccountSelection.NONE, u))
    @Test fun toggleIncludesAnExcludedAccount() = assertEquals(emptySet<Long>(), AccountSelection.toggle(2L, setOf(2L), u))
    @Test fun fromFilterIdsRoundTrips() {
        assertEquals(emptySet<Long>(), AccountSelection.fromFilterIds(emptySet(), u))
        assertEquals(setOf(2L), AccountSelection.fromFilterIds(setOf(1L, 3L), u))
        assertEquals(emptySet<Long>(), AccountSelection.fromFilterIds(setOf(1L, 2L, 3L), u))
        assertEquals(
            AccountSelection.NONE,
            AccountSelection.fromFilterIds(TransactionFilter.NO_ACCOUNT, u)
        )
    }
    @Test fun allStateFollowsExclusions() {
        assertEquals(ToggleableState.On, AccountSelection.allState(emptySet(), u))
        assertEquals(ToggleableState.Indeterminate, AccountSelection.allState(setOf(2L), u))
        assertEquals(ToggleableState.Off, AccountSelection.allState(AccountSelection.NONE, u))
    }

    // Settled debts share one row, here 3 and 4.
    private val all = listOf(1L, 2L, 3L, 4L)
    private val settled = listOf(3L, 4L)

    private fun groupState(excluded: Set<Long>) = AccountSelection.groupState(settled, excluded, all)

    @Test
    fun theSharedRowShowsAllSomeOrNone() {
        assertEquals(ToggleableState.On, groupState(emptySet()))
        assertEquals(ToggleableState.On, groupState(setOf(1)))
        assertEquals(ToggleableState.Indeterminate, groupState(setOf(3)))
        assertEquals(ToggleableState.Off, groupState(setOf(3, 4)))
        assertEquals(ToggleableState.Off, groupState(AccountSelection.NONE))
    }

    private fun toggleGroup(excluded: Set<Long>) = AccountSelection.toggleGroup(settled, excluded, all)

    @Test
    fun theSharedRowSwitchesAllOfThem() {
        assertEquals(setOf(3L, 4L), toggleGroup(emptySet()))
        assertEquals(setOf(1L, 3L, 4L), toggleGroup(setOf(1)))
        assertEquals("partly chosen becomes chosen", setOf(1L), toggleGroup(setOf(1, 3)))
        assertEquals(emptySet<Long>(), toggleGroup(setOf(3, 4)))
    }

    @Test
    fun theSharedRowFromAndToNoAccounts() {
        assertEquals("only they are shown", setOf(1L, 2L), toggleGroup(AccountSelection.NONE))
        assertEquals(AccountSelection.NONE, toggleGroup(setOf(1, 2)))
        assertEquals(emptySet<Long>(), AccountSelection.toggleGroup(settled, AccountSelection.NONE, settled))
    }

    @Test
    fun uncheckingOneAccountKeepsTheSettledOnesInTheFilter() =
        assertEquals(setOf(2L, 3L, 4L), AccountSelection.toFilterIds(setOf(1L), all))
}
