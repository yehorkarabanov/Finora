package com.yehor.finora.ui.operations

import com.yehor.finora.ui.operations.AmountKeypad.BACKSPACE
import com.yehor.finora.ui.operations.AmountKeypad.DECIMAL
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountKeypadTest {

    private fun type(keys: String, scale: Int = 2): String =
        keys.fold("") { acc, c -> AmountKeypad.applyKey(acc, c.toString(), scale) }

    @Test
    fun `digits append and a leading zero is replaced`() {
        assertEquals("123", type("123"))
        assertEquals("5", type("05"))
    }

    @Test
    fun `decimal starts with zero and is accepted once`() {
        assertEquals("0.", type("."))
        assertEquals("1.5", type("1..5"))
    }

    @Test
    fun `fraction digits are limited to the currency scale`() {
        assertEquals("1.25", type("1.257"))
        assertEquals("1.257", type("1.2579", scale = 3))
    }

    @Test
    fun `decimal is ignored for zero-scale currencies`() {
        assertEquals("15", type("1.5", scale = 0))
    }

    @Test
    fun `integer part is capped`() {
        assertEquals("1".repeat(AmountKeypad.MAX_INTEGER_DIGITS), type("1".repeat(AmountKeypad.MAX_INTEGER_DIGITS + 3)))
        // The fraction can still be typed after a capped integer part.
        assertEquals("1".repeat(AmountKeypad.MAX_INTEGER_DIGITS) + ".5", type("1".repeat(AmountKeypad.MAX_INTEGER_DIGITS) + ".5"))
    }

    @Test
    fun `backspace removes the last character`() {
        assertEquals("1.", AmountKeypad.applyKey("1.5", BACKSPACE, 2))
        assertEquals("", AmountKeypad.applyKey("", BACKSPACE, 2))
    }

    @Test
    fun `non-digit keys are ignored`() {
        assertEquals("1", AmountKeypad.applyKey("1", "x", 2))
        assertEquals("1", AmountKeypad.applyKey("1", DECIMAL, 0))
    }

    @Test
    fun `add keeps the fraction`() {
        assertEquals("10", AmountKeypad.add("", 10))
        assertEquals("35.5", AmountKeypad.add("10.5", 25))
        assertEquals("62", AmountKeypad.add("12.", 50))
        assertEquals("100", AmountKeypad.add("50", 50))
    }

    @Test
    fun `format groups integer digits and keeps typed fraction`() {
        assertEquals("0", AmountKeypad.format("", ',', '.'))
        assertEquals("1,234,567", AmountKeypad.format("1234567", ',', '.'))
        assertEquals("1 234,50", AmountKeypad.format("1234.50", ' ', ','))
        assertEquals("12.", AmountKeypad.format("12.", ',', '.'))
        assertEquals("0.5", AmountKeypad.format(".5", ',', '.'))
    }

    // ---- Caret editing ----

    private fun edit(current: String, caret: Int, key: String, scale: Int = 2) =
        AmountKeypad.applyKey(current, caret, key, scale)

    private fun ed(text: String, caret: Int) = AmountKeypad.Edit(text, caret)

    @Test
    fun `digit inserts at the caret and the caret moves past it`() {
        assertEquals(ed("1534", 2), edit("134", 1, "5"))
        assertEquals(ed("2134", 1), edit("134", 0, "2"))
        assertEquals(ed("1345", 4), edit("134", 3, "5"))
        assertEquals(ed("19.5", 2), edit("1.5", 1, "9"))
    }

    @Test
    fun `backspace deletes the character before the caret`() {
        assertEquals(ed("14", 1), edit("134", 2, BACKSPACE))
        assertEquals(ed("34", 0), edit("134", 1, BACKSPACE))
        assertEquals(ed("134", 0), edit("134", 0, BACKSPACE))
        assertEquals(ed("1.", 2), edit("1.5", 3, BACKSPACE))
        assertEquals(ed("", 0), edit("", 0, BACKSPACE))
    }

    @Test
    fun `backspace on the separator joins the parts when the result is valid`() {
        assertEquals(ed("125", 1), edit("1.25", 2, BACKSPACE))
        // "0.5" without its separator would be "05": the leading zero is dropped.
        assertEquals(ed("5", 0), edit("0.5", 2, BACKSPACE))
        // Joining would overflow the integer part: ignored.
        val big = "1".repeat(AmountKeypad.MAX_INTEGER_DIGITS) + ".5"
        val dotEnd = AmountKeypad.MAX_INTEGER_DIGITS + 1
        assertEquals(ed(big, dotEnd), edit(big, dotEnd, BACKSPACE))
    }

    @Test
    fun `backspace never leaves leading zeros or a bare separator`() {
        assertEquals(ed("5", 0), edit("105", 1, BACKSPACE))
        assertEquals(ed("0", 0), edit("10", 1, BACKSPACE))
        // Deleting the zero of "0.5" would leave ".5": the zero comes back, so nothing changes.
        assertEquals(ed("0.5", 1), edit("0.5", 1, BACKSPACE))
    }

    @Test
    fun `mid insert that breaks the fraction limit is ignored`() {
        assertEquals(ed("1.25", 3), edit("1.25", 3, "7"))
        assertEquals(ed("1.25", 2), edit("1.25", 2, "7"))
        assertEquals(ed("12.57", 2), edit("1.57", 1, "2"))
    }

    @Test
    fun `mid insert that breaks the integer cap is ignored`() {
        val max = "1".repeat(AmountKeypad.MAX_INTEGER_DIGITS)
        assertEquals(ed(max, 3), edit(max, 3, "2"))
        assertEquals(ed("$max.", 0), edit("$max.", 0, "9"))
    }

    @Test
    fun `leading zero rules hold for mid inserts`() {
        // A lone leading zero is replaced by the digit typed after it.
        assertEquals(ed("7", 1), edit("0", 1, "7"))
        assertEquals(ed("3.5", 1), edit("0.5", 1, "3"))
        // A zero in front of a number would make "05": ignored.
        assertEquals(ed("5", 0), edit("5", 0, "0"))
        assertEquals(ed("0", 0), edit("0", 0, "0"))
        assertEquals(ed("0.5", 0), edit("0.5", 0, "0"))
        // A non-zero digit in front of zero is a real number.
        assertEquals(ed("50", 1), edit("0", 0, "5"))
        assertEquals(ed("40.5", 1), edit("0.5", 0, "4"))
        // Zeros inside the integer are fine.
        assertEquals(ed("105", 2), edit("15", 1, "0"))
    }

    @Test
    fun `decimal inserts in the middle only when the fraction fits`() {
        assertEquals(ed("1.23", 2), edit("123", 1, DECIMAL))
        assertEquals(ed("12.", 3), edit("12", 2, DECIMAL))
        assertEquals(ed("0.", 2), edit("", 0, DECIMAL))
        // In front of the digits the integer becomes "0".
        assertEquals(ed("0.12", 2), edit("12", 0, DECIMAL))
        // Too many fraction digits, a second separator or a zero-scale currency: ignored.
        assertEquals(ed("123", 0), edit("123", 0, DECIMAL))
        assertEquals(ed("1234", 1), edit("1234", 1, DECIMAL))
        assertEquals(ed("1.5", 1), edit("1.5", 1, DECIMAL))
        assertEquals(ed("12", 1), edit("12", 1, DECIMAL, scale = 0))
    }

    @Test
    fun `caret is clamped to the text`() {
        assertEquals(ed("125", 3), edit("12", 9, "5"))
        assertEquals(ed("512", 1), edit("12", -4, "5"))
    }

    @Test
    fun `caret-free applyKey equals editing at the end`() {
        val samples = listOf("", "0", "0.", "12", "12.5", "12.50", "1".repeat(AmountKeypad.MAX_INTEGER_DIGITS))
        val keys = listOf("0", "5", DECIMAL, BACKSPACE, "x")
        for (s in samples) for (k in keys) for (scale in listOf(0, 2)) {
            assertEquals("$s + $k", edit(s, s.length, k, scale).text, AmountKeypad.applyKey(s, k, scale))
        }
    }

    // ---- Raw <-> display mapping ----

    @Test
    fun `raw caret maps past grouping separators`() {
        // "1234567" shows as "1,234,567"; a caret at a group boundary sits before the separator.
        val raw = "1234567"
        assertEquals(listOf(0, 1, 3, 4, 5, 7, 8, 9), (0..raw.length).map { AmountKeypad.rawToDisplay(raw, it) })
        // Fraction offsets shift by the grouping count: "1234.5" shows as "1,234.5".
        assertEquals(listOf(0, 1, 3, 4, 5, 6, 7), (0..6).map { AmountKeypad.rawToDisplay("1234.5", it) })
    }

    @Test
    fun `an empty integer shows as zero and the caret sits after it`() {
        assertEquals(1, AmountKeypad.rawToDisplay("", 0))
        assertEquals(1, AmountKeypad.rawToDisplay(".5", 0))
        assertEquals(2, AmountKeypad.rawToDisplay(".5", 1))
        assertEquals(3, AmountKeypad.rawToDisplay(".5", 2))
    }

    @Test
    fun `display offset maps back to the raw caret`() {
        val raw = "1234567" // "1,234,567"
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 4, 5, 6, 7), (0..9).map { AmountKeypad.displayToRaw(raw, it) })
        // Offsets past the number (the space and the currency symbol) land at the end.
        assertEquals(7, AmountKeypad.displayToRaw(raw, 12))
        assertEquals(0, AmountKeypad.displayToRaw("", 0))
        assertEquals(0, AmountKeypad.displayToRaw("", 1))
        assertEquals(0, AmountKeypad.displayToRaw(".5", 1))
        assertEquals(2, AmountKeypad.displayToRaw(".5", 3))
    }

    @Test
    fun `mapping round-trips for every raw caret`() {
        for (raw in listOf("1", "12", "123", "1234", "12345.6", "1234567.89", "0.", "100")) {
            for (i in 0..raw.length) {
                assertEquals("$raw@$i", i, AmountKeypad.displayToRaw(raw, AmountKeypad.rawToDisplay(raw, i)))
            }
        }
    }

    // ---- Fix round 1: M2 and the remaining edge cases ----

    @Test
    fun `backspace on the only integer digit before the separator leaves a zero`() {
        assertEquals(ed("0.5", 1), edit("1.5", 1, BACKSPACE))
        assertEquals(ed("0.25", 1), edit("7.25", 1, BACKSPACE))
        assertEquals(ed("0.", 1), edit("4.", 1, BACKSPACE))
        // A remaining integer digit stays as it is.
        assertEquals(ed("1.5", 0), edit("21.5", 1, BACKSPACE))
        // Deleting the 1 of "10.5" exposes a single "0", which is a valid integer part.
        assertEquals(ed("0.5", 0), edit("10.5", 1, BACKSPACE))
        // Exposed zeros collapse to one in front of the separator.
        assertEquals(ed("0.5", 0), edit("100.5", 1, BACKSPACE))
    }

    @Test
    fun `backspace in the fraction and at the end`() {
        assertEquals(ed("1.5", 2), edit("1.25", 3, BACKSPACE))
        assertEquals(ed("1.2", 3), edit("1.25", 4, BACKSPACE))
        assertEquals(ed("12", 2), edit("12.", 3, BACKSPACE))
        assertEquals(ed("", 0), edit("7", 1, BACKSPACE))
    }

    @Test
    fun `decimal in front of a lone zero goes after it`() {
        assertEquals(ed("0.", 2), edit("0", 0, DECIMAL))
        assertEquals(ed("0.", 2), edit("0", 1, DECIMAL))
        assertEquals(ed("0", 0), edit("0", 0, DECIMAL, scale = 0))
    }

    @Test
    fun `decimal that would leave too many fraction digits is ignored`() {
        assertEquals(ed("1234", 1), edit("1234", 1, DECIMAL, scale = 2))
        assertEquals(ed("1.234", 2), edit("1234", 1, DECIMAL, scale = 3))
        assertEquals(ed("12", 0), edit("12", 0, DECIMAL, scale = 1))
        assertEquals(ed("0.1", 2), edit("1", 0, DECIMAL, scale = 1))
    }

    @Test
    fun `deleting the separator of a full integer part is ignored`() {
        val max = "9".repeat(AmountKeypad.MAX_INTEGER_DIGITS)
        assertEquals(ed("$max.5", max.length + 1), edit("$max.5", max.length + 1, BACKSPACE))
        // One digit fewer joins fine.
        val shorter = "9".repeat(AmountKeypad.MAX_INTEGER_DIGITS - 1)
        assertEquals(ed(shorter + "5", shorter.length), edit("$shorter.5", shorter.length + 1, BACKSPACE))
    }

    @Test
    fun `digits at caret start, middle and end`() {
        assertEquals(ed("91.25", 1), edit("1.25", 0, "9"))
        assertEquals(ed("1.95", 3), edit("1.5", 2, "9"))
        assertEquals(ed("1.59", 4), edit("1.5", 3, "9"))
        assertEquals(ed("1.5", 3), edit("1.5", 3, "9", scale = 1))
        // Scale 0 never has a separator; digits still go in at the caret.
        assertEquals(ed("195", 2), edit("15", 1, "9", scale = 0))
    }

    @Test
    fun `leading zero before the separator`() {
        assertEquals(ed("0.5", 0), edit("0.5", 0, "0"))
        assertEquals(ed("0.05", 3), edit("0.5", 2, "0"))
        assertEquals(ed("5.", 1), edit("0.", 1, "5"))
        assertEquals(ed("0.", 1), edit("0.", 1, "0"))
    }

    // ---- Mapping with other separators and the shown symbol ----

    /** Every raw caret must land right after the same raw character in the formatted text. */
    private fun assertMapsDigits(raw: String, grouping: Char, decimal: Char) {
        val shown = AmountKeypad.format(raw, grouping, decimal)
        for (i in 1..raw.length) {
            val offset = AmountKeypad.rawToDisplay(raw, i)
            val expected = if (raw[i - 1] == '.') decimal else raw[i - 1]
            assertEquals("$raw@$i in \"$shown\"", expected, shown[offset - 1])
            assertEquals(i, AmountKeypad.displayToRaw(raw, offset))
        }
    }

    @Test
    fun `mapping works with non-breaking-space and dot grouping`() {
        for (raw in listOf("1234567.89", "12345", "123.4", "1000000")) {
            assertMapsDigits(raw, 160.toChar(), ',')
            assertMapsDigits(raw, '.', ',')
            assertMapsDigits(raw, ',', '.')
        }
        assertEquals("1.234.567,89", AmountKeypad.format("1234567.89", '.', ','))
        // The separator itself: a caret after "1" of "1.234" sits before the grouping dot.
        assertEquals(1, AmountKeypad.rawToDisplay("1234", 1))
    }

    @Test
    fun `three integer digits have no separator`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), (0..6).map { AmountKeypad.rawToDisplay("123.45", it) })
    }

    @Test
    fun `tap offsets on the shown amount map to raw carets`() {
        // The shown amount is "1,234.5 $"; the sign is a separate text, so offsets start at the number.
        val raw = "1234.5"
        val shown = AmountKeypad.format(raw, ',', '.') + " $"
        assertEquals("1,234.5 $", shown)
        val expected = listOf(0, 1, 1, 2, 3, 4, 5, 6, 6, 6)
        assertEquals(expected, (0..shown.length).map { AmountKeypad.displayToRaw(raw, it) })
        // Empty amount shows "0 $": every tap lands at 0.
        assertEquals(listOf(0, 0, 0, 0), (0..3).map { AmountKeypad.displayToRaw("", it) })
    }

    @Test
    fun `negative and huge offsets are clamped`() {
        assertEquals(0, AmountKeypad.displayToRaw("123", -5))
        assertEquals(3, AmountKeypad.displayToRaw("123", 999))
        assertEquals(0, AmountKeypad.rawToDisplay("123", -5))
        assertEquals(3, AmountKeypad.rawToDisplay("123", 999))
    }

    @Test
    fun `pad keys are the phone layout`() {
        assertEquals(listOf("7", "8", "9", "4", "5", "6", "1", "2", "3", "0", ".", "⌫"), AmountKeypad.PAD_KEYS)
    }
}
