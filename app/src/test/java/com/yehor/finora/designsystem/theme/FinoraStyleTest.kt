package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color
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
}
