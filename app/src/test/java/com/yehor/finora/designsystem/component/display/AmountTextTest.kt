package com.yehor.finora.designsystem.component.display

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountTextTest {
    private val hero = FinoraStyle.of(StyleId.FINORA, dark = false).type.amountHero

    @Test
    fun groupedWholeNumbersHaveNoFraction() {
        assertEquals(AmountParts("1,234", "", ""), splitAmount("1,234"))
        assertEquals(AmountParts("12 345", "", ""), splitAmount("12 345"))
        assertEquals(AmountParts("1.234.567", "", ""), splitAmount("1.234.567"))
        assertEquals(AmountParts("$64", "", ""), splitAmount("$64"))
        assertEquals(AmountParts("1,234 $", "", ""), splitAmount("1,234 $"))
    }

    @Test
    fun oneOrTwoTrailingDigitsAreTheFraction() {
        assertEquals(AmountParts("1 234", ",56", ""), splitAmount("1 234,56"))
        assertEquals(AmountParts("-48", ".20", ""), splitAmount("-48.20"))
        assertEquals(AmountParts("$1,234", ".5", ""), splitAmount("$1,234.5"))
        assertEquals(AmountParts("$48", ".20", ""), splitAmount("$48.20"))
    }

    @Test
    fun currencySuffixAfterTheFractionIsKeptSeparately() {
        assertEquals(AmountParts("48", ".20", " $"), splitAmount("48.20 $"))
        assertEquals(AmountParts("1 234", ",56", " ₴"), splitAmount("1 234,56 ₴"))
        assertEquals(AmountParts("-1 234", ",56", " ₴"), splitAmount("-1 234,56 ₴"))
        assertEquals(AmountParts("≈ 12", ".00", " USD"), splitAmount("≈ 12.00 USD"))
    }

    @Test
    fun separatorWithoutDigitsIsNotAFraction() {
        assertEquals(AmountParts("12.", "", ""), splitAmount("12."))
        assertEquals(AmountParts("", "", ""), splitAmount(""))
    }

    @Test
    fun `small part is 60 percent but never below 11sp`() {
        assertEquals(24.sp, smallAmountSize(40.sp))
        assertEquals(11.sp, smallAmountSize(16.sp))
        assertEquals(11.sp, smallAmountSize(14.sp))
        assertEquals(TextUnit.Unspecified, smallAmountSize(TextUnit.Unspecified))
    }

    @Test
    fun `decimals and symbol are small and keep the amount color`() {
        val s = styledAmount("1 234.50", hero, Color.Red, symbol = "$")
        assertEquals("1 234.50 $", s.text)
        assertEquals(listOf(".50", " $"), s.spanStyles.map { s.text.substring(it.start, it.end) })
        s.spanStyles.forEach {
            assertEquals(24.sp, it.item.fontSize)
            assertTrue(it.item.color == Color.Unspecified || it.item.color == Color.Red)
        }
    }

    @Test
    fun `without a symbol nothing is appended`() =
        assertEquals("48.20 $", styledAmount("48.20 $", hero, Color.Red).text)
}
