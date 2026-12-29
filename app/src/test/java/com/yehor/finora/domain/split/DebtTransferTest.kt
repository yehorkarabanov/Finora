package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtTransferTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val jpy = CurrencyRegistry.get("JPY")
    private val rates = RateTable(mapOf(CurrencyPair(pln, eur) to RateQuote("0.25".toBigDecimal(), LocalDate.of(2026, 12, 29), 0)))

    private fun igor(minor: Long, recorded: Recorded? = null) = SplitPerson(1, DebtTransfer.part(Money(minor, pln)), recorded)
    private fun anna(minor: Long) = SplitPerson(2, DebtTransfer.part(Money(minor, pln)))

    private fun resolve(mine: Long, vararg people: SplitPerson, currency: Currency = pln, debts: Currency = currency) =
        DebtTransfer.resolve(Money(mine, currency), people.toList(), { debts }, rates)

    @Test
    fun `others come on top of my part`() {
        val split = resolve(10_000, igor(10_000), anna(2_550))!!
        assertEquals(Money(22_550, pln), split.total)
        assertEquals(Money(10_000, pln), split.mine)
        assertEquals(listOf(10_000L, 2_550L), split.people.map { it.share.amountMinor })
        assertEquals(listOf(10_000L, 2_550L), split.people.map { it.recorded!!.amountMinor })
        assertNull(split.excess)
        assertFalse(split.mineStale || split.people.any { it.shareStale })
    }

    @Test
    fun `my part changes nobody else's`() {
        val split = resolve(12_000, igor(10_000))!!
        assertEquals(listOf(22_000L, 12_000L, 10_000L), listOf(split.total, split.mine, split.people.single().share).map { it.amountMinor })
        assertFalse(split.people.single().shareStale)
    }

    @Test
    fun `only somebody else's`() {
        val split = resolve(0, igor(10_000))!!
        assertEquals(Money(10_000, pln), split.total)
        assertEquals(Money(0, pln), split.mine)
        assertNull(split.myRule)
        assertEquals(SplitWrite(0, null, listOf(ShareWrite(1, 10_000, 10_000, split.people.single().rule, null))), split.toWrite())
    }

    @Test
    fun `nobody added is an ordinary expense`() {
        val split = resolve(10_000)!!
        assertEquals(Money(10_000, pln), split.total)
        assertEquals(split.total, split.mine)
        assertNull(split.toWrite())
    }

    @Test
    fun `a debt in another currency gets what the amount is worth`() {
        val converted = resolve(10_000, igor(10_000), debts = eur)!!.people.single()
        assertEquals(Money(2_500, eur), converted.recorded)
        val typed = resolve(10_000, igor(10_000, Recorded.Typed(Money(2_400, eur), Money(10_000, pln))), debts = eur)!!.people.single()
        assertEquals(Money(2_400, eur), typed.recorded)
        assertFalse(typed.recordedStale)
    }

    @Test
    fun `the digits stay when the payer's currency is another one`() {
        // 100.50 zł typed, then a debt in yen is chosen: it has no decimals.
        val split = resolve(100, igor(10_050), currency = jpy)!!
        assertEquals(listOf(200L, 100L, 100L), listOf(split.total, split.mine, split.people.single().share).map { it.amountMinor })
    }

    @Test
    fun `too much to count`() {
        assertNull(resolve(Long.MAX_VALUE, igor(1)))
        assertTrue(resolve(Long.MAX_VALUE - 1, igor(1)) != null)
    }

    @Test
    fun `a divided bill becomes parts`() {
        val draft = SplitDraft(ShareRule.Equal, listOf(SplitPerson(1), SplitPerson(2, ShareRule.Fraction(2))))
        val divided = SplitCalculator.resolve(draft, Money(18_000, pln), { pln }, rates)
        val parts = divided.toParts(draft)
        assertEquals(listOf(igor(4_500), anna(9_000)), parts.people)
        assertEquals(divided.total, DebtTransfer.resolve(divided.mine, parts.people, { pln }, rates)!!.total)
    }
}
