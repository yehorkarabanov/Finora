package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FinoraStyleTest {

    @Test
    fun `a style is one object per theme`() = StyleId.entries.forEach { id ->
        assertSame(FinoraStyle.of(id, dark = true), FinoraStyle.of(id, dark = true))
        assertNotEquals(FinoraStyle.of(id, dark = true), FinoraStyle.of(id, dark = false))
    }

    @Test
    fun `a style knows what it is`() = StyleId.entries.forEach { id ->
        listOf(true, false).forEach { dark ->
            val style = FinoraStyle.of(id, dark)
            assertEquals(id to dark, style.id to style.isDark)
            assertEquals(dark, style.finance.isDark)
        }
    }

    @Test
    fun `finora keeps its accent`() = listOf(true, false).forEach { dark ->
        assertEquals(Color(0xFF003822), FinoraStyle.of(StyleId.FINORA, dark).palette.onAccent)
    }

    @Test
    fun `the second style has one red and one green`() = listOf(true to (0xFFF45D3C to 0xFF6CC39B), false to (0xFFB53620 to 0xFF1F6848)).forEach { (dark, colors) ->
        val (red, green) = colors
        val style = FinoraStyle.of(StyleId.NOTHING, dark)
        assertEquals(List(3) { Color(red) }, listOf(style.finance.expense, style.finance.negative, style.palette.scheme.error))
        assertEquals(Color(green), style.finance.income)
    }

    /** The text cursor and the ring of today: the accent of the first style, the red of the second. */
    @Test
    fun `what is now or needs a look has a mark of its own colour`() = listOf(true, false).forEach { dark ->
        val finora = FinoraStyle.of(StyleId.FINORA, dark).palette
        assertEquals(finora.scheme.primary, finora.mark)
        val nothing = FinoraStyle.of(StyleId.NOTHING, dark)
        assertEquals(nothing.finance.expense, nothing.palette.mark)
    }

    @Test
    fun `cards of the second style have smaller corners`() {
        assertEquals(20.dp, FinoraStyle.of(StyleId.NOTHING, dark = true).shapes.xl)
        assertEquals(24.dp, FinoraStyle.of(StyleId.FINORA, dark = true).shapes.xl)
    }

    /** Only the drawing in it carries the colour. */
    @Test
    fun `the circle under the icon of money is grey in the second style`() = listOf(true, false).forEach { dark ->
        val style = FinoraStyle.of(StyleId.NOTHING, dark)
        assertEquals(List(2) { style.palette.selection.soft }, listOf(style.finance.incomeContainer, style.finance.expenseContainer))
    }
}
