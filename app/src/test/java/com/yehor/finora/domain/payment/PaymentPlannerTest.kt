package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.Currency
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

class PaymentPlannerTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val currencies = mutableMapOf(PARENTS to pln, CARD to pln, CASH to pln, DENYS to pln, ANNA to pln)

    private fun currencyOf(id: Long): Currency = currencies.getValue(id)

    private fun exact(minor: Long, bill: Long) = ShareRule.exact(Money(minor, pln), Money(bill, pln))

    private fun plan(bill: Long, others: List<SplitPerson>, debts: SplitDraft? = null, me: ShareRule? = ShareRule.Equal): PaymentPlan {
        val total = Money(bill, pln)
        return PaymentPlanner.plan(
            mainId = PARENTS,
            paid = SplitCalculator.resolve(SplitDraft(me, others), total, ::currencyOf, RateTable.EMPTY),
            debts = debts?.let { SplitCalculator.resolve(it, total, ::currencyOf, RateTable.EMPTY) },
            currencyOf = ::currencyOf,
        )
    }

    /** `account share paid | my share, debt=share/recorded …` */
    private fun PaymentPlan.lines(): List<String> = (this as PaymentPlan.Ready).parts.map { part ->
        "${part.accountId} ${part.shareMinor} ${part.paidMinor}" + part.split?.let { split ->
            " | ${split.myShareMinor}" + split.shares.joinToString("") { ", ${it.accountId}=${it.shareMinor}/${it.recordedMinor}" }
        }.orEmpty()
    }

    @Test
    fun `the rent with a debt puts the debt on the main account`() {
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(4))), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(100_000, 400_000)))))
        assertEquals(listOf("1 300000 300000 | 200000, 4=100000/100000", "2 100000 100000"), plan.lines())
        assertEquals(listOf(ShareRule.Equal, ShareRule.Fraction(4)), (plan as PaymentPlan.Ready).parts.map { it.rule })
    }

    @Test
    fun `what does not fit goes to the next account`() {
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(4))), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(350_000, 400_000)))))
        assertEquals(listOf("1 300000 300000 | 0, 4=300000/300000", "2 100000 100000 | 50000, 4=50000/50000"), plan.lines())
    }

    @Test
    fun `several debts fill the accounts in order`() {
        val plan = plan(18_000, listOf(SplitPerson(CARD, exact(8_000, 18_000))), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS), SplitPerson(ANNA))))
        assertEquals(listOf("1 10000 10000 | 0, 4=6000/6000, 5=4000/4000", "2 8000 8000 | 6000, 5=2000/2000"), plan.lines())
    }

    @Test
    fun `every part keeps the rules of the bill's shares`() {
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(2))), SplitDraft(ShareRule.Fraction(4), listOf(SplitPerson(DENYS, ShareRule.Equal)))) as PaymentPlan.Ready
        assertEquals(listOf(ShareRule.Fraction(4), ShareRule.Fraction(4)), plan.parts.map { it.split?.myRule })
        assertEquals(listOf(ShareRule.Equal, ShareRule.Equal), plan.parts.flatMap { part -> part.split!!.shares.map { it.rule } })
    }

    @Test
    fun `a hundred from three accounts leaves the odd grosz to the main one`() {
        assertEquals(listOf("1 3334 3334", "2 3333 3333", "3 3333 3333"), plan(10_000, listOf(SplitPerson(CARD), SplitPerson(CASH))).lines())
    }

    @Test
    fun `a debt in another currency is cut in proportion to the last cent`() {
        currencies[DENYS] = eur
        val typed = Recorded.Typed(Money(81_967, eur), Money(350_000, pln))
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(4))), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(350_000, 400_000), typed))))
        assertEquals(listOf("1 300000 300000 | 0, 4=300000/70257", "2 100000 100000 | 50000, 4=50000/11710"), plan.lines())
    }

    @Test
    fun `a cent of a debt can't be cut in two`() {
        currencies[DENYS] = eur
        val typed = Recorded.Typed(Money(1, eur), Money(350_000, pln))
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(4))), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(350_000, 400_000), typed))))
        assertEquals(PaymentPlan.DebtsDontFit, plan)
    }

    @Test
    fun `an odd grosz left on an account doesn't stop a debt in another currency`() {
        // 333.34 + 333.33 + 333.33, shared by me, Denys and Anna in EUR: one grosz is left on the main account for her.
        currencies[ANNA] = eur
        val anna = SplitPerson(ANNA, recorded = Recorded.Typed(Money(7_800, eur), Money(33_333, pln)))
        val plan = plan(100_000, listOf(SplitPerson(CARD), SplitPerson(CASH)), SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS), anna)))
        assertEquals(listOf("1 33334 33334 | 0, 4=33333/33333, 5=1/1", "2 33333 33333 | 1, 5=33332/7799", "3 33333 33333"), plan.lines())
    }

    @Test
    fun `an account in another currency takes no debts`() {
        currencies[CARD] = eur
        val card = SplitPerson(CARD, ShareRule.Fraction(4), Recorded.Typed(Money(23_419, eur), Money(100_000, pln)))
        val debts = SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(250_000, 400_000))))
        val plan = plan(400_000, listOf(card, SplitPerson(CASH, ShareRule.Fraction(4))), debts)
        assertEquals(listOf("1 200000 200000 | 0, 4=200000/200000", "2 100000 23419", "3 100000 100000 | 50000, 4=50000/50000"), plan.lines())
        assertEquals(PaymentPlan.DebtsDontFit, plan(400_000, listOf(card.copy(rule = ShareRule.Fraction(2))), debts))
    }

    @Test
    fun `nothing is written for an account that pays nothing`() {
        assertEquals(listOf("1 1 1"), plan(1, listOf(SplitPerson(CARD), SplitPerson(CASH))).lines())
    }

    @Test
    fun `a main account that pays nothing is dropped unless the bill is in its currency only`() {
        assertEquals(listOf("2 400000 400000"), plan(400_000, listOf(SplitPerson(CARD, exact(400_000, 400_000)))).lines())
        currencies[CARD] = eur
        val card = SplitPerson(CARD, exact(400_000, 400_000), Recorded.Typed(Money(93_677, eur), Money(400_000, pln)))
        assertEquals(PaymentPlan.MainPaysNothing, plan(400_000, listOf(card)))
    }

    @Test
    fun `without debts no part is shared`() {
        val plan = plan(400_000, listOf(SplitPerson(CARD, ShareRule.Fraction(4)))) as PaymentPlan.Ready
        plan.parts.forEach { assertNull(it.split) }
    }

    private companion object {
        const val PARENTS = 1L
        const val CARD = 2L
        const val CASH = 3L
        const val DENYS = 4L
        const val ANNA = 5L
    }
}
