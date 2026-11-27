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
}
