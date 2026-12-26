package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.max
import com.yehor.finora.domain.event.EventFixture.people
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.save
import com.yehor.finora.domain.split.splitDraftFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchasePlanTest {
    private fun EventPurchase.after(vararg taps: EventPerson?): EventPurchase = taps.fold(this) { purchase, person ->
        val plan = purchase.toggled(person, people)
        when (purchase) {
            is MyPurchase -> purchase.copy(plan = plan)
            is TheirPurchase -> purchase.copy(plan = plan)
        }
    }

    private fun EventPurchase.names() = parties(people).filter { it.takesPart }.map { it.person?.name ?: "me" }
    private fun EventPurchase.shares() = parties(people).mapNotNull { it.share?.amountMinor }

    @Test
    fun `everybody shares it until somebody is chosen`() {
        assertEquals(listOf("me", "Vadym", "Anna", "Denys", "Max"), auchan.names())
        assertEquals(listOf("me", "Vadym", "Anna", "Denys", "Max"), pizza.names())
        assertEquals(List(5) { 6_000L }, auchan.shares())
        assertTrue(auchan.parties(people).isEverybody())
        assertEquals(equalSplit(auchan, people), auchan.draft(people))
    }

    @Test
    fun `a tap takes somebody out and puts them back`() {
        val taxi = auchan.after(anna, max)
        assertEquals(listOf("me", "Vadym", "Denys"), taxi.names())
        assertEquals(List(3) { 10_000L }, taxi.shares())
        // The same people as at the start are everybody again, so whoever joins the event later is among them.
        assertNull(taxi.after(max, anna).plan)
    }

    @Test
    fun `I can leave my own purchase, but not when nobody else is left`() {
        val gift = auchan.after(null)
        assertEquals(listOf("Vadym", "Anna", "Denys", "Max"), gift.names())
        assertEquals(List(4) { 7_500L }, gift.shares())
        val alone = gift.after(vadym, anna, denys, max)
        assertEquals(PurchasePlan(null), alone.plan)
        assertEquals(listOf("me"), alone.names())
        assertEquals(listOf(30_000L), alone.shares())
        assertEquals(alone.plan, alone.after(null).plan)
        assertEquals(listOf("me", "Anna"), alone.after(anna).names())
    }

    @Test
    fun `in someone else's purchase the payer takes my place`() {
        assertEquals(listOf("Vadym", "Anna", "Denys", "Max"), pizza.after(null).names())
        assertEquals(listOf("me", "Anna", "Denys", "Max"), pizza.after(vadym).names())
        val his = pizza.after(null, anna, denys, max)
        assertEquals(listOf("Vadym"), his.names())
        assertEquals(PurchasePlan(null), his.plan)
    }

    @Test
    fun `exact shares show their amounts and are not simple`() {
        val drinks = SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.idOf(vadym), ShareRule.exact(pln(10_200), pln(30_000)))))
        val parties = auchan.copy(plan = PurchasePlan(drinks)).parties(people)
        assertEquals(listOf(19_800L, 10_200L), parties.mapNotNull { it.share?.amountMinor })
        assertFalse(drinks.isSimple())
        assertTrue(auchan.draft(people).isSimple())
        assertTrue((null as SplitDraft?).isSimple())
    }

    @Test
    fun `whoever left the event is out of its plans`() {
        val planned = auchan.after(max)
        assertEquals(listOf("me", "Vadym", "Denys"), planned.parties(people - anna - max).filter { it.takesPart }.map { it.person?.name ?: "me" })
    }

    @Test
    fun `a plan is stored as text`() {
        val plan = requireNotNull(pizza.after(null).plan?.draft)
        assertEquals(plan, splitDraftFrom(plan.save()))
    }
}
