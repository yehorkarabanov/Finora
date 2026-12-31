package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.EUR
import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.eur
import com.yehor.finora.domain.event.EventFixture.event
import com.yehor.finora.domain.event.EventFixture.expense
import com.yehor.finora.domain.event.EventFixture.lines
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.event.SettleRoutes.Companion.ME
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The New Year of the spec: I paid 300, Vadym 200 and Anna 100, everything for the five of us. */
class SettleRoutesTest {
    private val igor = EventPerson(5, "Igor", null, account(15, "Igor"))
    private val everybody = listOf(vadym, igor, denys, anna)

    /** [payer] (null is me) paid [each] for every one of [people] and for themselves. */
    private fun paid(id: Long, payer: EventPerson?, each: Money, people: List<EventPerson>): EventPurchase {
        if (payer == null) {
            val shares = people.map { ExpenseShare(it.account!!, each, each, ShareRule.Equal, null) }
            val total = each * (people.size + 1L)
            return mine(id, total, split = ExpenseSplit(total, each, ShareRule.Equal, shares))
        }
        val split = PurchaseSplit(each, ShareRule.Equal, people.map { PersonShare(it, each, ShareRule.Equal) })
        return theirs(id, payer, each * (people.size + 1L), split = split, expense = expense(id + 100, each, from = payer.account!!))
    }

    private fun newYear(people: List<EventPerson> = everybody): Event = event(
        listOf(paid(1, null, pln(6_000), people), paid(2, people[0], pln(4_000), people), paid(3, people[3], pln(2_000), people)),
        people,
    )

    private fun Event.via(vararg ways: Pair<EventPerson?, EventPerson?>): Event =
        copy(routes = ways.fold(SettleRoutes()) { routes, (who, through) -> routes.with(who?.id ?: ME, through?.id ?: ME) })

    private fun Event.settled(debtOf: DebtOf = { null }) = resettled(debtOf).first

    /** Everybody's sum of what they are owed and owe, me included. */
    private fun Event.sums(): Map<Long, Long> = buildMap {
        owed().forEach {
            merge(it.toId, it.amount.amountMinor, Long::plus)
            merge(it.fromId, -it.amount.amountMinor, Long::plus)
        }
    }.filterValues { it != 0L }

    private fun Event.myDebts(): Map<Long, Long> =
        owed().filter { it.isMine }.associate { it.person!!.id to if (it.to == null) it.amount.amountMinor else -it.amount.amountMinor }

    private fun EventTransfer.paidBack() = copy(isMove = false)

    @Test
    fun `whoever only passes debts on can leave the event`() {
        val kate = EventPerson(6, "Kate", null, account(16, "Kate"))
        val event = newYear().copy(people = everybody + kate).via(anna to kate, kate to null).settled()
        assertTrue(event.transfers.any { it.to == kate || it.from == kate })
        assertEquals(everybody.map { it.id }.toSet(), event.busyPeople)
        // Money that really came back keeps them in it.
        assertTrue(kate.id in event.copy(transfers = event.transfers.map { it.paidBack() }).busyPeople)
    }

    @Test
    fun `what goes through somebody is not what the fewest payments fold`() {
        val none: DebtOf = { null }
        val routed = newYear().via(anna to vadym, igor to vadym, denys to vadym).settled()
        assertTrue(routed.transfers.any { it.isMove })
        assertFalse(routed.isFolded(none))
        // Everything goes through Vadym already, so there is nothing left to fold.
        assertFalse(routed.withFewestTransfers().first.isFolded(none))
        assertTrue(newYear().withFewestTransfers().first.isFolded(none))
        assertEquals(9, routed.paymentsAlong(SettleRoutes(), none))
        assertEquals(4, routed.paymentsAlong(routed.routes, none))
    }

