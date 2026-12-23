package com.yehor.finora.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.QuickAction
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** At the largest font scale no shared component is shorter than the text it draws. */
@RunWith(AndroidJUnit4::class)
class FontScaleTest {

    @get:Rule
    val rule = createComposeRule()

    private val long = "Показать операции за выбранный период"

    private val components: Map<String, @Composable () -> Unit> = mapOf(
        "PrimaryButton" to { PrimaryButton(long, {}) },
        "SecondaryButton" to { SecondaryButton(long, {}, Modifier.fillMaxWidth(), icon = AppIcons.Export) },
        "SoftButton" to { SoftButton(long, {}) },
        "TextAction" to { TextAction(long, {}) },
        "FilterPill" to { FilterPill(long, active = true, onClick = {}, onClear = {}) },
        "SmallPill" to { SmallPill(label = long, onClick = {}) },
        "SegmentedPill" to { SegmentedPill(listOf("Расходы", "Доходы", "Переводы"), 0, {}) },
        "ListRow" to { ListRow({ RoundIcon(AppIcons.Tag, MaterialTheme.colorScheme.primary) }, long, long, {}) },
        "NavigationRow" to { NavigationRow(AppIcons.Tag, long, {}, subtitle = long) },
        "FinoraTextField" to { FinoraTextField("Продукты", {}, "Название", error = long) },
        "LabeledFigure" to { LabeledFigure("Потрачено", { AmountText("1234.50 ₴", AmountStyle, MaterialTheme.colorScheme.onSurface) }) },
    )

    private fun SemanticsNode.texts(): List<SemanticsNode> =
        (if (config.contains(SemanticsActions.GetTextLayoutResult)) listOf(this) else emptyList()) + children.flatMap { it.texts() }

    private fun show(fontScale: Float = 2f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Column(Modifier.requiredWidth(360.dp).verticalScroll(rememberScrollState())) { content() }
            }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    /** Texts of each component in [content] that are drawn lower than their own box or their component. */
    private fun cutTexts(content: Map<String, @Composable () -> Unit>): List<String> {
        show { content.forEach { (name, component) -> Box(Modifier.testTag(name)) { component() } } }
        return content.keys.flatMap { name ->
            val box = rule.onNodeWithTag(name, useUnmergedTree = true).fetchSemanticsNode()
            val texts = box.texts()
            assertTrue("$name draws no text", texts.isNotEmpty())
            texts.mapNotNull { text ->
                val results = mutableListOf<TextLayoutResult>()
                assertTrue(text.config[SemanticsActions.GetTextLayoutResult].action!!(results))
                // The paragraph keeps its full height when the layout squeezes the node, so the two are compared.
                val paragraph = results.single().multiParagraph.height
                val bottom = text.positionInRoot.y + paragraph
                val fits = paragraph <= text.size.height + 1 && bottom <= box.positionInRoot.y + box.size.height + 1
                if (fits) null else "$name: \"${results.single().layoutInput.text}\" is $paragraph px tall"
            }
        }
    }

    @Test
    fun textIsNeverTallerThanItsComponentAt200Percent() {
        assertEquals("", cutTexts(components).joinToString("\n"))
    }

    @Test
    fun aFixedHeightIsCaught() {
        val fixed: Map<String, @Composable () -> Unit> = mapOf("Fixed" to { Box(Modifier.height(20.dp)) { Text(long) } })
        assertEquals(1, cutTexts(fixed).size)
    }

    @Test
    fun segmentLabelsAreNotShortened() {
        val labels = listOf("Расходы", "Доходы", "Теги", "Счета")
        show { SegmentedPill(labels, selected = 3, onSelect = {}) }
        labels.forEach { assertFalse(it, layoutOf(it).isLineEllipsized(0)) }
        rule.onNodeWithText("Счета").assertIsDisplayed()
    }

    @Test
    fun aSectionTitleIsNotBrokenByItsLink() {
        show { SectionHeader("Предстоящие", actionLabel = "Показать операции", onAction = {}) }
        assertEquals(1, layoutOf("ПРЕДСТОЯЩИЕ").lineCount)
        assertEquals(1, layoutOf("Показать операции").lineCount)
    }

    private val actions = listOf("Расход", "Доход", "Перевод", "Регулярные")

    @Composable
    private fun QuickActionRow() = EqualColumns(FinoraSpacing.xs) { actions.forEach { QuickAction(it, AppIcons.Expense, {}) } }

    private fun rows(): Int = actions.map { rule.onNodeWithText(it).getUnclippedBoundsInRoot().top }.distinct().size

    @Test
    fun equalColumnsUseMoreRowsWhenAWordDoesNotFit() {
        show { QuickActionRow() }
        actions.forEach { assertEquals(it, 1, layoutOf(it).lineCount) }
        assertEquals(2, rows())
    }

    @Test
    fun equalColumnsStayOnOneRowWhileTheWordsFit() {
        show(fontScale = 1f) { QuickActionRow() }
        assertEquals(1, rows())
    }
}
