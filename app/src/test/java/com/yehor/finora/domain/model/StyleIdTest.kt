package com.yehor.finora.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StyleIdTest {
    @Test
    fun `what is missing or unknown is the first look`() {
        for (value in listOf(null, "", "nothing2", "NOTHING")) assertEquals("$value", StyleId.FINORA, StyleId.fromStorage(value))
    }

    @Test
    fun `every look comes back from what is stored`() {
        for (style in StyleId.entries) assertEquals(style, StyleId.fromStorage(style.storageValue))
        assertEquals("nothing", StyleId.NOTHING.storageValue)
    }
}
