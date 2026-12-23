package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.eur
import com.yehor.finora.domain.event.EventFixture.event
import com.yehor.finora.domain.event.EventFixture.expense
import com.yehor.finora.domain.event.EventFixture.lines
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventTest {
    private fun shares(total: Money, mine: Long, vararg shares: Pair<EventPerson, Long>) = ExpenseSplit(
        total, Money(mine, total.currency), ShareRule.Equal,
        shares.map { (person, minor) -> ExpenseShare(person.account!!, Money(minor, total.currency), Money(minor, total.currency), ShareRule.Equal, null) },
    )

    private val splitAuchan = mine(1, pln(30_000), split = shares(pln(30_000), 10_000, vadym to 10_000L, anna to 10_000L))
    private val pizzaSplit = PurchaseSplit(
        pln(4_000), ShareRule.Equal, listOf(PersonShare(vadym, pln(4_000), ShareRule.Equal), PersonShare(anna, pln(4_000), ShareRule.Equal)),
    )
    private val splitPizza = theirs(2, vadym, pln(12_000), split = pizzaSplit, expense = expense(9, pln(4_000), from = vadym.account!!))

    @Test
    fun `state follows the purchases`() {
        assertEquals(EventState.EMPTY, event(emptyList()).state)
        assertEquals(EventState.NOT_SPLIT, event().state)
        assertEquals(EventState.PARTLY_SPLIT, event(listOf(splitAuchan, pizza)).state)
        assertEquals(EventState.SPLIT, event(listOf(splitAuchan, splitPizza)).state)
        assertTrue(event(emptyList()).isOpen)
        assertFalse(event(listOf(mine(1, pln(100), onlyMine = true))).isOpen)
    }

    @Test
    fun `a split draft whose expense was deleted is a draft again`() {
        assertEquals(pln(4_000), splitPizza.myShare)
        assertNull(splitPizza.copy(expense = null).myShare)
        // Without a share of mine there never was an expense.
        assertEquals(pln(0), theirs(2, vadym, pln(12_000), split = pizzaSplit.copy(mine = pln(0))).myShare)
    }

    @Test
    fun `one person's debts are set off`() {
        assertEquals(listOf("Vadym → me 60.00 PLN", "Anna → me 100.00 PLN", "Anna → Vadym 40.00 PLN"), event(listOf(splitAuchan, splitPizza)).owed().lines())
        assertEquals(emptyList<Owed>(), event().owed())
    }

    @Test
    fun `the result follows an expense that was edited elsewhere`() {
        val more = splitPizza.copy(expense = expense(9, pln(11_000), from = vadym.account!!))
        assertEquals("me → Vadym 10.00 PLN", event(listOf(splitAuchan, more)).owed().lines().first())
        // Paid from my card instead: I don't owe Vadym for it any more.
        val paid = splitPizza.copy(expense = expense(9, pln(4_000)))
        assertEquals(listOf("Anna → Vadym 40.00 PLN"), event(listOf(paid)).owed().lines())
    }

    @Test
    fun `someone outside the event can have a share`() {
        val igor = account(30, "Igor")
        val split = ExpenseSplit(pln(200), pln(100), ShareRule.Equal, listOf(ExpenseShare(igor, pln(100), pln(100), ShareRule.Equal, null)))
        assertEquals(listOf("Igor → me 1.00 PLN"), event(listOf(mine(1, pln(200), split = split))).owed().lines())
    }

    @Test
    fun `equal debts leave no line and currencies are not mixed`() {
        val list = listOf(
            Owed(anna, vadym, pln(500)), Owed(vadym, anna, pln(500)),
            Owed(anna, vadym, eur(300)), Owed(vadym, anna, pln(200)),
            Owed(denys, null, pln(100)), Owed(null, denys, pln(400)),
        )
        assertEquals(listOf("me → Denys 3.00 PLN", "Vadym → Anna 2.00 PLN", "Anna → Vadym 3.00 EUR"), list.netted().lines())
    }

    @Test
    fun `who can be removed`() {
        assertEquals(setOf(vadym.id), event().busyPeople)
        assertEquals(setOf(vadym.id, anna.id), event(listOf(splitAuchan, splitPizza)).busyPeople)
        // A share in my own purchase counts as well; one of a split that no longer counts doesn't.
        assertEquals(setOf(vadym.id, anna.id), event(listOf(splitAuchan)).busyPeople)
        assertEquals(setOf(vadym.id), event(listOf(splitPizza.copy(expense = null))).busyPeople)
    }

    @Test
    fun `what a converted share took from the debt stays when it is split again`() {
        val rate = Recorded.AtRate(EventFixture.EUR, "4.27".toBigDecimal(), java.time.LocalDate.of(2026, 12, 23))
        val split = PurchaseSplit(eur(500), ShareRule.Equal, listOf(PersonShare(vadym, eur(1_000), ShareRule.Equal)), rate)
        val taxi = theirs(3, vadym, eur(1_500), split = split, expense = expense(9, pln(2_135), from = vadym.account!!))
        assertEquals(rate, taxi.toDraft()?.people?.single()?.recorded)
        // Changed in the expense since, or typed by hand: then the amount itself stays.
        val typed = taxi.copy(expense = expense(9, pln(2_200), from = vadym.account!!))
        assertEquals(Recorded.Typed(pln(2_200), eur(500)), typed.toDraft()?.people?.single()?.recorded)
        assertEquals(eur(500), typed.myShare)
    }

    @Test
    fun `my share is what the expense says now`() {
        assertEquals(pln(3_000), splitPizza.copy(expense = expense(9, pln(3_000), from = vadym.account!!)).myShare)
    }

    @Test
    fun `totals per currency`() {
        assertEquals(listOf(pln(42_000), eur(700)), event(listOf(mine(5, eur(700)), auchan, pizza)).totals)
    }

    @Test
    fun `a split draft is set as it was`() {
        assertEquals(
            SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME), SplitPerson(EventParty.idOf(anna)))),
            splitPizza.toDraft(),
        )
    }
}
