package com.yehor.finora.ui.operations

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeaderSumsTest {
    private val usd = CurrencyRegistry.get("USD")
    private val eur = CurrencyRegistry.get("EUR")

    private fun summary(currency: com.yehor.finora.domain.money.Currency, income: Long, expense: Long) =
        CurrencySummary(currency, Money(income, currency), Money(expense, currency), 1)

    private fun estimate(minor: Long) = Estimate(minor, usd, EstimateBasis.NATIVE)

    @Test
    fun `one currency stays itself`() =
        assertEquals(HeaderSums(eur, 500, 200, 300, false), headerSums(listOf(summary(eur, 500, 200)), null, usd))

    @Test
    fun `a currency with nothing in it does not make the rest an estimate`() =
        assertEquals(HeaderSums(eur, 500, 200, 300, false), headerSums(listOf(summary(usd, 0, 0), summary(eur, 500, 200)), null, usd))

    @Test
    fun `several currencies are converted`() {
        val converted = ConvertedSummary(estimate(900), estimate(400), estimate(500), emptyList(), null)
        assertEquals(HeaderSums(usd, 900, 400, 500, false), headerSums(listOf(summary(usd, 300, 100), summary(eur, 500, 200)), converted, usd))
    }

    @Test
    fun `several currencies without rates have no figure`() =
        assertNull(headerSums(listOf(summary(usd, 300, 100), summary(eur, 500, 200)), null, usd))

    @Test
    fun `a month with nothing is a zero in the display currency`() =
        assertEquals(HeaderSums(usd, 0, 0, 0, false), headerSums(emptyList(), null, usd))

    @Test
    fun `groups know their day`() {
        val today = LocalDate.of(2026, 3, 1)
        assertEquals(today, DayGroup.Today.date(today))
        assertEquals(LocalDate.of(2026, 2, 28), DayGroup.Yesterday.date(today))
        assertEquals(LocalDate.of(2025, 1, 5), DayGroup.Date(LocalDate.of(2025, 1, 5)).date(today))
    }
}
