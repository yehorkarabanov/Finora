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
    fun `an account in another currency takes a debt only after the others`() {
        currencies[CARD] = eur
        val card = SplitPerson(CARD, ShareRule.Fraction(4), Recorded.Typed(Money(23_419, eur), Money(100_000, pln)))
        val debts = SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(250_000, 400_000))))
        val plan = plan(400_000, listOf(card, SplitPerson(CASH, ShareRule.Fraction(4))), debts)
        assertEquals(listOf("1 200000 200000 | 0, 4=200000/200000", "2 100000 23419", "3 100000 100000 | 50000, 4=50000/50000"), plan.lines())
        // Without the cash 500 of the 2500 are left for the card: a quarter of its 2000, and of the 234.19 € it pays.
        val onCard = plan(400_000, listOf(card.copy(rule = ShareRule.Fraction(2))), debts)
        assertEquals(listOf("1 200000 200000 | 0, 4=200000/200000", "2 200000 23419 | 17565, 4=5854/50000"), onCard.lines())
        assertEquals(listOf(null, 50_000L), onCard.billShares())
    }

    @Test
    fun `an account in another currency before one in the bill's still comes last`() {
        currencies[CARD] = eur
        val plan = plan(400_000, listOf(euros(100_000, 25_000), SplitPerson(CASH, ShareRule.Fraction(4))), owed(350_000))
        assertEquals(listOf("1 200000 200000 | 0, 4=200000/200000", "2 100000 25000 | 12500, 4=12500/50000", "3 100000 100000 | 0, 4=100000/100000"), plan.lines())
    }

    @Test
    fun `a bill that is entirely for others leaves nothing of mine in any currency`() {
        currencies[CARD] = eur
        val debts = SplitDraft(null, listOf(SplitPerson(DENYS, ShareRule.Fraction(3)), SplitPerson(ANNA, exact(200_000, 300_000))))
        assertEquals(
            listOf("1 200000 200000 | 0, 4=100000/100000, 5=100000/100000", "2 100000 23333 | 0, 5=23333/100000"),
            plan(300_000, listOf(euros(100_000, 23_333, bill = 300_000)), debts).lines(),
        )
    }

    @Test
    fun `a debt in the currency of the account is written there as it is`() {
        currencies[CARD] = eur
        currencies[DENYS] = eur
        // The bank took 260 € for 1000 zł, his 3500 zł are 875 €: 750 on the main account and 125 of the 260.
        val denys = SplitPerson(DENYS, exact(350_000, 400_000), Recorded.Typed(Money(87_500, eur), Money(350_000, pln)))
        val plan = plan(400_000, listOf(euros(100_000, 26_000)), SplitDraft(ShareRule.Equal, listOf(denys)))
        assertEquals(listOf("1 300000 300000 | 0, 4=300000/75000", "2 100000 26000 | 13500, 4=12500/12500"), plan.lines())
        // More than the account pays: the debt still gets all of it, and nothing is mine.
        val all = denys.copy(rule = exact(400_000, 400_000), recorded = Recorded.Typed(Money(120_000, eur), Money(400_000, pln)))
        assertEquals(
            listOf("1 300000 300000 | 0, 4=300000/90000", "2 100000 26000 | 0, 4=26000/30000"),
            plan(400_000, listOf(euros(100_000, 26_000)), SplitDraft(ShareRule.Equal, listOf(all))).lines(),
        )
    }

    @Test
    fun `everyone keeps a unit of what is paid, or the payment can't be divided`() {
        currencies[CARD] = eur
        val debts = SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(300_001, 400_000)), SplitPerson(ANNA, exact(1, 400_000))))
        assertEquals(
            listOf("1 300000 300000 | 0, 4=300000/300000", "2 100000 3 | 1, 4=1/1, 5=1/1"),
            plan(400_000, listOf(euros(100_000, 3)), debts).lines(),
        )
        assertEquals(PaymentPlan.DebtsDontFit, plan(400_000, listOf(euros(100_000, 2)), debts))
    }

    @Test
    fun `no currency or rounding loses a unit`() {
        currencies[CARD] = eur
        for (bill in listOf(3L, 100L, 6_700L, 99_999L)) for (paid in listOf(5L, 777L, 23_419L)) for (owed in listOf(null, ShareRule.Equal, ShareRule.Fraction(4))) {
            val card = SplitPerson(CARD, ShareRule.Fraction(2), Recorded.Typed(Money(paid, eur), Money(bill / 2, pln)))
            val plan = plan(bill, listOf(card), SplitDraft(owed, listOf(SplitPerson(DENYS), SplitPerson(ANNA)))) as PaymentPlan.Ready
            assertEquals(bill, plan.parts.sumOf { it.shareMinor })
            plan.parts.forEach { part -> part.split?.let { assertEquals(part.paidMinor, it.myShareMinor + it.shares.sumOf { share -> share.shareMinor }) } }
            val total = SplitCalculator.resolve(SplitDraft(owed, listOf(SplitPerson(DENYS), SplitPerson(ANNA))), Money(bill, pln), ::currencyOf, RateTable.EMPTY)
            val shares = plan.parts.flatMap { it.split?.shares.orEmpty() }
            total.sharing.forEach { person ->
                val pieces = shares.filter { it.accountId == person.accountId }
                assertEquals(person.share.amountMinor, pieces.sumOf { it.billShareMinor ?: it.shareMinor })
                assertEquals(person.recorded!!.amountMinor, pieces.sumOf { it.recordedMinor })
            }
        }
    }

    /** My card pays [paid] euro cents for [minor] of the bill. */
    private fun euros(minor: Long, paid: Long, bill: Long = 400_000) =
        SplitPerson(CARD, exact(minor, bill), Recorded.Typed(Money(paid, eur), Money(minor, pln)))

    private fun owed(minor: Long) = SplitDraft(ShareRule.Equal, listOf(SplitPerson(DENYS, exact(minor, 400_000))))

    private fun PaymentPlan.billShares() = (this as PaymentPlan.Ready).parts.flatMap { it.split?.shares.orEmpty() }.map { it.billShareMinor }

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
