package com.yehor.finora.ui.accounts

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtTotalsTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val jpy = CurrencyRegistry.get("JPY")
    private val rates = RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote(BigDecimal("4"), LocalDate.of(2026, 11, 6), 0)))

    private fun debt(minor: Long, code: String = "PLN") = debt(Balance.Value(Money(minor, CurrencyRegistry.get(code))), code)

    private fun debt(balance: Balance, code: String = "PLN") = AccountWithBalance(
        Account(1, "d", CurrencyRegistry.get(code), AccountType.DEBT, null, null, null, AccountStatus.ACTIVE, 0), balance, true,
    )

    private fun totals(vararg debts: AccountWithBalance, table: RateTable = rates) = debtTotals(debts.toList(), pln, table, now = 0)

    @Test
    fun whatIsOwedToMeAndWhatIOweAreSeparate() {
        val totals = totals(debt(3_500), debt(12_000), debt(-4_000))!!
        assertEquals(15_500L, totals.owedToMe!!.amountMinor)
        assertEquals(-4_000L, totals.iOwe!!.amountMinor)
        assertFalse(totals.estimated)
        assertEquals(pln, totals.currency)
    }

    @Test
    fun aZeroSideIsLeftOut() {
        assertNull(totals(debt(3_500))!!.iOwe)
        assertNull(totals(debt(-3_500))!!.owedToMe)
        assertNull("nothing to show", totals(debt(0), debt(0)))
        assertNull(totals())
    }

    @Test
    fun differentCurrenciesAreConverted() {
        val totals = totals(debt(3_500), debt(1_000, "EUR"), debt(-500, "EUR"))!!
        assertEquals(7_500L, totals.owedToMe!!.amountMinor)
        assertEquals(-2_000L, totals.iOwe!!.amountMinor)
        assertTrue(totals.estimated)
    }

    @Test
    fun oneCommonCurrencyIsShownAsItIs() {
        val totals = totals(debt(1_000, "EUR"), debt(-300, "EUR"), table = RateTable.EMPTY)!!
        assertEquals(eur, totals.currency)
        assertEquals(1_000L, totals.owedToMe!!.amountMinor)
        assertFalse(totals.estimated)
    }

    @Test
    fun aSumThatIsNotWholeIsNotShown() {
        assertNull("no JPY rate", totals(debt(3_500), debt(500, "JPY")))
        assertNull(totals(debt(3_500), debt(Balance.Overflow)))
        assertEquals("a zero needs no rate", 3_500L, totals(debt(3_500), debt(0, "JPY"))!!.owedToMe!!.amountMinor)
    }

    private fun short(minor: Long, signed: Boolean = true, currency: com.yehor.finora.domain.money.Currency = pln) =
        shortAmount(minor, currency, signed)

    @Test
    fun shortAmountsDropOnlyZeroCents() {
        assertEquals("+155", short(15_500))
        assertEquals("+115.50", short(11_550))
        assertEquals("-40", short(-4_000))
        assertEquals("-40.05", short(-4_005))
        assertEquals("12\u00A0000", short(1_200_000, signed = false))
        assertEquals("0", short(0))
        assertEquals("+500", short(500, currency = jpy))
    }

    @Test
    fun aConvertedAmountIsMarked() {
        assertEquals("≈ +115", shortEstimate(Estimate(11_500, pln, EstimateBasis(usesConversion = true, hasOutdatedRate = false)), signed = true))
        assertEquals("115", shortEstimate(Estimate(11_500, pln, EstimateBasis.NATIVE), signed = false))
    }
}
