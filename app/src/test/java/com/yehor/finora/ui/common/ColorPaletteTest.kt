package com.yehor.finora.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorPaletteTest {
    @Test
    fun aNewPersonKeepsTheirColorWhileTheFormIsOpen() {
        assertEquals(ColorPalette.forNewPerson("Igor", emptyList()), ColorPalette.forNewPerson("Igor", emptyList()))
        assertTrue(ColorPalette.forNewPerson("Igor", emptyList()) in ColorPalette.colors)
    }

    @Test
    fun takenColorsAreAvoidedWhileThereAreFreeOnes() {
        val first = ColorPalette.forNewPerson("Igor", emptyList())
        assertNotEquals(first, ColorPalette.forNewPerson("Igor", listOf(first, null)))
        val onlyFree = ColorPalette.colors[7]
        assertEquals(onlyFree, ColorPalette.forNewPerson("Igor", ColorPalette.colors - onlyFree))
        assertEquals("all taken", first, ColorPalette.forNewPerson("Igor", ColorPalette.colors))
    }
}
