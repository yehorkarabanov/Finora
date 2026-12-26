package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.EUR
import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.eur
import com.yehor.finora.domain.event.EventFixture.lines
import com.yehor.finora.domain.event.EventFixture.maxInDebt
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.splitNewYear
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** From the split to the last repayment: 300 I paid and 120 Vadym paid, for the five of us. */
class EventSettleTest {
    private val event = splitNewYear()

    private fun paidBack(from: EventPerson?, to: EventPerson?, minor: Long, move: Boolean = false) =
        EventTransfer(minor, from, to, pln(minor), pln(minor), 0, move)

    private fun Event.with(vararg more: EventTransfer) = copy(transfers = transfers + more)

    /** What my accounts would say: everybody's lines with me, by name. */
    private fun Event.debts() = owed().filter { it.isMine }.associate { it.person!!.name to if (it.to == null) it.amount.amountMinor else -it.amount.amountMinor }

    @Test
    fun `everyone owes whoever paid`() = assertEquals(
        listOf(
            "Vadym → me 36.00 PLN", "Anna → me 60.00 PLN", "Denys → me 60.00 PLN", "Max → me 60.00 PLN",
            "Anna → Vadym 24.00 PLN", "Denys → Vadym 24.00 PLN", "Max → Vadym 24.00 PLN",
        ),
        event.owed().lines(),
    )

    @Test
    fun `four payments do instead of seven`() {
        val fewest = event.withFewestTransfers()
        assertEquals(
            listOf("Anna → me 84.00 PLN", "Denys → me 84.00 PLN", "Max → me 48.00 PLN", "Max → Vadym 36.00 PLN"),
            fewest.owed().sortedBy { !it.isMine }.lines(),
        )
        // What they owe me together is the same as before.
        assertEquals(event.debts().values.sum(), fewest.debts().values.sum())
        assertEquals(event.owed(), fewest.withoutMoves().owed())
        // Folding twice changes nothing.
        assertEquals(fewest.owed(), fewest.withFewestTransfers().owed())
    }

    @Test
    fun `the moves turn the debts there are into the folded ones`() {
        val after = event.debts().toMutableMap()
        event.debtMoves().forEach { (from, to, amount) ->
            after.merge(from.name, -amount.amountMinor, Long::plus)
            after.merge(to.name, amount.amountMinor, Long::plus)
        }
        assertEquals(event.withFewestTransfers().debts(), after.filterValues { it != 0L })
    }

    @Test
    fun `nothing is moved when it saves nothing`() {
        val alone = event.copy(purchases = event.purchases.filterIsInstance<MyPurchase>())
        assertEquals(emptyList<DebtMove>(), alone.debtMoves())
        assertEquals(alone.owed(), alone.withFewestTransfers().owed())
    }

    @Test
    fun `whoever can't take a debt keeps their lines`() {
        // Vadym's debt is archived, so nothing of his can be moved: his line and those between him and the others stay.
        val archived = vadym.copy(account = vadym.account!!.copy(status = AccountStatus.ARCHIVED))
        val people = listOf(archived, anna, denys, maxInDebt)
        val before = splitNewYear(people)
        assertEquals(emptyList<DebtMove>(), before.debtMoves())
        assertEquals(before.owed(), before.withFewestTransfers().owed())
        // The same for a debt in euros: euros and złoty are never added together.
        val abroad = anna.copy(account = account(12, "Anna", currency = EUR))
        val mixed = splitNewYear(listOf(vadym, abroad, denys, maxInDebt)).withFewestTransfers()
        assertEquals(Owed(abroad, null, eur(6_000)), mixed.owed().first { it.person?.id == abroad.id && it.isMine })
        assertTrue(mixed.transfers.none { it.from == abroad || it.to == abroad })
    }

    @Test
    fun `money that comes back makes the line smaller`() {
        val part = event.with(paidBack(anna, null, 2_500))
        assertEquals("Anna → me 35.00 PLN", part.owed().lines()[1])
        val all = part.with(paidBack(anna, null, 3_500))
        assertFalse(all.owed().any { it.from == anna && it.isMine })
        // Too much: now it is me who owes.
        assertTrue("me → Anna 5.00 PLN" in all.with(paidBack(anna, null, 500)).owed().lines())
        assertTrue("me → Vadym 4.00 PLN" in event.with(paidBack(vadym, null, 4_000)).owed().lines())
        // Paid by me, it is the other way round.
        assertTrue("Vadym → me 46.00 PLN" in event.with(paidBack(null, vadym, 1_000)).owed().lines())
    }

    @Test
    fun `an event is settled when nothing is open between me and anybody`() {
        val debts = mapOf(11L to pln(3_600), 12L to pln(6_000), 13L to pln(6_000), 14L to pln(6_000))
        assertFalse(event.isSettled(debts::get))
        assertEquals(event.owed().filter { it.isMine }, event.openLines(debts::get))
        val paid = event.with(paidBack(vadym, null, 3_600), paidBack(anna, null, 6_000), paidBack(denys, null, 6_000), paidBack(maxInDebt, null, 6_000))
        // What the others owe Vadym is between them.
        assertTrue(paid.isSettled(debts::get))
        assertFalse(paid.copy(purchases = paid.purchases + mine(5, pln(100))).isSettled(debts::get))
    }

    @Test
    fun `a repayment that knows nothing about the event counts once the whole debt is smaller`() {
        val line = Owed(anna, null, pln(6_000))
        assertEquals(pln(6_000), line.open(pln(26_000)))
        assertEquals(pln(1_000), line.open(pln(1_000)))
        assertEquals(pln(0), line.open(pln(-500)))
        assertEquals(pln(6_000), line.open(null))
        assertEquals(pln(6_000), line.open(eur(100)))
        assertEquals(pln(500), Owed(null, anna, pln(6_000)).open(pln(-500)))
        // Nobody's account knows what others owe each other.
        assertEquals(pln(6_000), Owed(anna, vadym, pln(6_000)).open(pln(0)))
        assertTrue(event.isSettled { pln(0) })
    }

    @Test
    fun `a line can be explained`() {
        val moved = event.withFewestTransfers().with(paidBack(anna, null, 1_000))
        fun reasons(event: Event, name: String) = event.owed().first { it.isMine && it.person?.name == name }.let { line -> line.amount to event.reasonsFor(line).map { it.first } }
        assertEquals(pln(3_600) to listOf(pln(6_000), pln(-2_400)), reasons(event, "Vadym"))
        val (amount, parts) = reasons(moved, "Anna")
        assertEquals(pln(7_400), amount)
        assertEquals(amount, parts.reduce(Money::plus))
        assertEquals(3, parts.size)
    }

    @Test
    fun `who paid and who had what`() {
        val balances = event.balances()
        assertEquals(listOf("me", "Vadym", "Anna", "Denys", "Max"), balances.map { it.person?.name ?: "me" })
        assertEquals(listOf(21_600L, 3_600L, -8_400L, -8_400L, -8_400L), balances.map { it.difference.amountMinor })
        assertEquals(0L, balances.sumOf { it.difference.amountMinor })
        assertEquals(listOf(pln(8_400)), event.myPart)
        // Paying back is not a part of it.
        assertEquals(balances, event.with(paidBack(anna, null, 8_400)).balances())
        assertEquals(emptyList<EventBalance>(), EventFixture.event().balances())
    }
}
