package com.yehor.finora.ui.operations

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PullToSearchConnectionTest {
    private val state = PullToSearchState(64f)
    private var triggers = 0
    private val connection = state.connection { triggers++ }

    @Test
    fun fingerOverscrollThenFlingTriggers() = runBlocking {
        val result = connection.onPostScroll(Offset.Zero, Offset(0f, 70f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, result)
        assertEquals(Velocity.Zero, connection.onPreFling(Velocity.Zero))
        assertEquals(1, triggers)
        assertEquals(0f, state.pullPx, 0f)
    }

    @Test
    fun belowThresholdReleaseDoesNotTrigger() = runBlocking {
        connection.onPostScroll(Offset.Zero, Offset(0f, 30f), NestedScrollSource.UserInput)
        connection.onPreFling(Velocity.Zero)
        assertEquals(0, triggers)
    }

    @Test
    fun flingIntoTheTopIsIgnored() = runBlocking {
        connection.onPostScroll(Offset.Zero, Offset(0f, 300f), NestedScrollSource.SideEffect)
        connection.onPreFling(Velocity.Zero)
        assertEquals(0, triggers)
        assertEquals(0f, state.pullPx, 0f)
    }

    @Test
    fun preScrollNeverConsumes() {
        state.onOverscroll(80f, true)
        assertEquals(Offset.Zero, connection.onPreScroll(Offset(0f, -20f), NestedScrollSource.UserInput))
        assertEquals(80f, state.pullPx, 0f)
    }
}
