package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** The hundred dots light up once; other parts take their colours where the old ones are. */
class LightingDotsTest {

    @get:Rule
    val rule = createComposeRule()

    private var there by mutableStateOf(true)
    private var color by mutableStateOf(Color.Red)

    private fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PreviewTheme(dark = false, style = StyleId.NOTHING) {
                val memory = rememberSplitMemory()
                Box(Modifier.testTag(FIELD).background(Color.White).requiredWidth(300.dp)) {
                    if (there) AnimatedSplitBar(listOf(SplitPart("a", 1f, color)), memory = memory)
                }
            }
        }
    }

    private fun frames(count: Int = 2) = repeat(count) { rule.mainClock.advanceTimeByFrame() }

    /** The dot at the end of the first row. */
    private fun lastDot(): Color = rule.onNodeWithTag(FIELD).captureToImage().toPixelMap().let { it[it.width - it.width / 80, it.width / 80] }

    @Test
    fun itFillsOnceAndIsThereWhenItComesBack() = withAnimations(on = true) {
        show()
        frames()
        assertEquals(Color.White, lastDot())
        rule.mainClock.advanceTimeBy(700)
        assertEquals(Color.Red, lastDot())
        there = false
        frames()
        there = true
        frames()
        assertEquals(Color.Red, lastDot())
    }

    @Test
    fun otherPartsRecolourItInPlace() = withAnimations(on = true) {
        show()
        rule.mainClock.advanceTimeBy(700)
        color = Color.Blue
        frames()
        assertNotEquals("no dot goes out", Color.White, lastDot())
        assertNotEquals(Color.Blue, lastDot())
        rule.mainClock.advanceTimeBy(400)
        assertEquals(Color.Blue, lastDot())
    }

    /** The rates come a moment after the first figures: the field goes on filling, in the new colours. */
    @Test
    fun otherPartsWhileItFillsDoNotEndIt() = withAnimations(on = true) {
        show()
        rule.mainClock.advanceTimeBy(200)
        color = Color.Blue
        frames()
        assertEquals("still filling", Color.White, lastDot())
        rule.mainClock.advanceTimeBy(500)
        assertEquals(Color.Blue, lastDot())
    }

    private companion object {
        const val FIELD = "field"
    }
}
