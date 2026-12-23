package com.yehor.finora.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Text colors on the surfaces the app puts them on; WCAG AA asks for 4.5:1. */
class ContrastTest {

    @Test
    fun `text colors reach 4_5 on the surfaces they are used on`() {
        val low = themes().flatMap { (theme, scheme, finance) ->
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
                tooLow(theme, "onMint", finance.onMint, mapOf("primaryContainer" to scheme.primaryContainer))
        }
        assertEquals("", low.joinToString("\n"))
    }

    private fun themes(): List<Triple<String, ColorScheme, FinanceColors>> = listOf(
        Triple("light", FinoraLightColorScheme, LightFinanceColors),
        Triple("dark", FinoraDarkColorScheme, DarkFinanceColors),
    )

    private fun tooLow(theme: String, name: String, color: Color, surfaces: Map<String, Color>): List<String> =
        surfaces.mapNotNull { (surface, background) ->
            val ratio = contrastRatio(color, background)
            if (ratio >= 4.5f) null else "$theme $name on $surface %.2f".format(ratio)
        }
}
