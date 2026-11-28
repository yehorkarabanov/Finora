package com.yehor.finora.designsystem.component.sheet

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencySectionsTest {
    private val all = CurrencyRegistry.all
    private fun c(code: String) = CurrencyRegistry.get(code)
    private fun codes(l: List<Currency>) = l.map { it.code }

    @Test fun selectedExcludedFromRecent() {
        val s = currencySections(all, c("USD"), listOf(c("USD"), c("EUR")), "")
        assertEquals("USD", s.current?.code); assertEquals(listOf("EUR"), codes(s.recent))
    }
    @Test fun recentLimitedToFive() = assertEquals(5,
        currencySections(all, null, listOf("EUR","USD","PLN","UAH","GBP","CHF").map(::c), "").recent.size)
    @Test fun restRepeatsNeitherSelectedNorRecent() {
        val s = currencySections(all, c("USD"), listOf(c("EUR")), "")
        assertTrue(s.rest.none { it.code == "USD" || it.code == "EUR" }); assertEquals(all.size - 2, s.rest.size)
    }
    @Test fun sixthRecentStaysInRest() {
        val s = currencySections(all, null, listOf("EUR","USD","PLN","UAH","GBP","CHF").map(::c), "")
        assertTrue(s.rest.any { it.code == "CHF" })
    }
    @Test fun queryHidesRecentAndCurrent() {
        val s = currencySections(all, c("USD"), listOf(c("EUR")), "eur")
        assertNull(s.current); assertTrue(s.recent.isEmpty()); assertEquals("EUR", s.rest.first().code)
    }
    @Test fun recentOutsideCurrenciesIsDropped() =
        assertTrue(currencySections(all.filter { it.code != "EUR" }, null, listOf(c("EUR")), "").recent.isEmpty())
    @Test fun noRecentKeepsTodaysLayout() {
        val s = currencySections(all, c("USD"), emptyList(), "")
        assertTrue(s.recent.isEmpty()); assertEquals(all.size - 1, s.rest.size)
    }
}
