package com.yehor.finora.ui.common

import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorPaletteContrastTest {

    @Test
    fun `user colors as text reach 4_5`() {
        val low = StyleId.entries.flatMap { id -> listOf(false, true).map { dark -> FinoraStyle.of(id, dark) } }
            .flatMap { style ->
                val scheme = style.palette.scheme
                val finance = style.finance
                ColorPalette.colors.mapNotNull { argb ->
                    val text = finance.textAccent(finance.accent(argb), scheme.surface, scheme.onSurface)
                    val ratio = contrastRatio(text, scheme.surface)
                    if (ratio >= 4.5f) null else "%08X ${style.id} dark=${finance.isDark} %.2f".format(argb, ratio)
                }
            }
        assertEquals("", low.joinToString("\n"))
    }
}
