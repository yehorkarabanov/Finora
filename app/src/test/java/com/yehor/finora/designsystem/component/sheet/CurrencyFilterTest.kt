package com.yehor.finora.designsystem.component.sheet

import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyFilterTest {
    private val all = CurrencyRegistry.all

    @Test
    fun `blank query returns all`() = assertEquals(all, filterCurrencies(all, "  "))

    @Test
    fun `code match ignores case and surrounding spaces`() {
        val result = filterCurrencies(all, "  usd ")
        assertEquals("USD", result.first().code)
    }

    @Test
    fun `name match`() = assertTrue(
        filterCurrencies(all, all.first { it.code == "EUR" }.name.take(3)).any { it.code == "EUR" })

    @Test
    fun `name match ignores case`() {
        val usd = CurrencyRegistry.get("USD")
        val result = filterCurrencies(all, usd.name.uppercase())
        assertTrue(result.any { it.code == "USD" })
        assertTrue(result.all { it.name.contains(usd.name, ignoreCase = true) })
    }

    @Test
    fun `exact code comes first`() = assertEquals("EUR", filterCurrencies(all, "eur").first().code)

    @Test
    fun `no match is empty`() = assertTrue(filterCurrencies(all, "zzzzqq").isEmpty())
}
