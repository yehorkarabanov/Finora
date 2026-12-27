package com.yehor.finora.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.LocalLookChange
import com.yehor.finora.designsystem.motion.LookChange
import com.yehor.finora.designsystem.motion.LookChangeHost
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.withAnimations
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The new look comes through holes in a picture of the old one. */
class LookChangeTest {
    @get:Rule
    val rule = createComposeRule()

    private var dark by mutableStateOf(false)
    private var side by mutableStateOf(240.dp)
    private var there by mutableStateOf(true)
    private var clicks = 0
    private lateinit var change: LookChange
    private lateinit var page: Map<Boolean, Color>

    private fun show() = rule.setContent {
        val colors = mutableMapOf<Boolean, Color>()
        listOf(false, true).forEach { PreviewTheme(it, StyleId.NOTHING) { colors[it] = MaterialTheme.colorScheme.background } }
        page = colors
        if (there) PreviewTheme(dark, StyleId.NOTHING) {
            Box(Modifier.requiredSize(side).testTag("host")) {
                LookChangeHost {
                    change = LocalLookChange.current!!
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable { clicks++ }, Alignment.Center) {}
                }
            }
        }
    }

    private fun start(to: Boolean) = rule.runOnUiThread { change.start(Offset.Zero) { dark = to } }

    /** The colour at the corner across from the finger, where the new look comes last. */
    private fun farCorner(): Int = rule.onNodeWithTag("host").captureToImage().asAndroidBitmap().run { getPixel(width - 2, height - 2) }

    private fun assertCorner(dark: Boolean) = assertEquals(page.getValue(dark).toArgb(), farCorner())

    private fun run(ms: Long) = rule.mainClock.advanceTimeBy(ms)

    @Test
    fun belowItEverythingTakesTouches() = withAnimations(on = true) {
        show()
        rule.mainClock.autoAdvance = false
        start(to = true)
        run(200)
        rule.runOnUiThread { assertNotNull(change.picture) }
        assertCorner(dark = false)
        rule.onNodeWithTag("host").performTouchInput { click() }
        run(100)
        rule.runOnUiThread { assertEquals(1, clicks) }
    }

    @Test
    fun nothingStaysAfterwards() = withAnimations(on = true) {
        show()
        start(to = true)
        rule.waitForIdle()
        rule.runOnUiThread { assertNull(change.picture) }
        assertCorner(dark = true)
    }

    @Test
    fun theLastOfTwoQuickChangesWins() = withAnimations(on = true) {
        show()
        rule.mainClock.autoAdvance = false
        start(to = true)
        run(200)
        start(to = false)
        run(3_000)
        rule.runOnUiThread { assertNull(change.picture) }
        assertCorner(dark = false)

        // The second comes before there is a picture for the first.
        start(to = true)
        start(to = false)
        run(3_000)
        rule.runOnUiThread { assertNull(change.picture) }
        assertCorner(dark = false)
    }

    /** Such as "light" while the phone is light: nothing may cover the app that waits for a new look. */
    @Test
    fun aChoiceThatChangesNothingCoversNothing() = withAnimations(on = true) {
        show()
        rule.mainClock.autoAdvance = false
        start(to = false)
        run(200)
        rule.runOnUiThread { assertNull(change.picture) }
    }

    @Test
    fun withoutAnimationsItChangesAtOnce() = withAnimations(on = false) {
        show()
        rule.mainClock.autoAdvance = false
        start(to = true)
        rule.runOnUiThread { assertEquals(true, dark) }
        run(50)
        assertCorner(dark = true)
    }

    @Test
    fun aRotationEndsIt() = withAnimations(on = true) {
        show()
        rule.mainClock.autoAdvance = false
        start(to = true)
        run(200)
        side = 200.dp
        run(50)
        assertCorner(dark = true)

        // The whole app is built again, before the change was even made.
        start(to = false)
        there = false
        run(50)
        rule.runOnUiThread {
            assertEquals(false, dark)
            assertNull(change.picture)
        }
    }

    @Test
    fun aChangeOfTheSystemHasNoSpread() = withAnimations(on = true) {
        show()
        rule.mainClock.autoAdvance = false
        dark = true
        run(50)
        rule.runOnUiThread { assertNull(change.picture) }
        assertCorner(dark = true)
    }
}
