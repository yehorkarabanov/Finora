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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.model.StyleId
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

    /** Statistics needs no pair there: its period is one pill, and every part of it stays large enough for a finger. */
    @Test
    fun thePeriodOfStatisticsIsOnePill() {
        val october = LocalDate.of(2026, 10, 1)
        var opened = 0
        rule.setContent {
            Framed(StyleId.NOTHING, 1f) {
                StatsPeriodBlock(
                    PeriodState(), ResolvedPeriod(PeriodState().toPeriod(october), october, october.plusDays(30), 0, 1), october.plusDays(20),
                    canShiftForward = false, onSelect = {}, onShift = {}, onOpenPicker = { opened++ },
                )
            }
        }
        rule.onAllNodesWithText(context.getString(R.string.period_week)).assertCountEquals(0)
        val name = rule.onNode(hasText("October", substring = true)).assertIsDisplayed()
        name.performClick()
        rule.runOnIdle { assertEquals(1, opened) }
        for (arrow in listOf(R.string.analytics_period_previous, R.string.analytics_period_next)) {
            val bounds = rule.onNodeWithContentDescription(context.getString(arrow)).getUnclippedBoundsInRoot()
            assertTrue("$bounds", bounds.right - bounds.left >= 47.5.dp)
            assertTrue("$bounds beside ${name.getUnclippedBoundsInRoot()}", bounds.left >= name.getUnclippedBoundsInRoot().right)
        }
    }

    /** Under a finger the name alone moves: the calendar before it stays, as it does with the arrows. */
    @Test
    fun aSwipeMovesOnlyTheNameOfThePeriod() {
        val october = LocalDate.of(2026, 10, 1)
        rule.setContent {
            Framed(StyleId.NOTHING, 1f) {
                StatsPeriodBlock(
                    PeriodState(), ResolvedPeriod(PeriodState().toPeriod(october), october, october.plusDays(30), 0, 1), october.plusDays(20),
                    canShiftForward = false, onSelect = {}, onShift = {}, onOpenPicker = {},
                )
            }
        }
        val pill = rule.onNode(hasText("October", substring = true) and hasClickAction())
        val name = rule.onNode(hasText("October", substring = true) and !hasClickAction(), useUnmergedTree = true)
        val pillAt = pill.getUnclippedBoundsInRoot()
        val nameAt = name.getUnclippedBoundsInRoot()
        pill.performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(20.dp.toPx(), 0f)) }
        }
        rule.waitForIdle()
        assertEquals(pillAt, pill.getUnclippedBoundsInRoot())
        assertTrue("$nameAt to ${name.getUnclippedBoundsInRoot()}", name.getUnclippedBoundsInRoot().left > nameAt.left + 40.dp)
        pill.performTouchInput { cancel() }
    }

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
            Box(Modifier.requiredWidth(320.dp)) { content() }
        }
    }
}
