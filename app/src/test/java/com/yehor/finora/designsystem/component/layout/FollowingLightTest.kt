package com.yehor.finora.designsystem.component.layout

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The light under the finger comes on and always goes out again. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowingLightTest {

    @Test
    fun `it comes on and goes out`() = runTest {
        val light = FollowingLight(withFrames())
        light.comeOn(Offset(10f, 20f))
        advanceTimeBy(1_000)
        assertEquals(1f, light.strength, 0f)
        light.goOut()
        advanceUntilIdle()
        assertEquals(0f, light.strength, 0f)
    }

    /** On a busy phone the lift comes before the light has had its first frame. */
    @Test
    fun `a tap that is over before the first frame leaves no light`() = runTest {
        val light = FollowingLight(withFrames())
        light.comeOn(Offset(10f, 20f))
        light.goOut()
        advanceUntilIdle()
        assertEquals(0f, light.strength, 0f)
    }

    @Test
    fun `a light that was never on runs nothing`() = runTest {
        FollowingLight(withFrames()).goOut()
        advanceUntilIdle()
        assertTrue("$currentTime", currentTime == 0L)
    }

    /** Frames every 16 ms of the test's time. */
    private fun TestScope.withFrames(): CoroutineScope = this + object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            return onFrame(currentTime * 1_000_000)
        }
    }
}
