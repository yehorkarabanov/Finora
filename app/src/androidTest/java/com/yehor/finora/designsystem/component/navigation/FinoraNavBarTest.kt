package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.MaterialSymbols
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraNavBarTest {
    private val typography = FinoraStyle.of(StyleId.FINORA, dark = false).type.typography


    @get:Rule
    val rule = createComposeRule()

    private fun items(vararg names: Pair<String, String>) = names.map { (label, description) ->
        NavBarItem(label, description, MaterialSymbols.Dashboard.vector, MaterialSymbols.DashboardFilled.vector)
    }

    private val ru = items("Обзор" to "Обзор", "Операции" to "Операции", "Счета" to "Счета", "Отчёты" to "Статистика")
    private val uk = items("Огляд" to "Огляд", "Операції" to "Операції", "Рахунки" to "Рахунки", "Звіти" to "Статистика")
    private val en = items("Home" to "Dashboard", "History" to "Transactions", "Accounts" to "Accounts", "Stats" to "Statistics")

    private fun tab(description: String) = rule.onNode(hasContentDescription(description) and hasRole(Role.Tab))

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Composable
    private fun Bar(items: List<NavBarItem>, selected: Int, fontScale: Float = 1f, density: Float = LocalDensity.current.density, width: Dp = 360.dp) {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                measurer = rememberTextMeasurer()
                Box(Modifier.requiredWidth(width)) { FinoraNavBar(items, selected, onSelect = {}) }
            }
        }
    }

    private lateinit var measurer: TextMeasurer

    /** Widths of the labels on screen, left to right. */
    private fun drawnWidths(): List<Int> =
        rule.onAllNodesWithTag(NAV_LABEL_TAG, useUnmergedTree = true).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.x }.map { it.size.width }

    private fun fullWidth(label: String, style: TextStyle) = measurer.measure(label, style, softWrap = false).size.width

    @Test
    fun labelsAre11spAndWholeAt360dp() {
        var shown by mutableStateOf(en to 0)
        rule.setContent {
            // The density of a 360dp phone: at 160dpi (the CI emulator) text widths are rounded up to whole dp.
            Bar(shown.first, shown.second, density = 3f)
        }
        assertEquals(11.sp, typography.labelSmall.fontSize)
        listOf(en, ru, uk).forEach { items ->
            items.indices.forEach { selected ->
                shown = items to selected
                rule.waitForIdle()
                val whole = items.mapIndexed { i, item ->
                    fullWidth(item.label, if (i == selected) typography.labelMedium else typography.labelSmall)
                }
                assertEquals("${items[selected].label} selected", whole, drawnWidths())
            }
        }
    }

    /** The round ends of the pill must not cut the first and last letters of a label as wide as its tab. */
    @Test
    fun aLabelAsWideAsItsTabIsDrawnWhole() {
        var wide by mutableStateOf("I")
        rule.setContent { Bar(items("A" to "A", wide to "wide", "C" to "C"), selected = 0, fontScale = 1.3f) }
        val room = tab("wide").fetchSemanticsNode().size.width
        while (fullWidth("I$wide", typography.labelSmall) <= room) wide = "I$wide"
        rule.waitForIdle()
        val image = rule.onAllNodesWithTag(NAV_LABEL_TAG, useUnmergedTree = true)[1].captureToImage().toPixelMap()
        fun ink(x: Int) = (0 until image.height).count { image[x, it].luminance() < 0.4f }
        // The left stem of the first letter is as tall as those in the middle.
        val stem = (0 until image.width / wide.length).maxOf(::ink)
        val middle = (image.width * 3 / 8 until image.width * 5 / 8).maxOf(::ink)
        assertEquals(middle.toFloat(), stem.toFloat(), 1f)
    }

    /** A tapped tab turns green first; only then its icon fills in. A tab left behind loses the fill before the green. */
    @Test
    fun iconIsFilledOnlyOnAGreenPill() {
        var selected by mutableStateOf(0)
        // No labels, so the icon is the only dark thing in a tab. The bar is 304px wide, to fit the CI emulator's screen.
        rule.setContent { Bar(items("" to "A", "" to "B"), selected, density = 1.6f, width = 190.dp) }

        /** How green the pill is (0..1), read above the icon, and how many dark pixels the icon has. */
        fun look(description: String): Pair<Float, Int> {
            val image = tab(description).captureToImage().toPixelMap()
            val grey = 0xEC / 255f
            val mint = 0x4D / 255f
            val green = (grey - image[image.width / 2, image.height / 6].red) / (grey - mint)
            val ink = (0 until image.width).sumOf { x -> (0 until image.height).count { y -> image[x, y].luminance() < 0.3f } }
            return green to ink
        }
        val filled = look("A").second
        val outlined = look("B").second
        assertTrue("$outlined, $filled", filled > outlined * 1.3f)
        val half = (filled + outlined) / 2

        rule.mainClock.autoAdvance = false
        selected = 1
        val frames = (1..40).map {
            rule.mainClock.advanceTimeByFrame()
            look("A") to look("B")
        }
        frames.forEachIndexed { i, (left, tapped) ->
            assertTrue("frame $i, tapped: $tapped", tapped.second < half || tapped.first > 0.7f)
            assertTrue("frame $i, left: $left", left.second < half || left.first > 0.5f)
        }
        assertEquals(filled.toFloat(), frames.last().second.second.toFloat(), filled * 0.05f)
        assertEquals(outlined.toFloat(), frames.last().first.second.toFloat(), outlined * 0.05f)
    }

    @Test
    fun largeFontScaleHidesAllInactiveLabels() {
        rule.setContent {
            Bar(ru, selected = 1, fontScale = 2f)
        }
        val active = drawnWidths()
        assertTrue("$active", active.isEmpty() || active == listOf(fullWidth("Операции", typography.labelMedium)))
        rule.onAllNodes(hasRole(Role.Tab)).assertCountEquals(4)
    }

    @Test
    fun everyTabIsReadByItsFullNameOnce() {
        var scale by mutableFloatStateOf(1f)
        rule.setContent { Bar(en, selected = 0, fontScale = scale) }
        listOf(1f, 2f).forEach {
            scale = it
            rule.waitForIdle()
            en.forEach { item -> tab(item.description).assertIsDisplayed() }
            assertNull(tab("Statistics").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text))
        }
    }

    @Test
    fun longLabelsKeepTheBarAt56dp() {
        var insetBottom = 0.dp
        rule.setContent {
            insetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            PreviewTheme(dark = false) {
                Box(Modifier.width(360.dp)) {
                    FinoraNavBar(ru, 0, {}, Modifier.testTag("bar"))
                }
            }
        }
        // The tagged node includes the 16dp bottom margin and the system navigation-bar inset.
        rule.onNodeWithTag("bar").assertHeightIsEqualTo(56.dp + FinoraSpacing.lg + insetBottom)
    }

    @Test
    fun longPressReportsTheIndex() {
        val longs = mutableListOf<Int>()
        val taps = mutableListOf<Int>()
        rule.setContent {
            PreviewTheme(dark = false) {
                FinoraNavBar(ru, 0, onSelect = { taps += it }, onLongSelect = { longs += it })
            }
        }
        tab("Счета").performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(listOf(2), longs)
            assertEquals(emptyList<Int>(), taps)
        }
    }

    @Test
    fun tapStillSelects() {
        val taps = mutableListOf<Int>()
        rule.setContent {
            PreviewTheme(dark = false) { FinoraNavBar(ru, 0, onSelect = { taps += it }, onLongSelect = {}) }
        }
        tab("Счета").performClick()
        rule.runOnIdle { assertEquals(listOf(2), taps) }
    }

    @Test
    fun itemsKeepTabRoleAndSelection() {
        rule.setContent { PreviewTheme(dark = false) { FinoraNavBar(ru, 0, onSelect = {}) } }
        tab("Обзор")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
    }

    @Test
    fun longPressLabelIsAnnounced() {
        val items = ru.mapIndexed { i, it -> if (i == 1) it.copy(longClickLabel = "Найти") else it }
        rule.setContent {
            PreviewTheme(dark = false) { FinoraNavBar(items, 0, onSelect = {}, onLongSelect = {}) }
        }
        tab("Операции").assert(
            SemanticsMatcher("OnLongClick labelled Найти") {
                it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Найти"
            },
        )
    }
}
