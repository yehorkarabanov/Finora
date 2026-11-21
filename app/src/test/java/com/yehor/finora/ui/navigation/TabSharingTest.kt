package com.yehor.finora.ui.navigation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TabSharingTest {

    @Test
    fun upstreamSurvivesFiftyNineSecondsHidden() = runTest {
        var starts = 0
        val shared = flow {
            starts++
            emit(1)
            kotlinx.coroutines.awaitCancellation()
        }.stateIn(backgroundScope, TabSharing, 0)

        val first = launch { shared.collect { } }
        runCurrent()
        assertEquals(1, starts)
        first.cancel()
        advanceTimeBy(59_000)
        val second = launch { shared.collect { } }
        runCurrent()
        assertEquals(1, starts)

        second.cancel()
        advanceTimeBy(61_000)
        val third = launch { shared.collect { } }
        runCurrent()
        assertEquals(2, starts)
        third.cancel()
    }
}
