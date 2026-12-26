package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.EUR
import com.yehor.finora.domain.event.EventFixture.PLN
import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.eur
import com.yehor.finora.domain.event.EventFixture.max
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.people
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.rates
import com.yehor.finora.domain.event.EventFixture.splitNewYear
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Every amount of "who owes whom" says how it was worked out, before the split and after it. */
class ShareOriginTest {
    private val planner = EventSplitPlanner(people, rates)

    private fun share(person: EventPerson, rule: ShareRule = ShareRule.Equal, recorded: Recorded? = null) = SplitPerson(EventParty.idOf(person), rule, recorded)

    private fun EventSplitPlan.line(from: EventPerson?, to: EventPerson?) = owed.first { it.from?.id == from?.id && it.to?.id == to?.id }

    private fun EventSplitPlan.parts(from: EventPerson?, to: EventPerson?) = reasons.partsOf(line(from, to))

    @Test
    fun `a planned line consists of the purchases it comes from`() {
        val plan = planner.plan(listOf(auchan, pizza))
        val (groceries, slice) = plan.parts(vadym, null)
        assertEquals(listOf(pln(6_000), pln(-2_400)), listOf(groceries.amount, slice.amount))
        assertEquals(ShareOrigin(pln(30_000), pln(6_000), ShareRule.Equal, pln(30_000), 5), groceries.origin)
        assertEquals(ShareOrigin(pln(12_000), pln(2_400), ShareRule.Equal, pln(12_000), 5), slice.origin)
        plan.owed.forEach { line -> assertEquals(line.amount, plan.reasons.partsOf(line).map { it.amount }.reduce(Money::plus)) }
        // Nothing was converted, so there is nothing to say about it.
        assertNull(plan.parts(anna, null).beforeConversion())
    }

    @Test
    fun `equal parts are made of what the set shares left`() {
        val draft = SplitDraft(ShareRule.Equal, listOf(share(vadym, ShareRule.exact("100", auchan.total)), share(anna, ShareRule.Fraction(3)), share(denys)))
        val plan = planner.plan(listOf(auchan), mapOf(1L to draft))
        fun origin(person: EventPerson) = plan.parts(person, null).single().origin!!
        assertEquals(ShareRule.exact("100", auchan.total), origin(vadym).rule)
        assertEquals(ShareRule.Fraction(3), origin(anna).rule)
        assertEquals(Triple(ShareRule.Equal, pln(10_000), 2), origin(denys).run { Triple(rule, equalOf, equalParts) })
    }

    @Test
    fun `minor units left over by rounding don't hide the rule`() {
        val plan = planner.plan(listOf(mine(3, pln(10_000))), mapOf(3L to SplitDraft(null, listOf(share(vadym), share(anna), share(denys)))))
        val origins = listOf(vadym, anna, denys).map { plan.parts(it, null).single() }
        assertEquals(listOf(3_334L, 3_333L, 3_333L), origins.map { it.amount.amountMinor })
        assertTrue(origins.all { it.origin!!.rule == ShareRule.Equal && it.origin!!.equalOf == pln(10_000) })
    }

    @Test
    fun `a share on a debt in another currency says both amounts and the rate`() {
        val dinner = mine(3, eur(6_000))
        val taxi = theirs(4, vadym, eur(3_000))
        val plan = planner.plan(listOf(dinner, taxi), mapOf(3L to SplitDraft(ShareRule.Equal, listOf(share(vadym), share(anna))), 4L to SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME), share(anna)))))
        val (ate, rode) = plan.parts(vadym, null)
        assertEquals(eur(2_000) to "4.27", ate.origin!!.run { share to rate!!.rate.toPlainString() })
        assertEquals(eur(1_000) to pln(-4_270), rode.origin!!.share to rode.amount)
        // 20 € of his less 10 € of mine.
        assertEquals(eur(1_000), listOf(ate, rode).beforeConversion())
        // Between the two of them it stays in the purchase's currency.
        assertNull(plan.parts(anna, vadym).beforeConversion())

        val typed = planner.plan(listOf(dinner), mapOf(3L to SplitDraft(ShareRule.Equal, listOf(share(anna, recorded = Recorded.Typed(pln(9_000), eur(3_000)))))))
        val part = typed.parts(anna, null).single()
        assertNull(part.origin!!.rate)
        assertEquals(eur(3_000) to pln(9_000), part.origin!!.share to part.amount)
        assertEquals(eur(3_000), listOf(part).beforeConversion())
        // With a part that was in the debt's currency already there is no one amount to name.
        assertNull(planner.plan(listOf(auchan, dinner)).parts(anna, null).beforeConversion())
    }

    @Test
    fun `without a rate the line is still explained`() {
        val plan = EventSplitPlanner(people, RateTable.EMPTY).plan(listOf(mine(3, eur(5_000))))
        val part = plan.parts(anna, null).single()
        assertEquals(eur(1_000) to eur(1_000), part.amount to part.origin!!.share)
    }

    @Test
    fun `a written split is explained like the planned one`() {
        val plan = planner.plan(listOf(auchan, pizza))
        val written = splitNewYear()
        val reasons = written.owedReasons()
        assertEquals(plan.owed.map { it.key }, written.owed().map { it.key })
        plan.owed.zip(written.owed()).forEach { (planned, line) -> assertEquals(plan.reasons.partsOf(planned).map { it.amount to it.origin }, reasons.partsOf(line).map { it.amount to it.origin }) }
    }

    @Test
    fun `a saved share that no longer follows its rule is only an amount`() {
        // Denys' debt was deleted since, and his third became mine.
        val split = ExpenseSplit(pln(30_000), pln(20_000), ShareRule.Equal, listOf(ExpenseShare(anna.account!!, pln(10_000), pln(10_000), ShareRule.Equal, null)))
        val part = EventFixture.event(listOf(mine(1, pln(30_000), split = split))).owedReasons().single()
        assertEquals(ShareRule.exact("100", pln(30_000)), part.origin!!.rule)
    }

    @Test
    fun `a rate that doesn't give the saved amount isn't shown`() {
        val olga = EventPerson(5, "Olga", null, account(15, "Olga", currency = EUR))
        val rate = Recorded.AtRate(PLN, "0.2342".toBigDecimal(), LocalDate.of(2026, 12, 23))
        fun reason(recorded: Money) = EventFixture.event(
            listOf(mine(1, pln(10_000), split = ExpenseSplit(pln(10_000), pln(5_000), ShareRule.Equal, listOf(ExpenseShare(olga.account!!, pln(5_000), recorded, ShareRule.Equal, rate))))),
            listOf(olga),
        ).owedReasons().single()
        assertEquals(rate, reason(eur(1_171)).origin!!.rate)
        assertNull(reason(eur(1_300)).origin!!.rate)
    }

    @Test
    fun `an expense changed on its own since is explained without a rule`() {
        val event = splitNewYear()
        val changed = event.copy(purchases = event.purchases.map { if (it is TheirPurchase) it.copy(expense = EventFixture.expense(9, pln(3_000), from = vadym.account!!)) else it })
        fun myPart(event: Event) = event.owedReasons().single { it.owed.from == null }
        assertNotNull(myPart(event).origin)
        assertEquals(pln(3_000) to null, myPart(changed).run { owed.amount to origin })
    }

    @Test
    fun `everybody who only is a name is explained too`() = assertEquals(pln(6_000), planner.plan(listOf(auchan)).parts(max, null).single().amount)
}
