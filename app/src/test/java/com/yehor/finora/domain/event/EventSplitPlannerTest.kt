package com.yehor.finora.domain.event

import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.event.EventFixture.EUR
import com.yehor.finora.domain.event.EventFixture.PLN
import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.eur
import com.yehor.finora.domain.event.EventFixture.lines
import com.yehor.finora.domain.event.EventFixture.max
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.people
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.rates
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventSplitPlannerTest {
    private val planner = EventSplitPlanner(people, rates)

    private fun share(person: EventPerson, rule: ShareRule = ShareRule.Equal) = SplitPerson(EventParty.idOf(person), rule)
    private fun me(rule: ShareRule = ShareRule.Equal) = SplitPerson(EventParty.ME, rule)

    @Test
    fun `new year splits as in the spec`() {
        val plan = planner.plan(listOf(auchan, pizza))
        assertTrue(plan.isReady)
        assertEquals(listOf(pln(6_000), pln(2_400)), plan.purchases.map { it.mine })
        assertEquals(
            listOf(
                "Vadym → me 36.00 PLN", "Anna → me 60.00 PLN", "Denys → me 60.00 PLN", "Max → me 60.00 PLN",
                "Anna → Vadym 24.00 PLN", "Denys → Vadym 24.00 PLN", "Max → Vadym 24.00 PLN",
            ),
            plan.owed.lines(),
        )
        // Max had no debt; it is created in the currency of the purchase.
        assertEquals(mapOf(max.id to PLN), plan.newDebts)

        val (mine, theirs) = plan.writes()
        mine as MyPurchaseWrite
        assertEquals(6_000L, mine.split?.myShareMinor)
        assertEquals(people.map { EventParty.idOf(it) }, mine.split?.shares?.map { it.accountId })
        theirs as TheirPurchaseWrite
        assertEquals(2_400L, theirs.myShareMinor)
        assertEquals(2_400L, theirs.recordedMinor)
        assertEquals(EventFixture.food.id, theirs.categoryId)
        assertEquals(listOf(vadym, anna, denys, max).map { it.id to 2_400L }, theirs.shares.map { it.personId to it.shareMinor })
    }

    @Test
    fun `leftover minor units go to whoever paid`() {
        val bought = theirs(3, vadym, pln(10_000))
        val plan = planner.plan(listOf(bought), mapOf(3L to SplitDraft(ShareRule.Equal, listOf(me(), share(anna)))))
        val write = plan.writes().single() as TheirPurchaseWrite
        assertEquals(3_333L, write.myShareMinor)
        assertEquals(listOf(vadym.id to 3_334L, anna.id to 3_333L), write.shares.map { it.personId to it.shareMinor })
    }

    @Test
    fun `what nobody took is the payer's own`() {
        val plan = planner.plan(listOf(pizza), mapOf(2L to SplitDraft(null, listOf(me(ShareRule.exact("50", pizza.total))))))
        val write = plan.writes().single() as TheirPurchaseWrite
        assertEquals(5_000L, write.myShareMinor)
        assertEquals(listOf(vadym.id to 7_000L), write.shares.map { it.personId to it.shareMinor })
        assertEquals(listOf("me → Vadym 50.00 PLN"), plan.owed.lines())
    }

    @Test
    fun `a purchase nobody shares is only its payer's`() {
        val plan = planner.plan(listOf(auchan, pizza), mapOf(1L to null, 2L to null))
        assertTrue(plan.isReady)
        assertEquals(listOf(pln(30_000), pln(0)), plan.purchases.map { it.mine })
        assertEquals(emptyList<Owed>(), plan.owed)
        assertEquals(MyPurchaseWrite(1, null), plan.writes()[0])
        val theirs = plan.writes()[1] as TheirPurchaseWrite
        assertEquals(0L, theirs.myShareMinor)
        assertEquals(0L, theirs.recordedMinor)
        assertNull(theirs.myRule)
        assertEquals(listOf(PersonShareWrite(vadym.id, 12_000, ShareRule.Equal)), theirs.shares)
    }

    @Test
    fun `my share of theirs needs a category, no share needs none`() {
        val pizza = theirs(2, vadym, pln(12_000), category = null)
        assertEquals(listOf(PlanProblem.CategoryMissing), planner.plan(listOf(pizza)).purchases.single().problems)
        assertTrue(planner.plan(listOf(pizza), categories = mapOf(2L to EventFixture.food)).isReady)
        val withoutMe = SplitDraft(ShareRule.Equal, listOf(share(anna)))
        val plan = planner.plan(listOf(pizza), mapOf(2L to withoutMe))
        assertTrue(plan.isReady)
        assertFalse(plan.purchases.single().needsCategory)
        assertEquals(listOf("Anna → Vadym 60.00 PLN"), plan.owed.lines())
    }

    @Test
    fun `shares in another currency are converted for debts and kept between others`() {
        val dinner = mine(3, eur(6_000))
        val taxi = theirs(4, vadym, eur(3_000))
        val split = mapOf(
            3L to SplitDraft(ShareRule.Equal, listOf(share(vadym), share(anna))),
            4L to SplitDraft(ShareRule.Equal, listOf(me(), share(anna))),
        )
        val plan = planner.plan(listOf(dinner, taxi), split)
        assertTrue(plan.isReady)
        // 20 € is 85.40 zł and my 10 € of the taxi is 42.70 zł, both on Vadym's debt in PLN.
        assertEquals(listOf("Vadym → me 42.70 PLN", "Anna → me 85.40 PLN", "Anna → Vadym 10.00 EUR"), plan.owed.lines())
        val taxiWrite = plan.writes()[1] as TheirPurchaseWrite
        assertEquals(1_000L, taxiWrite.myShareMinor)
        assertEquals(4_270L, taxiWrite.recordedMinor)

        val offline = EventSplitPlanner(people, RateTable.EMPTY).plan(listOf(dinner, taxi), split)
        assertEquals(listOf(PlanProblem.AmountMissing(vadym), PlanProblem.AmountMissing(anna)), offline.purchases[0].problems)
        assertEquals(listOf(PlanProblem.AmountMissing(null)), offline.purchases[1].problems)
    }

    @Test
    fun `a new debt takes the currency of the first purchase that needs it`() {
        val dinner = mine(5, eur(6_000))
        val lunch = mine(4, pln(4_000))
        val onlyMax = SplitDraft(ShareRule.Equal, listOf(share(max)))
        val plan = planner.plan(listOf(dinner, lunch), mapOf(5L to onlyMax, 4L to onlyMax))
        assertEquals(mapOf(max.id to PLN), plan.newDebts)
        assertEquals(listOf("Max → me 148.10 PLN"), plan.owed.lines())
        assertEquals(listOf(5L, 4L), plan.purchases.map { it.purchase.id })
        // Without a share there is no debt either.
        assertEquals(emptyMap<Long, Any>(), planner.plan(listOf(lunch), mapOf(4L to SplitDraft(ShareRule.Equal, listOf(share(max, ShareRule.exact("0", lunch.total)), share(anna))))).newDebts)
    }

    @Test
    fun `what can't be written is a problem`() {
        val archived = vadym.copy(account = account(11, "Vadym", status = AccountStatus.ARCHIVED))
        val changed = anna.copy(account = account(12, "Anna", AccountType.OTHER))
        val planner = EventSplitPlanner(listOf(archived, changed), rates)
        assertEquals(listOf(PlanProblem.DebtUnusable(archived), PlanProblem.DebtUnusable(changed)), planner.plan(listOf(auchan)).purchases.single().problems)
        // Between the two of them nothing is written to accounts, so their debts don't matter.
        val withoutMe = theirs(2, archived, pln(12_000))
        assertTrue(planner.plan(listOf(withoutMe), mapOf(2L to SplitDraft(ShareRule.Equal, listOf(share(changed))))).isReady)

        val fromDebt = mine(6, pln(1_000), from = account(20, "Old card"))
        assertEquals(listOf(PlanProblem.PaidFromDebt), this.planner.plan(listOf(fromDebt)).purchases.single().problems)
        val tooMuch = SplitDraft(null, listOf(share(anna, ShareRule.exact("400", auchan.total))))
        assertEquals(listOf(PlanProblem.TooMuch(pln(10_000))), this.planner.plan(listOf(auchan), mapOf(1L to tooMuch)).purchases.single().problems)
    }

    @Test
    fun `an amount typed for a debt of another currency is not written into this one`() {
        // Max's debt would be in EUR because of the dinner; without it, it is in PLN.
        val dinner = mine(3, eur(6_000))
        val taxi = mine(4, pln(10_000))
        val typed = SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.idOf(max), ShareRule.Equal, Recorded.Typed(eur(1_200), pln(5_000)))))
        val drafts = mapOf(3L to SplitDraft(ShareRule.Equal, listOf(share(max))), 4L to typed)
        assertEquals(eur(1_200), planner.plan(listOf(dinner, taxi), drafts).purchases[1].split!!.people.single().recorded)
        assertEquals(pln(5_000), planner.plan(listOf(taxi), drafts).purchases.single().split!!.people.single().recorded)
        val euroTaxi = mine(5, eur(5_000))
        assertEquals(listOf("Max → me 25.00 EUR"), planner.plan(listOf(euroTaxi), mapOf(5L to typed)).owed.lines())
    }

    @Test
    fun `a share I paid from my own account stays there`() {
        val split = PurchaseSplit(pln(6_000), ShareRule.Equal, listOf(PersonShare(vadym, pln(6_000), ShareRule.Equal)))
        val paid = theirs(2, vadym, pln(12_000), split = split, expense = EventFixture.expense(9, pln(6_000)))
        val plan = planner.plan(listOf(paid), mapOf(2L to paid.toDraft()))
        assertEquals(emptyList<Owed>(), plan.owed)
        assertEquals(6_000L, (plan.writes().single() as TheirPurchaseWrite).recordedMinor)
    }

    @Test
    fun `someone removed from the event is left out of a split`() {
        val plan = EventSplitPlanner(listOf(anna), rates).plan(listOf(auchan), mapOf(1L to SplitDraft(ShareRule.Equal, listOf(share(anna), share(denys)))))
        assertEquals(listOf("Anna → me 150.00 PLN"), plan.owed.lines())
    }

    @Test
    fun `an event alone is nothing to split`() {
        assertFalse(planner.plan(emptyList()).isReady)
        val alone = EventSplitPlanner(emptyList(), rates).plan(listOf(auchan))
        assertTrue(alone.isReady)
        assertEquals(MyPurchaseWrite(1, null), alone.writes().single())
        assertEquals(EUR, planner.currencyOf(EventParty.idOf(max), mine(7, eur(1)), emptyMap()))
    }
}
