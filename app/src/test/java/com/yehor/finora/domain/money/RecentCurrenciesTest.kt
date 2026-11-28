package com.yehor.finora.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentCurrenciesTest {
    private fun codes(l: List<Currency>) = l.map { it.code }

    @Test fun newestFirst() = assertEquals(listOf("EUR", "USD", "PLN"),
        codes(RecentCurrencies.ordered(listOf(CurrencyUsage("USD", 20), CurrencyUsage("PLN", 10), CurrencyUsage("EUR", 30)), "UAH")))
    @Test fun tiesByCode() = assertEquals(listOf("EUR", "USD"),
        codes(RecentCurrencies.ordered(listOf(CurrencyUsage("USD", 5), CurrencyUsage("EUR", 5)), null)))
    @Test fun regionOnlyWithoutHistory() = assertEquals(listOf("UAH"), codes(RecentCurrencies.ordered(emptyList(), "UAH")))
    @Test fun regionIgnoredWithHistory() = assertEquals(listOf("USD"), codes(RecentCurrencies.ordered(listOf(CurrencyUsage("USD", 1)), "UAH")))
    @Test fun unknownRegionIsIgnored() = assertTrue(RecentCurrencies.ordered(emptyList(), "XXQ").isEmpty())
    @Test fun unknownUsageCodeIsDropped() = assertEquals(listOf("USD"),
        codes(RecentCurrencies.ordered(listOf(CurrencyUsage("ZZZ", 9), CurrencyUsage("USD", 1)), null)))
    @Test fun nowUsedComesFirstAndIsNotRepeated() = assertEquals(listOf("PLN", "USD"),
        codes(RecentCurrencies.ordered(listOf(CurrencyUsage("USD", 9), CurrencyUsage("PLN", 1)), null, nowUsedCode = "PLN")))
    @Test fun nowUsedPlusRegionWithoutHistory() = assertEquals(listOf("USD", "UAH"),
        codes(RecentCurrencies.ordered(emptyList(), "UAH", nowUsedCode = "USD")))
    @Test fun prefillNewest() = assertEquals("EUR",
        RecentCurrencies.prefill(listOf(CurrencyUsage("USD", 1), CurrencyUsage("EUR", 2)), "UAH")?.code)
    @Test fun prefillRegionWithoutHistory() = assertEquals("UAH", RecentCurrencies.prefill(emptyList(), "UAH")?.code)
    @Test fun prefillIsNullWithoutHistoryOrRegion() {
        assertNull(RecentCurrencies.prefill(emptyList(), null))
        assertNull(RecentCurrencies.prefill(emptyList(), "XXQ"))
    }
}
