package com.yehor.finora.ui.common

import com.yehor.finora.designsystem.theme.DarkFinanceColors
import com.yehor.finora.designsystem.theme.FinoraDarkColorScheme
import com.yehor.finora.designsystem.theme.FinoraLightColorScheme
import com.yehor.finora.designsystem.theme.LightFinanceColors
import com.yehor.finora.designsystem.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorPaletteContrastTest {

    @Test
    fun `user colors as text reach 4_5`() {
        val low = listOf(FinoraLightColorScheme to LightFinanceColors, FinoraDarkColorScheme to DarkFinanceColors)
            .flatMap { (scheme, finance) ->
                ColorPalette.colors.mapNotNull { argb ->
                    val text = finance.textAccent(finance.accent(argb), scheme.surface, scheme.onSurface)
                    val ratio = contrastRatio(text, scheme.surface)
                    if (ratio >= 4.5f) null else "%08X dark=${finance.isDark} %.2f".format(argb, ratio)
                }
            }
        assertEquals("", low.joinToString("\n"))
    }
}
