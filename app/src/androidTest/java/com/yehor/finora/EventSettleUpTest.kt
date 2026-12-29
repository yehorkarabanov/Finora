package com.yehor.finora

import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.InvariantViolationException
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.PurchasePlan
import com.yehor.finora.domain.event.SettleRoutes
import com.yehor.finora.domain.event.SharedBy
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.draft
import com.yehor.finora.domain.event.isSettled
import com.yehor.finora.domain.event.openLines
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.event.parties
import com.yehor.finora.domain.event.toggled
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The New Year from who had what to the last repayment, over the real database: 300 I paid, 120 Vadym paid. */
class EventSettleUpTest {
    private val fixture = SplitFixture()
    private val events get() = fixture.events
    private var newYear = 0L
    private var auchan = 0L
    private var vadym = 0L
    private lateinit var before: Map<String, Long>

    @Before
    fun setUp() = runBlocking {
        fixture.december()
        with(fixture) {
            vadym = account("Vadym")
            newYear = events.create("New Year", listOf(person("Vadym", vadym), person("Anna", anna), person("Denys", denys), person("Max")))
            auchan = transactions.create(draft(30_000, day(10), text = "Auchan"))
            events.setEvent(auchan, newYear)
            events.savePurchase(newYear, null, TheirPurchaseDraft(payer(), pln(12_000), day(11), "Pizza", restaurants))
        }
        before = debts()
    }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend SplitFixture.() -> Unit) = runBlocking { fixture.block() }

    private fun person(name: String, account: Long? = null) = EventPersonDraft(null, name, 0xFF16A34A, account)

    private suspend fun event(): Event = requireNotNull(events.get(newYear))

    private suspend fun payer() = event().people.first().let { EventPersonDraft(it.id, it.name, 0, it.account?.id) }

    private suspend fun purchase(note: String): EventPurchase = event().purchases.first { it.note == note }

    private suspend fun splitAll() {
        val event = event()
        val plan = EventSplitPlanner(event.people, fixture.rates.observeTable().first())
            .plan(event.unsplit, event.unsplit.associate { it.id to it.draft(event.people) })
        events.split(newYear, plan.writes(), plan.newDebts)
    }

    /** Every debt by its person's name. */
    private suspend fun debts(): Map<String, Long> = fixture.accounts.getAccounts().filter { it.type.name == "DEBT" }.associate { it.name to fixture.balance(it.id) }

    /** What the event did to the debts. */
    private suspend fun changed(): Map<String, Long> = debts().mapValues { (name, now) -> now - (before[name] ?: 0) }.filterValues { it != 0L }

    private suspend fun lines() = event().owed().associate { "${it.from?.name ?: "me"} ${it.to?.name ?: "me"}" to it.amount.amountMinor }

    private suspend fun SplitFixture.payBack(name: String, minor: Long): Long {
        val debt = event().people.first { it.name == name }.account!!.id
        return operations.insertTransfer(TransferDraft(debt, main, minor, minor, null, day(20), null)).also { events.addTransfer(newYear, it) }
    }

    private suspend fun names(purchase: EventPurchase) = purchase.parties(event().people).filter { it.takesPart }.map { it.person?.name ?: "me" }

    @Test
    fun whoHadWhatIsRememberedAndTouchesNoAccount() = test {
        val people = event().people
        val pizza = purchase("Pizza")
        assertEquals(listOf("me", "Vadym", "Anna", "Denys", "Max"), names(pizza))
        events.savePlan(pizza.id, pizza.toggled(people.first { it.name == "Max" }, people))
        assertEquals(listOf("me", "Vadym", "Anna", "Denys"), names(purchase("Pizza")))
        assertEquals(before, debts())
        // Whoever joins now is among everybody, but not among those who were chosen.
        events.addPeople(newYear, listOf(person("Kate")))
        assertEquals(listOf("me", "Vadym", "Anna", "Denys"), names(purchase("Pizza")))
        assertEquals(6, names(purchase("Auchan")).size)
        splitAll()
        assertEquals(pln(3_000), purchase("Pizza").myShare)
        assertNull(purchase("Pizza").plan)
    }

    @Test
    fun aSplitThatIsTakenBackStillKnowsWhoHadWhat() = test {
        val people = event().people
        purchase("Pizza").let { events.savePlan(it.id, it.toggled(people.last(), people)) }
        purchase("Auchan").let { events.savePlan(it.id, it.toggled(null, people)) }
        splitAll()
        listOf("Pizza", "Auchan").forEach { events.takeBack(purchase(it).id) }
        assertEquals(before, debts() - "Max")
        assertEquals(listOf("me", "Vadym", "Anna", "Denys"), names(purchase("Pizza")))
        assertEquals(listOf("Vadym", "Anna", "Denys", "Max"), names(purchase("Auchan")))
        // Deleting the expense of a split draft does the same.
        splitAll()
        transactions.delete((purchase("Pizza") as TheirPurchase).expense!!.id)
        assertEquals(listOf("me", "Vadym", "Anna", "Denys"), names(purchase("Pizza")))
        assertFalse(purchase("Pizza").isSplit)
        // Renaming the event forgets the rest of that split, but not who had what.
        events.update(newYear, "Silvester", event().people.map { EventPersonDraft(it.id, it.name, 0, it.account?.id) })
        assertEquals(listOf("me", "Vadym", "Anna", "Denys"), names(purchase("Pizza")))
        // Everybody equally stays everybody, also after a split.
        events.savePlan(purchase("Pizza").id, null)
        splitAll()
        events.takeBack(purchase("Pizza").id)
        assertNull(purchase("Pizza").plan)
    }

    @Test
    fun theFormSaysWhoItIsFor() = test {
        val people = event().people
        fun draftOf(name: String) = people.first { it.name == name }.let { EventPersonDraft(it.id, it.name, 0, it.account?.id) }
        val taxi = TheirPurchaseDraft(draftOf("Anna"), pln(3_000), day(12), "Taxi", transport, SharedBy.Only(listOf(null, draftOf("Anna"))))
        val id = events.savePurchase(newYear, null, taxi)
        assertEquals(listOf("me", "Anna"), names(purchase("Taxi")))
        // Another amount keeps the people; another payer without a word about them is everybody again.
        events.savePurchase(newYear, id, taxi.copy(total = pln(4_000), sharedBy = SharedBy.AsBefore))
        assertEquals(listOf("me", "Anna"), names(purchase("Taxi")))
        events.savePurchase(newYear, id, taxi.copy(sharedBy = SharedBy.Everybody))
        assertNull(purchase("Taxi").plan)
        events.savePurchase(newYear, id, taxi.copy(sharedBy = SharedBy.Only(listOf(draftOf("Anna")))))
        assertEquals(PurchasePlan(null), purchase("Taxi").plan)
        // Someone new, both as the one who paid and as one of those who shared it.
        events.savePurchase(newYear, id, taxi.copy(payer = person("Kate"), sharedBy = SharedBy.Only(listOf(null, person("Kate")))))
        assertEquals(listOf("me", "Kate"), names(purchase("Taxi")))
        assertEquals(1, event().people.count { it.name == "Kate" })
    }

    @Test
    fun fewerTransfersMoveTheDebtsAndBack() = test {
        splitAll()
        val split = mapOf("Vadym" to 3_600L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L)
        assertEquals(split, changed())
        val spent = transactions.summarize(TransactionFilter())

        events.setFewestTransfers(newYear, true)
        assertEquals(mapOf("Anna" to 8_400L, "Denys" to 8_400L, "Max" to 4_800L), changed())
        assertEquals(mapOf("Anna me" to 8_400L, "Denys me" to 8_400L, "Max me" to 4_800L, "Max Vadym" to 3_600L), lines())
        // Moving a debt is neither an income nor an expense.
        assertEquals(spent.map { it.expense to it.income }, transactions.summarize(TransactionFilter()).map { it.expense to it.income })

        events.setFewestTransfers(newYear, false)
        assertEquals(split, changed())
        assertEquals(7, lines().size)
        assertEquals(emptyList<Any>(), event().transfers)
    }

    @Test
    fun aLaterSplitAndAnUndoneOneAreFoldedIn() = test {
        val event = event()
        val first = EventSplitPlanner(event.people, fixture.rates.observeTable().first()).plan(event.purchases.filter { it.note == "Auchan" })
        events.split(newYear, first.writes(), first.newDebts)
        events.setFewestTransfers(newYear, true)
        // Everybody owes me alone: there is nothing to fold yet, but the switch stays on.
        assertEquals(emptyList<Any>(), event().transfers)
        assertTrue(event().fewestTransfers)
        splitAll()
        assertEquals(mapOf("Anna" to 8_400L, "Denys" to 8_400L, "Max" to 4_800L), changed())
        events.takeBack(purchase("Pizza").id)
        assertEquals(mapOf("Vadym" to 6_000L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
    }

    @Test
    fun moneyComesBackInPartsUntilTheEventIsSettled() = test {
        splitAll()
        events.setFewestTransfers(newYear, true)
        val first = payBack("Anna", 5_000)
        assertEquals(3_400L, lines()["Anna me"])
        payBack("Anna", 3_400)
        assertNull(lines()["Anna me"])
        assertEquals(before["Anna"], debts()["Anna"])
        // Whoever paid something back stays in the event, even without a share.
        assertTrue(event().people.first { it.name == "Anna" }.id in event().busyPeople)
        // Deleted in the history like any transfer, it is open again.
        transactions.delete(first)
        assertEquals(5_000L, lines()["Anna me"])
        payBack("Anna", 5_000)
        payBack("Denys", 8_400)
        val debts = fixture.accounts.getAccounts().associate { it.id to pln(fixture.balance(it.id)) }
        assertEquals(listOf("Max"), event().openLines(debts::get).map { it.person!!.name })
        assertFalse(event().isSettled(debts::get))
        payBack("Max", 4_800)
        val after = fixture.accounts.getAccounts().associate { it.id to pln(fixture.balance(it.id)) }
        assertTrue(event().isSettled(after::get))
        assertEquals(before + ("Max" to 0L), debts())
    }

    /** Everything between me and the people of the event, as the event has it. */
    private suspend fun mine(): Map<String, Long> =
        event().owed().filter { it.isMine }.associate { it.person!!.name to if (it.to == null) it.amount.amountMinor else -it.amount.amountMinor }

    private suspend fun SplitFixture.outside(name: String, minor: Long): Long {
        val debt = event().people.first { it.name == name }.account!!.id
        return operations.insertTransfer(TransferDraft(debt, main, minor, minor, null, day(20), null))
    }

    @Test
    fun whatCameBackOutsideTheEventIsNotMoved() = test {
        splitAll()
        // Vadym pays without a word about the event: nothing is left of his 36, and he is still to get 72 from the others.
        outside("Vadym", 3_600)
        events.setFewestTransfers(newYear, true)
        assertEquals(mapOf("Anna" to 8_400L, "Denys" to 8_400L, "Max" to 1_200L), changed())
        assertEquals(7_200L, lines()["Max Vadym"])
        events.setFewestTransfers(newYear, false)
        assertEquals(mapOf("Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
    }

    @Test
    fun someoneWithoutADebtGetsOneInASingleCurrency() = test {
        rate("EUR", "PLN", "4.27")
        val igor = account("Igor", "EUR")
        events.addPeople(newYear, listOf(person("Igor", igor)))
        val people = event().people.associateBy { it.name }
        fun draftOf(name: String) = people.getValue(name).let { EventPersonDraft(it.id, it.name, 0, it.account?.id) }
        // Max is only a name, and he had a part in what was paid in złoty and in what was paid in euros.
        listOf("Vadym" to pln(4_800), "Igor" to SplitFixture.eur(3_000)).forEach { (payer, total) ->
            events.savePurchase(newYear, null, TheirPurchaseDraft(draftOf(payer), total, day(12), "By $payer", restaurants, SharedBy.Only(listOf(null, draftOf("Max")))))
        }
        listOf("Pizza", "Auchan").forEach { note -> purchase(note).let { events.savePlan(it.id, PurchasePlan(null)) } }
        splitAll()
        events.setFewestTransfers(newYear, true)
        assertEquals(changed().filterKeys { it != "Igor" }, mine().filterKeys { it != "Igor" })
        assertEquals("PLN", event().people.first { it.name == "Max" }.account?.currency?.code ?: "PLN")
    }

    @Test
    fun someoneOutsideOfTheEventKeepsTheirLineAndCanPayIt() = test {
        val oleg = account("Oleg")
        val dinner = transactions.create(draft(12_000, day(13), text = "Dinner", split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(oleg)))))
        events.setEvent(dinner, newYear)
        splitAll()
        events.setFewestTransfers(newYear, true)
        assertEquals(6_000L, balance(oleg))
        assertEquals(6_000L, lines()["Oleg me"])
        events.addTransfer(newYear, operations.insertTransfer(TransferDraft(oleg, main, 6_000, 6_000, null, day(20), null)))
        assertNull(lines()["Oleg me"])
    }

    @Test
    fun whateverHappensToAnExpenseTheMovesFollow() = test {
        splitAll()
        events.setFewestTransfers(newYear, true)
        // Deleted in the history, one after the other: nothing the event moved is left behind.
        transactions.delete((purchase("Pizza") as TheirPurchase).expense!!.id)
        assertEquals(mapOf("Vadym" to 6_000L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
        transactions.delete(auchan)
        assertEquals(emptyMap<String, Long>(), changed())
        assertEquals(emptyList<Any>(), event().transfers)
    }

    @Test
    fun anExpenseThatLeavesTheEventTakesItsPartOfTheMovesAlong() = test {
        splitAll()
        events.setFewestTransfers(newYear, true)
        events.setEvent(auchan, null)
        // Only the pizza is left in it: I owe Vadym my slice, and so do the others.
        assertEquals(mapOf("Vadym" to -2_400L), mine())
        assertEquals(emptyList<Any>(), event().transfers)
        assertEquals(mapOf("Vadym" to 3_600L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
    }

    @Test
    fun anArchivedDebtKeepsWhatWasMoved() = test {
        splitAll()
        events.setFewestTransfers(newYear, true)
        accounts.setArchived(vadym, true)
        payBack("Anna", 8_400)
        val people = event().people
        fun draftOf(name: String) = people.first { it.name == name }.let { EventPersonDraft(it.id, it.name, 0, it.account?.id) }
        events.savePurchase(newYear, null, TheirPurchaseDraft(draftOf("Denys"), pln(4_000), day(12), "Taxi", transport, SharedBy.Only(listOf(null, draftOf("Denys")))))
        splitAll()
        // Vadym's debt stays at nothing, and Anna, who paid what she was asked for, stays even.
        assertEquals(before["Vadym"], debts()["Vadym"])
        assertEquals(before["Anna"], debts()["Anna"])
        assertNull(mine()["Anna"])
        accounts.setArchived(vadym, false)
        events.setFewestTransfers(newYear, false)
        assertEquals(3_600L, changed()["Vadym"])
    }

    @Test
    fun aPlanEndsWithASplitInTheExpensesOwnForm() = test {
        val people = event().people
        purchase("Auchan").let { events.savePlan(it.id, it.toggled(people.last(), people)) }
        transactions.update(auchan, draft(30_000, day(10), text = "Auchan", split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(vadym)))))
        assertNull(purchase("Auchan").plan)
        // The debt goes, and the expense is mine alone: the check of a backup has nothing against it.
        accounts.delete(vadym)
        assertEquals(pln(30_000), purchase("Auchan").myShare)
    }

    @Test
    fun onlyATransferCanSettleAnEvent() = test {
        try {
            events.addTransfer(newYear, auchan)
            fail("Expected InvariantViolationException")
        } catch (_: InvariantViolationException) {
        }
    }

    private suspend fun id(name: String) = event().people.first { it.name == name }.id

    private suspend fun route(vararg pairs: Pair<String, String>): SettleRoutes {
        suspend fun idOf(name: String) = if (name == "me") SettleRoutes.ME else id(name)
        return SettleRoutes(pairs.associate { (who, through) -> idOf(who) to idOf(through) })
    }

    @Test
    fun aLadderMovesTheDebtsAndBack() = test {
        splitAll()
        val split = changed()
        val spent = transactions.summarize(TransactionFilter()).map { it.expense to it.income }
        // Anna settles with Denys, Denys with Vadym, Vadym with me.
        events.setRoutes(newYear, route("Anna" to "Denys", "Denys" to "Vadym"))
        assertEquals(route("Anna" to "Denys", "Denys" to "Vadym"), event().routes)
        // Whatever I am owed by Anna and Denys comes through Vadym now.
        assertEquals(mapOf("Vadym" to 15_600L, "Max" to 6_000L), changed())
        assertEquals(mapOf("Vadym me" to 15_600L, "Max me" to 6_000L, "Denys Vadym" to 16_800L, "Anna Denys" to 8_400L, "Max Vadym" to 2_400L), lines())
        assertEquals(spent, transactions.summarize(TransactionFilter()).map { it.expense to it.income })
        assertTrue(event().transfers.all { it.isMove })
        // The history says why these transfers are there.
        val moved = transactions.observeRecent(TransactionFilter(types = setOf(OperationType.TRANSFER)), 10).first()
        assertEquals(event().transfers.map { it.operationId }.toSet(), moved.filter { it.movedIn == "New Year" }.map { it.id }.toSet())

        events.setRoutes(newYear, SettleRoutes())
        assertEquals(split, changed())
        assertEquals(emptyList<Any>(), event().transfers)
    }

    @Test
    fun theLadderStaysForLaterSplits() = test {
        events.setRoutes(newYear, route("Anna" to "me", "Vadym" to "me", "Denys" to "me"))
        // Nothing is owed yet, so nothing is moved.
        assertEquals(before, debts())
        splitAll()
        assertEquals(mapOf("Vadym" to -3_600L, "Anna" to 8_400L, "Denys" to 8_400L, "Max" to 8_400L), changed())
        events.takeBack(purchase("Pizza").id)
        assertEquals(mapOf("Vadym" to 6_000L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
    }

    @Test
    fun whoeverLeavesTheEventIsNoWayAnyMore() = test {
        val kate = events.addPeople(newYear, listOf(person("Kate"))).single()
        listOf("Pizza", "Auchan").forEach { note ->
            val people = event().people
            purchase(note).let { events.savePlan(it.id, it.toggled(people.last(), people)) }
        }
        splitAll()
        val split = changed()
        events.setRoutes(newYear, route("Anna" to "Kate", "Kate" to "me"))
        assertEquals(split["Anna"]!! + 2_400, changed()["Kate"])
        events.update(newYear, "New Year", event().people.filter { it.id != kate }.map { EventPersonDraft(it.id, it.name, 0, it.account?.id) })
        assertTrue(event().routes.isEmpty)
        assertEquals(split, changed())
    }

    @Test
    fun theLadderAndTheFewestPaymentsGoTogether() = test {
        splitAll()
        events.setRoutes(newYear, route("Anna" to "me"))
        events.setFewestTransfers(newYear, true)
        assertEquals(changed(), mine())
        assertEquals(8_400L, lines()["Anna me"])
        assertFalse(lines().keys.any { it.startsWith("Anna ") && it != "Anna me" })
        events.setFewestTransfers(newYear, false)
        events.setRoutes(newYear, SettleRoutes())
        assertEquals(mapOf("Vadym" to 3_600L, "Anna" to 6_000L, "Denys" to 6_000L, "Max" to 6_000L), changed())
    }

    @Test
    fun aDeletedDebtTakesItsMovesAlong() = test {
        splitAll()
        events.setFewestTransfers(newYear, true)
        accounts.delete(anna)
        val event = event()
        assertNull(event.people.first { it.name == "Anna" }.account)
        // What is left of the event still agrees with the debts that are there.
        val mine = event.owed().filter { it.isMine }.associate { it.person!!.name to if (it.to == null) it.amount.amountMinor else -it.amount.amountMinor }
        assertEquals(changed(), mine)
    }
}
