package com.yehor.finora.domain.money

import com.yehor.finora.designsystem.component.display.splitAmount
import org.junit.Assert.assertEquals
import org.junit.Test

class ShownAmountTest {

    private fun spaced(text: String) = text.withThousands().replace('\u00A0', '_')

    @Test
    fun `a space stands between the thousands of the whole part only`() {
        val expected = mapOf(
            "0.00" to "0.00",
            "999.99" to "999.99",
            "1000.00" to "1_000.00",
            "-12345.60" to "-12_345.60",
            "≈ 1234567.00" to "≈ 1_234_567.00",
            "+4218.40 zł" to "+4_218.40 zł",
            "12000" to "12_000",
            "5000 ¥" to "5_000 ¥",
            "1234.5678" to "1_234.5678",
        )
        assertEquals(expected, expected.mapValues { (text, _) -> spaced(text) })
    }

    @Test
    fun `the decimals are still found`() {
        val parts = splitAmount("1234567.50".withThousands())
        assertEquals("1\u00A0234\u00A0567" to ".50", parts.whole to parts.fraction)
    }

    private val pln = CurrencyRegistry.get("PLN")

    private fun shown(minor: Long, signs: AmountSigns = AmountSigns.Minus, decimals: AmountDecimals = AmountDecimals.All, converted: Boolean = false, symbol: Boolean = true) =
        shownAmount(minor, pln, signs, decimals, converted, symbol).replace('\u00A0', '_')

    @Test
    fun `an amount has its sign, spaces, decimals and symbol`() {
        assertEquals("-1_234_567.50 zł", shown(-123_456_750))
        assertEquals("1_234.00", shown(123_400, symbol = false))
        assertEquals("≈ +1_234.00 zł", shown(123_400, AmountSigns.Both, converted = true))
        assertEquals("-5.00 zł", shown(-500, AmountSigns.Both))
        assertEquals("−5.00 zł", shown(-500, AmountSigns.LongMinus))
        assertEquals("zero has no sign", "0.00 zł", shown(0, AmountSigns.Both))
        assertEquals("-92_233_720_368_547_758.08 zł", shown(Long.MIN_VALUE))
        assertEquals("5_000 ¥", shownAmount(5_000, CurrencyRegistry.get("JPY")).replace('\u00A0', '_'))
    }

    @Test
    fun `decimals can be left out or rounded away`() {
        assertEquals("1_155 zł", shown(115_500, decimals = AmountDecimals.IfAny))
        assertEquals("-40.50 zł", shown(-4_050, decimals = AmountDecimals.IfAny))
        assertEquals("1_000 zł", shown(99_950, decimals = AmountDecimals.None))
        assertEquals("nothing is left of it, so no minus", "0 zł", shown(-40, decimals = AmountDecimals.None))
    }
}
