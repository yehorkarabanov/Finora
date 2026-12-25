package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a payment leaves on the accounts that pay it. */
class PaymentBalanceTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")

    private fun zloty(minor: Long) = Money(minor, pln)

    private fun euro(minor: Long) = Money(minor, eur)

    private fun paid(vararg others: SplitPerson, me: ShareRule? = ShareRule.Equal) =
        SplitCalculator.resolve(SplitDraft(me, others.toList()), zloty(400_000), { if (it == REVOLUT) eur else pln }, RateTable.EMPTY)

    @Test
    fun `each account loses its own part`() {
        val paid = paid(SplitPerson(CARD, ShareRule.Fraction(4)))
        assertEquals(zloty(550_000), paid.leaves(null, zloty(850_000)))
        assertEquals(zloty(-20_000), paid.leaves(CARD, zloty(80_000)))
    }

    @Test
    fun `an account in another currency loses what is taken in its own`() {
        val typed = Recorded.Typed(euro(23_400), zloty(100_000))
        assertEquals(euro(66_600), paid(SplitPerson(REVOLUT, ShareRule.Fraction(4), typed)).leaves(REVOLUT, euro(90_000)))
    }

    @Test
    fun `nothing is said about an account that the payment does not change or that is not known yet`() {
        assertNull("no part", paid(SplitPerson(CARD, ShareRule.exact(zloty(400_000), zloty(400_000)))).leaves(null, zloty(850_000)))
        assertNull("not in the payment", paid(SplitPerson(CARD)).leaves(CASH, zloty(850_000)))
        assertNull("the amount has to be typed", paid(SplitPerson(REVOLUT, ShareRule.Fraction(4))).leaves(REVOLUT, euro(90_000)))
        assertNull("no balance", paid(SplitPerson(CARD)).leaves(CARD, null))
        assertNull("too big a number", paid(SplitPerson(CARD)).leaves(CARD, zloty(Long.MIN_VALUE)))
    }

    private companion object {
        const val CARD = 2L
        const val CASH = 3L
        const val REVOLUT = 4L
    }
}
