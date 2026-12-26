package com.yehor.finora

import com.yehor.finora.SplitFixture.Companion.PLN
import com.yehor.finora.SplitFixture.Companion.eur
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.FutureDateException
import com.yehor.finora.data.repo.InvariantViolationException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.ReassignTarget
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventSplitPlan
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.EventState
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The New Year of the events spec, over the real database: Auchan 300 is mine, Vadym paid 120 for pizza. */
class EventRepositoryTest {
    private val fixture = SplitFixture()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var events: EventRepository

    private var newYear = 0L
    private var vadym = 0L
    private var auchan = 0L
    private var pizza = 0L

    @Before
    fun setUp() = runBlocking {
        fixture.december()
        events = EventRepository(fixture.db, fixture.operations, fixture.accounts, fixture.categories, scope)
        with(fixture) {
            vadym = account("Vadym")
            newYear = events.create("New Year", listOf(person("Vadym", vadym), person("Anna", anna), person("Denys", denys), person("Max")))
            auchan = transactions.create(draft(30_000, day(10), text = "Auchan"))
            events.setEvent(auchan, newYear)
            pizza = events.savePurchase(newYear, null, pizzaDraft())
        }
    }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        scope.cancelAndJoinBlocking()
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend SplitFixture.() -> Unit) = runBlocking { fixture.block() }

    private fun person(name: String, account: Long? = null) = EventPersonDraft(null, name, 0xFF16A34A, account)

    private suspend fun event(): Event = requireNotNull(events.get(newYear))

    private suspend fun SplitFixture.pizzaDraft(minor: Long = 12_000, category: Long? = restaurants, at: Long = day(11)) =
        TheirPurchaseDraft(payer("Vadym"), pln(minor), at, "Pizza", category)

    private suspend fun payer(name: String): EventPersonDraft {
        val person = fixture.db.eventDao().peopleOf(newYear).first { it.name == name }
        return EventPersonDraft(person.id, person.name, person.color, person.accountId)
    }

    private suspend fun SplitFixture.plan(drafts: Map<Long, SplitDraft?> = emptyMap(), only: (Event) -> List<Long> = { e -> e.unsplit.map { it.id } }): EventSplitPlan {
        val event = event()
        val ids = only(event)
        return EventSplitPlanner(event.people, rates.observeTable().first()).plan(event.purchases.filter { it.id in ids }, drafts)
    }

    private suspend fun split(plan: EventSplitPlan, moveBack: Boolean = false) {
        assertTrue(plan.purchases.flatMap { it.problems }.toString(), plan.isReady)
        events.split(newYear, plan.writes(), plan.newDebts, moveBack)
    }

    private suspend fun SplitFixture.balances() = listOf(main, vadym, anna, denys).map { balance(it) }

    private suspend fun SplitFixture.spent() = transactions.summarize(TransactionFilter()).single().expense.amountMinor

    @Test
    fun draftsTouchNoAccount() = test {
        val balances = balances()
        val spent = spent()
        val count = transactions.count(TransactionFilter())
        events.savePurchase(newYear, pizza, pizzaDraft(minor = 99_900))
        assertEquals(pln(99_900), event().purchases.first { it.id == pizza }.total)
        val taxi = events.savePurchase(newYear, null, TheirPurchaseDraft(person("Kate"), eur(500), day(12), null, null))
        assertEquals("Kate", event().people.last().name)
        events.deletePurchase(taxi)
        assertEquals(balances, balances())
        assertEquals(spent, spent())
        assertEquals(count, transactions.count(TransactionFilter()))
        // The unsplit purchase counts in full until it is split.
        assertEquals(6_000L + 2_500 + 1_500 + 30_000, spent)
        assertEquals("New Year", item(auchan).event?.name)
        assertEquals(false, item(auchan).event?.isSplit)
    }

    @Test
    fun newYear() = test {
        val before = balances()
        val accountsBefore = accounts.getAccounts().size
        split(plan())
        val event = event()
        assertEquals(EventState.SPLIT, event.state)
        // Vadym 60 − 24, Anna and Denys 60 each; the card doesn't move.
        assertEquals(listOf(0L, 3_600L, 6_000L, 6_000L), balances().zip(before) { now, old -> now - old })
        val max = accounts.getAccounts().single { it.name == "Max" }
        assertEquals(accountsBefore + 1, accounts.getAccounts().size)
        assertEquals(AccountType.DEBT, max.type)
        assertEquals(6_000L, balance(max.id))
        assertEquals(max.id, event.people.last().account?.id)
        assertEquals(
            listOf("Vadym me 3600", "Anna me 6000", "Denys me 6000", "Max me 6000", "Anna Vadym 2400", "Denys Vadym 2400", "Max Vadym 2400").sorted(),
            event.owed().map { "${it.from?.name ?: "me"} ${it.to?.name ?: "me"} ${it.amount.amountMinor}" }.sorted(),
        )
        // My shares are the spending: 60 of Auchan and 24 of the pizza.
        assertEquals(6_000L + 2_500 + 1_500 + 6_000 + 2_400, spent())
        val expense = (event.purchases.first { it.id == pizza } as TheirPurchase).expense!!
        assertEquals("Pizza", expense.description)
        assertEquals(day(11), expense.occurredAt)
        assertEquals(vadym, expense.payer.account.id)
        assertEquals(newYear, events.eventOf(expense.id))
        assertEquals(true, item(auchan).event?.isSplit)
    }

    @Test
    fun partlySplitAndTakenBack() = test {
        val before = balances()
        split(plan { listOf(pizza) })
        assertEquals(EventState.PARTLY_SPLIT, event().state)
        assertNull(item(auchan).split)
        events.takeBack(pizza)
        assertEquals(EventState.NOT_SPLIT, event().state)
        assertEquals(before, balances())
        val draft = event().purchases.first { it.id == pizza } as TheirPurchase
        assertNull(draft.expense)
        assertNull(draft.split)

        split(plan())
        events.takeBack(auchan())
        assertEquals(before[0], balance(main))
        assertNull(item(auchan).split)
        assertEquals("Auchan", item(auchan).description)
        assertEquals(EventState.PARTLY_SPLIT, event().state)
    }

    private suspend fun auchan() = event().purchases.first { it is MyPurchase }.id

    @Test
    fun onlyMineIsSplitToo() = test {
        split(plan(mapOf(auchan() to null, pizza to null)))
        assertEquals(EventState.SPLIT, event().state)
        assertNull(item(auchan).split)
        assertEquals(true, item(auchan).event?.isSplit)
        val draft = event().purchases.first { it.id == pizza } as TheirPurchase
        assertEquals(pln(0), draft.myShare)
        assertNull(draft.expense)
        events.takeBack(auchan())
        events.takeBack(pizza)
        assertEquals(EventState.NOT_SPLIT, event().state)
    }

    @Test
    fun splitAgainReplacesTheExpenseAndKeepsItsTags() = test {
        split(plan { listOf(pizza) })
        val first = (event().purchases.first { it.id == pizza } as TheirPurchase).expense!!
        operations.setTags(first.id, emptySet(), listOf("party"))
        val half = ShareRule.Fraction(2)
        split(plan(mapOf(pizza to SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME, half))))) { listOf(pizza) })
        val second = (event().purchases.first { it.id == pizza } as TheirPurchase)
        assertEquals(-6_000L, balance(vadym))
        assertEquals(half, second.split?.myRule)
        assertEquals(listOf("party"), second.expense?.tags?.map { it.name })
        assertNull(transactions.observeTransaction(first.id).first())
        assertEquals(half, second.toDraft()?.people?.single()?.rule)
    }

    @Test
    fun splitAgainKeepsWhatIChangedInTheExpense() = test {
        split(plan { listOf(pizza) })
        val first = (event().purchases.first { it.id == pizza } as TheirPurchase).expense!!
        // Another category, note and day, and paid from my card at once.
        transactions.update(first.id, draft(4_000, at = day(12), category = transport, text = "Pizza, paid back"))
        assertEquals(0L, balance(vadym))
        val card = balance(main)
        assertEquals(pln(4_000), event().purchases.first { it.id == pizza }.myShare)
        val again = event().purchases.first { it.id == pizza } as TheirPurchase
        split(plan(mapOf(pizza to SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME))))) { listOf(pizza) })
        val expense = (event().purchases.first { it.id == pizza } as TheirPurchase).expense!!
        assertEquals(listOf("Pizza, paid back", day(12), transport), listOf(expense.description, expense.occurredAt, expense.category?.id))
        assertEquals(0L, balance(vadym))
        assertEquals(card + 4_000 - 6_000, balance(main))
        assertEquals(main, again.paidFrom?.id)
    }

    @Test
    fun aRateChangesNothingThatIsSplit() = test {
        rate("EUR", "PLN", "4.27")
        val taxi = events.savePurchase(newYear, null, TheirPurchaseDraft(payer("Vadym"), eur(1_500), day(12), "Taxi", transport))
        val three = SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME), SplitPerson(EventParty.idOf(event().people[1]))))
        split(plan(mapOf(taxi to three)) { listOf(taxi) })
        assertEquals(-2_135L, balance(vadym))
        rate("EUR", "PLN", "4.35")
        val again = event().purchases.first { it.id == taxi } as TheirPurchase
        split(plan(mapOf(taxi to again.toDraft())) { listOf(taxi) })
        assertEquals(-2_135L, balance(vadym))
    }

    @Test
    fun aWrittenExpenseIsNotAPurchaseOfMine() = test {
        split(plan { listOf(pizza) })
        val expense = (event().purchases.first { it.id == pizza } as TheirPurchase).expense!!
        transactions.update(expense.id, draft(4_000, text = "Pizza"))
        try {
            events.setEvent(expense.id, newYear)
            fail("accepted")
        } catch (_: InvariantViolationException) {
        }
    }

    @Test
    fun aNewEventIsNeverMissing() = test {
        // The shared list is replayed for a while after its last reader left; it must not say that the event is gone.
        events.observeAll().first()
        val trip = events.create("Trip", emptyList())
        assertEquals("Trip", events.observe(trip).first()?.name)
    }

    @Test
    fun deletingTheExpenseElsewhereRestoresTheDraft() = test {
        split(plan())
        val expense = (event().purchases.first { it.id == pizza } as TheirPurchase).expense!!
        transactions.delete(expense.id)
        assertEquals(EventState.PARTLY_SPLIT, event().state)
        events.savePurchase(newYear, pizza, pizzaDraft(minor = 10_000))
        assertNull((event().purchases.first { it.id == pizza } as TheirPurchase).split)
        split(plan())
        assertEquals(EventState.SPLIT, event().state)
        // My expense takes its row along.
        transactions.delete(auchan)
        assertEquals(listOf(pizza), event().purchases.map { it.id })
    }

    @Test
    fun allOrNothing() = test {
        val before = balances()
        val accountsBefore = accounts.getAccounts()
        val plan = plan()
        val broken = plan.writes().map { if (it is com.yehor.finora.domain.event.TheirPurchaseWrite) it.copy(total = pln(1)) else it }
        try {
            events.split(newYear, broken, plan.newDebts)
            fail("written")
        } catch (_: InvariantViolationException) {
        }
        assertEquals(before, balances())
        assertEquals(accountsBefore, accounts.getAccounts())
        assertEquals(EventState.NOT_SPLIT, event().state)
    }

    @Test
    fun aDebtOpenedLaterAsksToMoveItsBalance() = test {
        val igor = account("Igor", opening = 1_000, openingDate = day(20))
        events.addPeople(newYear, listOf(person("Igor", igor)))
        val auchanId = auchan()
        val plan = plan { listOf(auchanId) }
        try {
            split(plan)
            fail("written")
        } catch (_: OpeningBalanceOrderException) {
        }
        assertEquals(EventState.NOT_SPLIT, event().state)
        split(plan, moveBack = true)
        assertEquals(1_000L + 5_000, balance(igor))
    }

    @Test
    fun aDeletedDebtLeavesTheName() = test {
        split(plan())
        accounts.update(vadym, "Vadym K.", "DEBT", null, null, null)
        accounts.delete(vadym)
        val event = event()
        assertEquals("Vadym K.", event.people.first().name)
        assertNull(event.people.first().account)
        // Vadym's share of Auchan is mine now; my part of his pizza went with his account.
        assertEquals(pln(12_000), item(auchan).split?.mine)
        assertEquals(EventState.PARTLY_SPLIT, event.state)
    }

    @Test
    fun anExpenseThatBecameMineAloneStaysSplit() = test {
        val onlyVadym = SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.idOf(event().people.first()))))
        val auchanId = auchan()
        split(plan(mapOf(auchanId to onlyVadym)) { listOf(auchanId) })
        accounts.delete(vadym)
        assertNull(item(auchan).split)
        assertEquals(true, item(auchan).event?.isSplit)
    }

    @Test
    fun deletingAnEventKeepsWhatIsSplit() = test {
        split(plan())
        val after = balances()
        events.delete(newYear)
        assertEquals(after, balances())
        assertNotNull(item(auchan).split)
        assertNull(item(auchan).event)
        assertEquals(emptyList<Event>(), events.observeAll().first { it.isEmpty() })
    }

    @Test
    fun whatIsRefused() = test {
        suspend fun refused(block: suspend () -> Unit) = try {
            block()
            fail("accepted")
        } catch (_: InvariantViolationException) {
        }
        refused { events.savePurchase(newYear, null, pizzaDraft(minor = 0)) }
        refused { events.savePurchase(newYear, null, pizzaDraft(category = categories.create("Salary", CategoryType.INCOME, null, null, null))) }
        refused { events.setEvent(repayment, newYear) }
        refused { events.setEvent(transactions.create(draft(100, payer = denys)), newYear) }
        try {
            events.savePurchase(newYear, null, pizzaDraft(at = System.currentTimeMillis() + 86_400_000))
            fail("accepted")
        } catch (_: FutureDateException) {
        }
        split(plan())
        refused { events.savePurchase(newYear, pizza, pizzaDraft()) }
        refused { events.deletePurchase(pizza) }
        // Vadym paid, so he can't be left out; the rename is not half done either.
        val others = event().people.drop(1).map { EventPersonDraft(it.id, it.name, 0, it.account?.id) }
        assertTrue(runCatching { events.update(newYear, "Other", others) }.isFailure)
        assertEquals("New Year", event().name)
    }

    @Test
    fun peopleAndTheirOrder() = test {
        val people = event().people.map { EventPersonDraft(it.id, it.name, 0, it.account?.id) }
        events.update(newYear, " Party ", listOf(person("Kate")) + people.filter { it.name != "Max" })
        assertEquals("Party", event().name)
        assertEquals(listOf("Kate", "Vadym", "Anna", "Denys"), event().people.map { it.name })
        // A split that no longer counts holds on to nobody.
        val without = SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME), SplitPerson(EventParty.idOf(event().people.first { it.name == "Denys" }))))
        split(plan(mapOf(pizza to without)) { listOf(pizza) })
        transactions.delete((event().purchases.first { it.id == pizza } as TheirPurchase).expense!!.id)
        events.update(newYear, "Party", event().people.filter { it.name != "Denys" }.map { EventPersonDraft(it.id, it.name, 0, it.account?.id) })
        assertEquals(listOf("Kate", "Vadym", "Anna"), event().people.map { it.name })
        // Somebody whose debt is already in the event is not added twice.
        assertEquals(listOf(event().people[2].id), events.addPeople(newYear, listOf(person("Anna", anna))))
    }

    @Test
    fun anExpenseMovesBetweenEvents() = test {
        val other = events.create("Trip", emptyList())
        events.setEvent(auchan, other)
        assertEquals("Trip", item(auchan).event?.name)
        events.setEvent(auchan, null)
        assertNull(item(auchan).event)
        assertEquals(30_000L, -item(auchan).payer.money.amountMinor)
    }

    @Test
    fun deletedCategoryGoesToItsReplacement() = test {
        categories.delete(restaurants, ReassignTarget.To(transport))
        assertEquals(transport, event().purchases.first { it.id == pizza }.category?.id)
    }

    @Test
    fun anotherCurrency() = test {
        rate("EUR", "PLN", "4.27")
        val taxi = events.savePurchase(newYear, null, TheirPurchaseDraft(payer("Vadym"), Money(1_000, SplitFixture.EUR), day(12), "Taxi", transport))
        split(plan(mapOf(taxi to SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME))))) { listOf(taxi) })
        // 5 € of the taxi, on a debt in PLN.
        assertEquals(-2_135L, balance(vadym))
        val split = event().purchases.first { it.id == taxi } as TheirPurchase
        assertEquals(eur(500), split.myShare)
        assertEquals(PLN, split.expense?.payer?.money?.currency)
    }
}
