package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.operation.TransactionFilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The parts of an opened category: which row is which on the line. */
class CategoryPartsTest {
    @get:Rule
    val rule = createComposeRule()

    private var opened = 0

    private fun category(id: Long, name: String, parent: Long?) = Category(id, name, null, if (parent == null) 0xFFFF9F6E else null, CategoryType.EXPENSE, parent, 0L)
    private fun cell(minor: Long) = Cell(Estimate(minor, CurrencyRegistry.get("PLN"), EstimateBasis.NATIVE), 4, emptySet(), false, null)
    private fun line(category: Category, minor: Long, direct: Boolean = false) =
        CategoryLine(DrillRow(category.id, category, cell(minor), isDirect = direct, hasChildren = false), Share((minor / 47).toInt()), null, null)

    private fun show(style: StyleId) {
        val food = category(1, "Restaurants", null)
        val delivery = category(2, "Delivery", 1)
        val dineIn = category(3, "Dine-in", 1)
        val lines = listOf(line(delivery, 29_000), line(dineIn, 16_000), line(food, 2_000, direct = true))
        val report = CategoryReport(
            total = cell(47_000), previousTotal = null, totalDelta = null, levelTotal = cell(47_000), breadcrumb = listOf(food), lines = lines,
            split = TopSplit(lines.map { it.row }, null, null), emptyChildren = emptyList(), allDirect = false, drillShare = Share(1000),
        )
        rule.setContent {
            PreviewTheme(dark = false, style) {
                Box(Modifier.requiredWidth(320.dp).testTag("card")) {
                    CategoryCard(report, Measure.EXPENSE, TransactionFilter(), false, listOf(food, delivery, dineIn), {}, {}, { opened++ }, brief = statsInWidgets)
                }
            }
        }
    }

    private fun circle(name: String) = rule.onNodeWithContentDescription("Show on the line: $name")

    private fun picked() = listOf("Delivery", "Dine-in", "No subcategory").filter {
        SemanticsMatcher.expectValue(SemanticsProperties.Selected, true).matches(circle(it).fetchSemanticsNode())
    }

    /** Touches the line; `at` takes a share of its width. */
    private fun onLine(gesture: TouchInjectionScope.(at: (Float) -> Offset) -> Unit) {
        val card = rule.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val row = circle("Delivery").fetchSemanticsNode().boundsInRoot
        val density = rule.density
        val y = row.top - card.top - with(density) { 22.dp.toPx() }
        val inset = with(density) { 16.dp.toPx() }
        rule.onNodeWithTag("card").performTouchInput { gesture { x -> Offset(inset + (width - inset * 2) * x, y) } }
        rule.waitForIdle()
    }

    @Test
    fun aCirclePicksItsPartAndTheRowStillOpens() {
        show(StyleId.NOTHING)
        circle("Dine-in").performClick()
        assertEquals(listOf("Dine-in"), picked())
        circle("Delivery").performClick()
        assertEquals(listOf("Delivery"), picked())
        circle("Delivery").performClick()
        assertEquals(emptyList<String>(), picked())
        assertEquals(0, opened)
        rule.onNodeWithText("Delivery").performClick()
        rule.runOnIdle { assertEquals(1, opened) }
        assertEquals(emptyList<String>(), picked())
    }

    @Test
    fun theLineIsTapped() {
        show(StyleId.NOTHING)
        onLine { at -> down(at(0.1f)); up() }
        assertEquals(listOf("Delivery"), picked())
        // A single dot at the end of the line.
        onLine { at -> down(at(0.98f)); up() }
        assertEquals(listOf("No subcategory"), picked())
        onLine { at -> down(at(0.98f)); up() }
        assertEquals(emptyList<String>(), picked())
        assertEquals(0, opened)
    }

    @Test
    fun aFingerAlongTheLinePicksWhatIsUnderIt() {
        show(StyleId.NOTHING)
        onLine { at -> down(at(0.1f)); (2..8).forEach { moveTo(at(it / 10f)) } }
        assertEquals(listOf("Dine-in"), picked())
        onLine { at -> moveTo(at(0.98f)); up() }
        assertEquals(listOf("No subcategory"), picked())
    }

    @Test
    fun theFirstStyleHasNoSuchButtons() {
        show(StyleId.FINORA)
        circle("Delivery").assertDoesNotExist()
        rule.onNodeWithText("Delivery").assertExists()
    }
}
