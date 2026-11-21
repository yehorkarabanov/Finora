package com.yehor.finora.ui.operations

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

/** A non-breaking space, the grouping separator of many locales (e.g. fr, uk). */
private val NBSP = 160.toChar()

/** The editor shows money as number, space, symbol ("1 234.50 $"), like the rest of the app. */
class EditorAmountFormatTest {

    private val usd = CurrencyRegistry.get("USD")
    private val uah = CurrencyRegistry.get("UAH")
    private val jpy = CurrencyRegistry.get("JPY")

    private val en = DecimalFormatSymbols(Locale.US) // ',' grouping, '.' decimal
    private val nbsp = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = NBSP
        decimalSeparator = ','
    }
    private val de = DecimalFormatSymbols(Locale.GERMANY) // '.' grouping, ',' decimal

    @Test
    fun `editor amount puts the symbol after the number`() {
        assertEquals("1,234.50 $", editorAmountDisplay("1234.50", "$", en))
        assertEquals("1${NBSP}234,5 ₴", editorAmountDisplay("1234.5", "₴", nbsp))
        assertEquals("1.234.567 $", editorAmountDisplay("1234567", "$", de))
        assertEquals("12. $", editorAmountDisplay("12.", "$", en))
    }

    @Test
    fun `an empty editor amount shows zero and the symbol`() {
        assertEquals("0 $", editorAmountDisplay("", "$", en))
    }

    @Test
    fun `the number is a prefix of the editor amount so caret offsets index it`() {
        val raw = "1234567.8"
        val shown = editorAmountDisplay(raw, "$", nbsp)
        assertEquals(AmountKeypad.format(raw, NBSP, ','), shown.substringBeforeLast(" $"))
        assertEquals(shown.length - 2, AmountKeypad.rawToDisplay(raw, raw.length))
    }

    @Test
    fun `formatMoney puts the symbol last and the sign first`() {
        assertEquals("1,234.50 $", formatMoney(Money(123_450, usd), en))
        assertEquals("${FORM_MINUS}1,234.50 $", formatMoney(Money(-123_450, usd), en))
        assertEquals("${FORM_MINUS}1${NBSP}234,56 ₴", formatMoney(Money(-123_456, uah), nbsp))
        assertEquals("0.00 $", formatMoney(Money(0, usd), en))
        assertEquals("1,000 ¥", formatMoney(Money(1_000, jpy), en))
    }

    @Test
    fun `transfer amount display puts the symbol last`() {
        assertEquals("1,234.5 $", transferAmountDisplay("1234.5", usd, en))
        assertEquals("0 ₴", transferAmountDisplay("", uah, en))
        assertEquals("12.345 ¥", transferAmountDisplay("12345", jpy, de))
    }

    @Test
    fun `quick amount pills read increment then symbol`() {
        assertEquals("+10 $", quickAmountLabel(10, "$"))
        assertEquals("+25 ₴", quickAmountLabel(25, "₴"))
        assertEquals("+50 ¥", quickAmountLabel(50, "¥"))
    }
}
