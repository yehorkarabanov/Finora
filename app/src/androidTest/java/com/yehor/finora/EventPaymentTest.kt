package com.yehor.finora

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.DebtsDontFitException
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** A purchase of an event that two of my accounts paid: 4000, a quarter of it from the second one. It is split as one bill. */
class EventPaymentTest {
    private val fixture = PaymentFixture()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var events: EventRepository
    private var trip = 0L
    private var house = 0L

    @Before
    fun setUp() = runBlocking {
        fixture.setUp()
        events = EventRepository(fixture.db, fixture.base.operations, fixture.accounts, fixture.base.categories, scope)
        trip = events.create("Trip", listOf(EventPersonDraft(null, "Denys", 0, fixture.denys), EventPersonDraft(null, "Max", 0, null)))
        house = fixture.rent()
        events.setEvent(house, trip)
    }

    @After
    fun tearDown() {
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        scope.cancelAndJoinBlocking()
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private fun test(block: suspend PaymentFixture.() -> Unit) = runBlocking { fixture.block() }

    private suspend fun event(): Event = requireNotNull(events.get(trip))

    private suspend fun purchase() = event().purchases.single() as MyPurchase

    private suspend fun split(draft: SplitDraft? = null) {
        val event = event()
        val drafts = if (draft == null) emptyMap() else event.purchases.associate { it.id to draft }
        val plan = EventSplitPlanner(event.people, fixture.base.rates.observeTable().first()).plan(event.purchases, drafts)
        events.split(trip, plan.writes(), plan.newDebts)
    }

    private suspend fun PaymentFixture.balances() = listOf(balance(parents), balance(card), balance(denys))

    @Test
    fun theWholeBillIsOnePurchase() = test {
        assertEquals(pln(400_000), purchase().total)
        assertEquals(listOf(pln(400_000)), event().totals)
        // The mark is there whichever account the list is filtered by.
        listOf(parents, card).forEach { account ->
            val rows = transactions.observeRecent(TransactionFilter(accountIds = setOf(account)), 10).first().filter { it.payment != null }
            assertEquals(listOf("Trip" to false), rows.map { it.event?.name to it.event?.isSplit })
        }
    }

    @Test
    fun aSplitIsWrittenOverTheAccountsAndTakenBack() = test {
        val before = balances()
        split()
        // 4000 for three: 1333.33 each, all of it fits on the first account's 3000.
        val item = purchase()
        assertEquals(133_333L, item.expense.split!!.shares.first { it.account.id == denys }.share.amountMinor)
        assertEquals(pln(400_000), item.total)
        assertEquals(listOf(950_000L, 540_000L, 133_333L), balances())
        assertEquals(2, partsOf(house).size)
        assertEquals("1/4", partsOf(house).last().rule)

        events.takeBack(item.id)
        assertEquals(before, balances())
        assertNull(purchase().myShare)
        assertEquals(2, partsOf(house).size)
    }

    @Test
    fun whatDoesNotFitOnTheFirstAccountGoesToTheNext() = test {
        split(SplitDraft(null, listOf(SplitPerson(EventParty.idOf(event().people.first())))))
        assertEquals(2, long("SELECT COUNT(*) FROM expense_share"))
        assertEquals(400_000L, balance(denys))
        assertEquals(pln(0), purchase().myShare)
        // Split anew: nothing of the old shares is left behind.
        split()
        assertEquals(133_333L, balance(denys))
    }

    @Test
    fun withoutTheMainAccountTheRestOfThePurchaseStaysInTheEvent() = test {
        val cash = money("Cash", 100_000)
        transactions.update(house, draft(others = listOf(SplitPerson(card, ShareRule.Fraction(4)), SplitPerson(cash, exact(50_000)))))
        assertEquals(3, partsOf(house).size)
        accounts.delete(parents)
        assertEquals(pln(150_000), purchase().total)
        assertEquals(2, partsOf(purchase().expense.id).size)
        accounts.delete(card)
        assertEquals(pln(50_000), purchase().total)
        assertNull(purchase().expense.payment)
    }

    @Test
    fun aDebtThatIsDeletedLeavesThePurchaseMine() = test {
        split(SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.idOf(event().people.first())))))
        assertEquals(200_000L, balance(denys))
        accounts.delete(denys)
        assertEquals(true, purchase().onlyMine)
        assertEquals(pln(400_000), purchase().myShare)
        assertEquals(true, base.item(house).event?.isSplit)
    }

    @Test
    fun aBillTooSmallToBeDividedIsRefusedAndNothingChanges() = test {
        val dollars = money("Dollars", 10_000, "USD")
        base.rate("PLN", "USD", "0.0000025")
        val id = transactions.create(draft(main = parents, others = listOf(SplitPerson(dollars, exact(399_999))), text = "Tiny"))
        events.setEvent(id, trip)
        val before = balances()
        val tiny = event().purchases.first { (it as MyPurchase).expense.id == id }
        val plan = EventSplitPlanner(event().people, base.rates.observeTable().first()).plan(listOf(tiny))
        try {
            events.split(trip, plan.writes(), plan.newDebts)
            fail("Expected DebtsDontFitException")
        } catch (_: DebtsDontFitException) {
        }
        assertEquals(before, balances())
        assertNull(event().purchases.first { it.id == tiny.id }.myShare)
    }

    @Test
    fun csvNamesTheEventInEveryPart() = test {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "event-payment-test").apply { createNewFile() }
        try {
            CsvExporter(context, db, base.categories).export(TransactionFilter(), Uri.fromFile(file), "f.csv", ZoneOffset.UTC)
            val lines = file.readText().trim().lines().filter { "Apartment" in it }
            assertEquals(2, lines.size)
            assertEquals(2, lines.count { it.trim().endsWith(",$house,Trip") })
        } finally {
            file.delete()
        }
    }
}
