package com.yehor.finora.ui.guide

import com.yehor.finora.ui.guide.stage.GuideScene
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the pictures of the guide count with, above all once a step is over and its last screen is still leaving. */
class GuideSceneTest {

    @Test
    fun `a tap on a key types one character`() {
        val typed = (0..5).map { GuideScene(step = 1, beat = it).typedKeys("1000", step = 1, after = 2) }
        assertEquals(listOf("", "", "", "1", "10", "100"), typed)
        assertEquals("1000", GuideScene(step = 1, beat = 9).typedKeys("1000", step = 1, after = 2))
    }

    @Test
    fun `the next step keeps what was typed`() {
        assertEquals("1000", GuideScene(step = 2, beat = 0).typedKeys("1000", step = 1, after = 2))
    }

    @Test
    fun `nothing is typed in a step before`() {
        assertEquals("", GuideScene(step = 0, beat = 7).typedKeys("1000", step = 1, after = 2))
    }

    @Test
    fun `beats are over none before their step and all after it`() {
        val over = listOf(0 to 3, 1 to 0, 1 to 3, 2 to 0).map { (step, beat) -> GuideScene(step, beat).beatsOver(1) }
        assertEquals(listOf(0, 0, 3, Int.MAX_VALUE), over)
    }
}
