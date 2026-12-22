package com.yehor.finora.designsystem.theme

import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeScaleTest {

    @Test
    fun `no style is below 11sp`() {
        val t = FinoraTypography
        val all = listOf(
            t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium, t.headlineSmall,
            t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium, t.bodySmall,
            t.labelLarge, t.labelMedium, t.labelSmall,
            OverlineStyle, AmountHeroStyle, AmountStyle, AmountSmallStyle, WordmarkStyle, KeypadNumStyle,
        )
        all.forEach { assertTrue("${it.fontSize}", it.fontSize.value >= 11f) }
    }

    @Test
    fun `new styles match the spec`() {
        assertEquals(40.sp to 48.sp, AmountHeroStyle.fontSize to AmountHeroStyle.lineHeight)
        assertEquals(14.sp to 18.sp, AmountSmallStyle.fontSize to AmountSmallStyle.lineHeight)
        assertEquals(11.sp to 1.sp, OverlineStyle.fontSize to OverlineStyle.letterSpacing)
    }
}