    @Test
    fun `everybody directly`() = assertEquals(
        listOf(
            "Vadym → me 20.00 PLN", "Igor → me 60.00 PLN", "Denys → me 60.00 PLN", "Anna → me 40.00 PLN",
            "Igor → Vadym 40.00 PLN", "Denys → Vadym 40.00 PLN", "Anna → Vadym 20.00 PLN", "Igor → Anna 20.00 PLN", "Denys → Anna 20.00 PLN",
        ),
        newYear().owed().lines(),
    )

    @Test
    fun `Igor through me`() {
        val event = newYear().via(igor to null).settled()
        assertEquals(
            setOf(
                "me → Vadym 20.00 PLN", "Igor → me 120.00 PLN", "Denys → me 60.00 PLN", "Anna → me 20.00 PLN",
                "Denys → Vadym 40.00 PLN", "Anna → Vadym 20.00 PLN", "Denys → Anna 20.00 PLN",
            ),
            event.owed().lines().toSet(),
        )
        // What he owed Vadym and Anna is now what I owe them and he owes me.
        assertEquals(setOf(Triple(vadym, igor, pln(4_000)), Triple(anna, igor, pln(2_000))), event.transfers.map { Triple(it.from, it.to, it.sent) }.toSet())
    }

    @Test
    fun `a ladder leaves everybody one line`() {
        val event = newYear().via(anna to denys, denys to vadym, igor to null).settled()
        assertEquals(
            setOf("Igor → me 120.00 PLN", "Vadym → me 60.00 PLN", "Denys → Vadym 140.00 PLN", "Anna → Denys 20.00 PLN"),
            event.owed().lines().toSet(),
        )
        assertEquals(4, event.payments { null })
        assertEquals(newYear().sums(), event.sums())
    }

    @Test
    fun `I can settle through somebody as well`() {
        val event = newYear().via(null to vadym).settled()
        assertEquals(listOf("Vadym → me 180.00 PLN"), event.owed().filter { it.isMine }.lines())
        assertEquals(newYear().sums(), event.sums())
    }

    @Test
    fun `directly brings everything back`() {
        val event = newYear().via(anna to denys, igor to null).settled()
        assertEquals(newYear().owed().toSet(), event.copy(routes = SettleRoutes()).settled().owed().toSet())
        assertEquals(newYear().owed().toSet(), event.withoutMoves().owed().toSet())
        assertEquals("twice changes nothing", event.owed(), event.settled().owed())
    }

    @Test
    fun `a line is still explained by what it is made of`() {
        val event = newYear().via(igor to null).settled()
        val line = event.owed().first { it.from == igor }
        assertEquals(listOf(6_000L, 4_000L, 2_000L), event.owedReasons().partsOf(line).map { it.amount.amountMinor })
    }

    @Test
    fun `the fewest payments leave alone whoever was moved by hand`() {
        val event = newYear().via(anna to denys).copy(fewestTransfers = true).settled()
        assertEquals(listOf("Anna → Denys 20.00 PLN"), event.owed().filter { it.from == anna || it.to == anna }.lines())
        assertEquals(newYear().sums(), event.sums())
        assertTrue(event.owed().size < newYear().via(anna to denys).settled().owed().size)
    }

    @Test
    fun `what came back is not moved again`() {
        val debts = mapOf(11L to pln(2_000), 12L to pln(0), 13L to pln(6_000), 15L to pln(6_000))
        // Anna has given me her 40 without a word about the event: Denys doesn't owe it to me now.
        val event = newYear().via(anna to denys).settled(debts::get)
        assertEquals(6_000L, event.myDebts()[denys.id])
        // Within the event: Igor gave back all of his 120, and nothing of it comes again with the next purchase.
        val back = EventTransfer(50, igor, null, pln(12_000), pln(12_000), 0)
        val paid = newYear().via(igor to null).settled().let { it.copy(transfers = it.transfers + back) }
        assertEquals(null, paid.myDebts()[igor.id])
        assertEquals(null, paid.settled().myDebts()[igor.id])
    }

