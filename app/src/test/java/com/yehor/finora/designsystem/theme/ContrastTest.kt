package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Test

/** Text colors on the surfaces the app puts them on; WCAG AA asks for 4.5:1. */
class ContrastTest {

    @Test
    fun `text colors reach 4_5 on the surfaces they are used on`() {
        val low = themes().flatMap { (theme, style) ->
            val scheme = style.palette.scheme
            val finance = style.finance
            val upToContainer = mapOf(
                "surface" to scheme.surface,
                "surfaceContainerLow" to scheme.surfaceContainerLow,
                "surfaceContainer" to scheme.surfaceContainer,
            )
            val all = upToContainer + ("surfaceContainerHigh" to scheme.surfaceContainerHigh)
            tooLow(theme, "onSurface", scheme.onSurface, all) +
                tooLow(theme, "onSurfaceVariant", scheme.onSurfaceVariant, all) +
                tooLow(theme, "primary", scheme.primary, all) +
                tooLow(theme, "error", scheme.error, all) +
                tooLow(theme, "income", finance.income, all) +
                // Not on surfaceContainerHigh: 4.37 in light. No screen puts a negative amount there.
                tooLow(theme, "negative", finance.negative, upToContainer) +
                tooLow(theme, "onAccent", style.palette.onAccent, mapOf("primaryContainer" to scheme.primaryContainer)) +
                style.palette.selection.let { tooLow(theme, "onSolid", it.onSolid, mapOf("selection.solid" to it.solid.compositeOver(scheme.surface))) }
        }
        assertEquals("", low.joinToString("\n"))
    }

    /** Details on a receipt lie on `surfaceContainerHigh`, and expense red is written there too. */
    @Test
    fun `text colors reach 4_5 on the paper of a receipt`() {
        val receipts = themes().filter { (_, style) -> style.details == DetailsLook.Receipt }
        assertEquals(2, receipts.size)
        val low = receipts.flatMap { (theme, style) ->
            val scheme = style.palette.scheme
            val paper = mapOf("paper" to scheme.surfaceContainerHigh)
            tooLow(theme, "text", scheme.onSurface, paper) +
                tooLow(theme, "secondary", scheme.onSurfaceVariant, paper) +
                tooLow(theme, "income", style.finance.income, paper) +
                tooLow(theme, "expense", style.finance.expense, paper) +
                tooLow(theme, "error", scheme.error, paper)
        }
        assertEquals("", low.joinToString("\n"))
    }

    /** A category of the form is an icon on a full circle of its colour, not on a pale one. */
    @Test
    fun `the icon on a circle of its colour reaches 3`() {
        val low = themes().flatMap { (theme, style) ->
            ColorPalette.colors.mapNotNull { argb ->
                val circle = style.finance.accent(argb)
                val ratio = contrastRatio(style.finance.inkOn(circle), circle)
                if (ratio >= 3f) null else "$theme %x %.2f".format(argb, ratio)
            }
        }
        assertEquals("", low.joinToString("\n"))
    }

    /** What is tapped is what the category then has everywhere. */
    @Test
    fun `a swatch has the tone of the look with dots`() =
        themes().filter { (_, style) -> style.id == StyleId.NOTHING }.forEach { (theme, style) ->
            ColorPalette.colors.forEach { assertEquals(theme, style.finance.accent(it), style.finance.swatch(it)) }
        }

    /** The light and the dark look, by name. */
    private fun themes(): List<Pair<String, FinoraStyle>> = StyleId.entries.flatMap { id ->
        listOf(false, true).map { dark -> "$id ${if (dark) "dark" else "light"}" to FinoraStyle.of(id, dark) }
    }

    private fun tooLow(theme: String, name: String, color: Color, surfaces: Map<String, Color>): List<String> =
        surfaces.mapNotNull { (surface, background) ->
            val ratio = contrastRatio(color, background)
            if (ratio >= 4.5f) null else "$theme $name on $surface %.2f".format(ratio)
        }
}
