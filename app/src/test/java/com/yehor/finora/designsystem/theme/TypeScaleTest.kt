package com.yehor.finora.designsystem.theme

import androidx.compose.ui.unit.sp
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeScaleTest {

    @Test
    fun `no style is below 11sp`() = StyleId.entries.forEach { id ->
        val type = FinoraStyle.of(id, dark = false).type
        val t = type.typography
        val all = listOf(
            t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium, t.headlineSmall,
            t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium, t.bodySmall,
            t.labelLarge, t.labelMedium, t.labelSmall,
            type.overline, type.amountHero, type.amount, type.amountSmall, type.wordmark, type.keypad,
        )
        all.forEach { assertTrue("$id ${it.fontSize}", it.fontSize.value >= 11f) }
    }

    @Test
    fun `styles match the spec`() {
        val type = FinoraStyle.of(StyleId.FINORA, dark = false).type
        assertEquals(40.sp to 48.sp, type.amountHero.fontSize to type.amountHero.lineHeight)
        assertEquals(16.sp to 22.sp, type.amount.fontSize to type.amount.lineHeight)
        assertEquals(14.sp to 18.sp, type.amountSmall.fontSize to type.amountSmall.lineHeight)
        assertEquals(26.sp to 32.sp, type.keypad.fontSize to type.keypad.lineHeight)
        assertEquals(20.sp to 28.sp, type.wordmark.fontSize to type.wordmark.lineHeight)
        assertEquals(11.sp to 1.sp, type.overline.fontSize to type.overline.letterSpacing)
    }
}