    @Test
    fun `what can't be moved stays, and everybody's sum with it`() {
        val archived = vadym.copy(account = vadym.account!!.copy(status = AccountStatus.ARCHIVED))
        val people = listOf(archived, igor, denys, anna)
        val event = newYear(people).via(igor to null, denys to archived).settled()
        assertEquals("Vadym's debt can't be written to", 2_000L, event.myDebts()[archived.id])
        assertTrue(event.transfers.none { it.from == archived || it.to == archived })
        assertEquals(newYear(people).sums(), event.sums())
    }

    @Test
    fun `a debt in another currency keeps its lines, and the way still goes through it`() {
        val abroad = igor.copy(account = account(15, "Igor", currency = EUR))
        val event = event(listOf(paid(1, null, pln(6_000), listOf(vadym, denys)), paid(2, null, eur(1_000), listOf(abroad))), listOf(vadym, abroad, denys))
            .via(abroad to vadym, denys to abroad).settled()
        assertEquals(setOf("Vadym → me 120.00 PLN", "Igor → me 10.00 EUR", "Denys → Igor 60.00 PLN", "Igor → Vadym 60.00 PLN"), event.owed().lines().toSet())
        assertEquals(listOf(Triple(denys, vadym, pln(6_000))), event.transfers.map { Triple(it.from, it.to, it.sent) })
    }

    @Test
    fun `no choice closes a circle`() {
        val routes = SettleRoutes().with(anna.id, denys.id).with(denys.id, vadym.id)
        val all = listOf(ME) + everybody.map { it.id }
        assertEquals(listOf(ME, igor.id), routes.choices(vadym.id, all))
        assertEquals(listOf(ME, vadym.id, igor.id, denys.id), routes.choices(anna.id, all).sortedBy(all::indexOf))
        assertThrows(IllegalArgumentException::class.java) { routes.with(vadym.id, anna.id) }
        assertThrows(IllegalArgumentException::class.java) { routes.with(anna.id, anna.id) }
        assertEquals(SettleRoutes(mapOf(denys.id to vadym.id)), routes.with(anna.id, null))
    }

    /** Whatever was bought and chosen: nobody's sum changes, and whoever settles through somebody has one line up. */
    @Test
    fun `random events`() {
        val random = Random(29)
        val people = everybody + EventPerson(6, "Max", null, account(16, "Max")) + EventPerson(7, "Oleh", null, account(17, "Oleh"))
        repeat(1_000) { round ->
            val purchases = List(random.nextInt(1, 6)) { i ->
                paid(i + 1L, (people + null).random(random), pln(random.nextLong(1, 9_999)), people.shuffled(random).take(random.nextInt(1, 7)))
            }
            val before = event(purchases, people)
            val order = (people.map { it.id } + ME).shuffled(random)
            val routes = order.drop(1).fold(SettleRoutes()) { routes, who ->
                if (random.nextBoolean()) routes.with(who, order.take(order.indexOf(who)).random(random)) else routes
            }
            val after = before.copy(routes = routes, fewestTransfers = random.nextBoolean()).settled()
            val about = "round $round, $routes"
            assertEquals(about, before.sums(), after.sums())
            routes.through.forEach { (who, through) ->
                val below = routes.through.filterValues { it == who }.keys
                val others = after.owed().filter { who == it.fromId || who == it.toId }.map { if (it.fromId == who) it.toId else it.fromId }
                assertTrue(about, others.all { it == through || it in below })
            }
            // My accounts say the same: the debts there were, and the moves the app wrote.
            val written = before.myDebts().toMutableMap()
            after.transfers.filter { it.isMove }.map { it.paidBack() }.forEach { move ->
                written.merge(move.from!!.id, -move.sent.amountMinor, Long::plus)
                written.merge(move.to!!.id, move.received.amountMinor, Long::plus)
            }
            assertEquals(about, written.filterValues { it != 0L }, after.myDebts())
        }
    }
}
