package com.yehor.finora.domain.operation

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class SortFactorsTest {

    private val pln = CurrencyRegistry.get("PLN")
    private val usd = CurrencyRegistry.get("USD")
    private val jpy = CurrencyRegistry.get("JPY")
    private val chf = CurrencyRegistry.get("CHF")

    private fun table(from: Currency, to: Currency, rate: String) =
        RateTable(mapOf(CurrencyPair(from, to) to RateQuote(BigDecimal(rate), LocalDate.of(2026, 11, 6), 0L)))

    @Test
    fun displayCurrencyIsOne() {
        assertEquals(mapOf("PLN" to 1.0), SortFactors.build(setOf(pln), pln, RateTable.EMPTY))
    }

    @Test
    fun sameScaleUsesRate() {
        val f = SortFactors.build(setOf(usd), pln, table(usd, pln, "4.0"))
        assertEquals(4.0, f["USD"]!!, 1e-9)
    }

    @Test
    fun scaleZeroIntoScaleTwo() {
        val f = SortFactors.build(setOf(jpy), usd, table(jpy, usd, "0.0067"))
        assertEquals(0.67, f["JPY"]!!, 1e-9)
    }

    @Test
    fun scaleTwoIntoScaleZero() {
        val f = SortFactors.build(setOf(usd), jpy, table(usd, jpy, "149.5"))
        assertEquals(1.495, f["USD"]!!, 1e-9)
    }

    @Test
    fun missingRateIsLeftOut() {
        assertEquals(setOf("PLN"), SortFactors.build(setOf(pln, chf), pln, RateTable.EMPTY).keys)
    }

    @Test
    fun inverseRateIsNotUsed() {
        val f = SortFactors.build(setOf(pln, usd), pln, table(pln, usd, "0.25"))
        assertFalse("USD" in f)
    }

    @Test
    fun neededOnlyForAmountSortWithoutScope() {
        assertTrue(SortFactors.needed(TransactionSort.AMOUNT_DESC, null))
        assertTrue(SortFactors.needed(TransactionSort.AMOUNT_ASC, null))
        assertFalse(SortFactors.needed(TransactionSort.AMOUNT_DESC, usd))
        assertFalse(SortFactors.needed(TransactionSort.DATE_DESC, null))
        assertFalse(SortFactors.needed(TransactionSort.DATE_ASC, null))
    }
}
