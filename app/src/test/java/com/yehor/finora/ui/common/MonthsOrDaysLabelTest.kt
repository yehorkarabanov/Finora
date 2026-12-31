package com.yehor.finora.ui.common

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthsOrDaysLabelTest {
    private val today = LocalDate.of(2026, 12, 16)
    private fun label(from: String, to: String) =
        monthsOrDaysLabel(LocalDate.parse(from), LocalDate.parse(to), today, Locale.ENGLISH).replace(NBSP, ' ')

    @Test
    fun `whole months are months`() {
        assertEquals("Sep – Dec 2026", label("2026-09-01", "2026-12-31"))
        assertEquals("Dec 2026", label("2026-12-01", "2026-12-31"))
        assertEquals("Nov 2025 – Jan 2026", label("2025-11-01", "2026-01-31"))
    }

    @Test
    fun `days say no more than they have to`() {
        assertEquals("5 – 16 Dec", label("2026-12-05", "2026-12-16"))
        assertEquals("16 Dec", label("2026-12-16", "2026-12-16"))
        assertEquals("28 Nov – 16 Dec", label("2026-11-28", "2026-12-16"))
        assertEquals("5 – 16 Dec 2025", label("2025-12-05", "2025-12-16"))
        assertEquals("28 Dec 2025 – 3 Jan 2026", label("2025-12-28", "2026-01-03"))
    }
}
