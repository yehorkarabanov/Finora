package com.yehor.finora.ui.operations

import com.yehor.finora.ui.common.AccountSelection
import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionsAccountFilterTest {
    @Test fun uncheckingOneFromAllGivesAnExplicitList() {
        val u = listOf(1L, 2L, 3L)
        val excluded = AccountSelection.toggle(2L, AccountSelection.fromFilterIds(emptySet(), u), u)
        assertEquals(setOf(1L, 3L), AccountSelection.toFilterIds(excluded, u))
    }

    @Test fun recheckingTheLastGivesTheEmptyFilter() {
        val u = listOf(1L, 2L, 3L)
        val excluded = AccountSelection.toggle(2L, AccountSelection.fromFilterIds(setOf(1L, 3L), u), u)
        assertEquals(emptySet<Long>(), AccountSelection.toFilterIds(excluded, u))
    }
}
