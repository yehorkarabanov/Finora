package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.ui.analytics.StatsPeriodBlock
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The two controls over the statistics share a row only where neither has to shrink. */
class PairedControlsTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var label by mutableStateOf("October")

    @Test
    fun aMonthStandsBesideTheSwitcher() {
        show(StyleId.NOTHING)
        assertSideBySide(true)
    }

    @Test
    fun aLongPeriodStandsBelow() {
        label = "Oct 3 – Nov 18"
        show(StyleId.NOTHING)
        assertSideBySide(false)
    }

    @Test
    fun largeTextStandsBelow() {
        label = "May"
        show(StyleId.NOTHING, fontScale = 2f)
        assertSideBySide(false)
    }

    @Test
    fun theFirstLookNeverPairsThem() {
        show(StyleId.FINORA)
        assertSideBySide(false)
    }

    private fun assertSideBySide(paired: Boolean) {
        rule.waitForIdle()
        val first = rule.onNodeWithContentDescription("first").getUnclippedBoundsInRoot()
        val second = rule.onNodeWithContentDescription("second").getUnclippedBoundsInRoot()
        assertEquals("$first $second", paired, second.left >= first.right)
        assertEquals("$first $second", !paired, second.top >= first.bottom)
        assertEquals(paired, compactFirst)
        assertEquals(paired, compactSecond)
    }

    /** The real thing: a short name is written and the full one is read out, and every part stays large enough for a finger. */
    @Test
    fun aScreenReaderHearsTheWholeWord() {
        val october = LocalDate.of(2026, 10, 1)
        rule.setContent {
            Framed(StyleId.NOTHING, 1f) {
                StatsPeriodBlock(
                    PeriodState(), ResolvedPeriod(PeriodState().toPeriod(october), october, october.plusDays(30), 0, 1), october.plusDays(20),
                    canShiftForward = false, onSelect = {}, onShift = {}, onOpenPicker = {},
                )
            }
        }
        val month = rule.onNode(hasContentDescription(context.getString(R.string.period_month)))
        month.assertIsDisplayed()
        val written = month.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
        assertTrue("$written", written.orEmpty().none { it.text == context.getString(R.string.period_month_short) })
        for (arrow in listOf(R.string.analytics_period_previous, R.string.analytics_period_next)) {
            val bounds = rule.onNodeWithContentDescription(context.getString(arrow)).getUnclippedBoundsInRoot()
            assertTrue("$bounds", bounds.right - bounds.left >= 47.5.dp)
            assertTrue("$bounds beside ${month.bounds()}", bounds.left >= month.bounds().right)
        }
        rule.onNode(hasText("October", substring = true)).assertIsDisplayed()
    }

    private fun SemanticsNodeInteraction.bounds(): DpRect = getUnclippedBoundsInRoot()

    private var compactFirst: Boolean? = null
    private var compactSecond: Boolean? = null

    private fun show(style: StyleId, fontScale: Float = 1f) = rule.setContent {
        Framed(style, fontScale) {
            PairedControls(
                secondLabel = label,
                first = { compact ->
                    compactFirst = compact
                    SizedBox("first")
                },
                second = { compact ->
                    compactSecond = compact
                    SizedBox("second")
                },
            )
        }
    }

    @Composable
    private fun SizedBox(name: String) = Box(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = name })

    /** The room a 360dp screen leaves between its margins. */
    @Composable
    private fun Framed(style: StyleId, fontScale: Float, content: @Composable () -> Unit) = PreviewTheme(dark = false, style = style) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            Box(Modifier.requiredWidth(328.dp)) { content() }
        }
    }
}
