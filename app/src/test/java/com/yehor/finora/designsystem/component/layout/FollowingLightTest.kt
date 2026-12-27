package com.yehor.finora.designsystem.component.layout

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dots under the finger come on and always go out again. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowingLightTest {

    private val dots = LitDots(step = 12f, reach = 54f)

    private fun lit() = buildMap { dots.forEach { at, light -> put(at, light) } }

    @Test
    fun `the dots around the finger come on and all go out`() = runTest {
        val light = FollowingLight(withFrames(), dots, Density(1f))
        light.comeOn(Offset(66f, 66f))
        advanceUntilIdle()
        assertEquals("the one under it", 1f, lit().getValue(Offset(66f, 66f)), 0f)
        assertTrue("${lit()}", lit().keys.all { (it - Offset(66f, 66f)).getDistance() < 54f })
        assertTrue("less towards the edge", lit().getValue(Offset(102f, 66f)) < lit().getValue(Offset(78f, 66f)))
        light.goOut()
        advanceUntilIdle()
        assertEquals(emptyMap<Offset, Float>(), lit())
    }

    /** A finger that rests must not keep the phone drawing. */
    @Test
    fun `nothing runs while the finger rests`() = runTest {
        FollowingLight(withFrames(), dots, Density(1f)).comeOn(Offset(66f, 66f))
        advanceUntilIdle()
        assertTrue("$currentTime", currentTime < 300)
    }

    @Test
    fun `a fast finger leaves a trail without gaps`() {
        dots.put(Offset(6f, 6f))
        dots.slide(Offset(606f, 6f))
        for (column in 0..50) assertTrue("$column", lit().getValue(Offset(column * 12f + 6f, 6f)) > 0.8f)
    }

    /** On a busy phone the lift comes before the light has had its first frame. */
    @Test
    fun `a tap that is over before the first frame leaves no light`() = runTest {
        val light = FollowingLight(withFrames(), dots, Density(1f))
        light.comeOn(Offset(10f, 20f))
        light.goOut()
        advanceUntilIdle()
        assertEquals(emptyMap<Offset, Float>(), lit())
    }

    @Test
    fun `a light that was never on runs nothing`() = runTest {
        FollowingLight(withFrames(), dots, Density(1f)).goOut()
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
