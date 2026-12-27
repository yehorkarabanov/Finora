package com.yehor.finora.ui.events

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.event.AnswerReason
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventAnswer
import com.yehor.finora.domain.event.EventFixture
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.event
import com.yehor.finora.domain.event.EventFixture.lines
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.PersonShare
import com.yehor.finora.domain.event.PlanProblem
import com.yehor.finora.domain.event.PurchasePlan
import com.yehor.finora.domain.event.PurchaseSplit
import com.yehor.finora.domain.event.PurchaseWrite
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EventSplit
import com.yehor.finora.ui.operations.newPerson
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The split page with the real view model over an event that lives in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventSplitViewModelTest {
    private val stored = MutableStateFlow<Event?>(event(people = listOf(vadym, anna)))
    private val writes = mutableListOf<List<PurchaseWrite>>()
    private val joined = mutableListOf<EventPersonDraft>()
    private val igor = EventFixture.account(40, "Igor")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun page(
        scope: CoroutineScope,
        purchaseId: Long? = null,
        refuseOnce: Boolean = false,
        saved: SavedStateHandle = SavedStateHandle(),
    ): EventSplitViewModel {
        var refused = !refuseOnce
        val events = mockk<EventRepository> {
            every { observe(1) } returns stored
            coEvery { get(1) } answers { stored.value }
            coEvery { addPeople(1, any()) } coAnswers {
                val drafts = secondArg<List<EventPersonDraft>>()
                joined += drafts
                val before = stored.value!!.people
                val new = drafts.mapIndexed { i, draft -> EventPerson(100L + before.size + i, draft.name, draft.color, igor.takeIf { it.id == draft.accountId }) }
                stored.update { it!!.copy(people = before + new) }
                new.map { it.id }
            }
            coEvery { savePlans(any()) } coAnswers {
                val plans = firstArg<Map<Long, PurchasePlan?>>()
                stored.update { event ->
                    event!!.copy(
                        purchases = event.purchases.map {
                            when {
                                it.id !in plans -> it
                                it is MyPurchase -> it.copy(plan = plans[it.id])
                                else -> (it as TheirPurchase).copy(plan = plans[it.id])
                            }
                        },
                    )
                }
            }
            coEvery { setCategory(any(), any()) } returns Unit
            coEvery { split(1, any(), any(), any(), any()) } coAnswers {
                if (!refused) {
                    refused = true
                    throw OpeningBalanceOrderException(11, 2, 1)
                }
                writes += secondArg<List<PurchaseWrite>>()
            }
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(listOf(EventFixture.card, vadym.account!!, anna.account!!, igor).map { AccountWithBalance(it, Balance.Value(Money(0, it.currency))) })
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(listOf(EventFixture.food)) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(EventFixture.rates) }
        val picker = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }
        return EventSplitViewModel(EventSplit(1, purchaseId), events, accounts, categories, rates, picker, saved)
            .also { it.state.onEach { }.launchIn(scope + Dispatchers.Unconfined) }
    }

    private val EventSplitViewModel.now get() = state.value
    private fun share(person: EventPerson) = SplitPerson(EventParty.idOf(person))

    @Test
    fun `starts equally among everybody and writes on one tap`() = runTest {
        val page = page(backgroundScope)
        assertTrue(page.now.plan.isReady)
        assertEquals(listOf("Vadym → me 60.00 PLN", "Anna → me 100.00 PLN", "Anna → Vadym 40.00 PLN"), page.now.plan.owed.lines())
        page.save()
        page.save()
        assertEquals(1, writes.size)
        assertEquals(listOf(1L, 2L), writes.single().map { it.purchaseId })
        assertTrue(page.now.done)
    }

    @Test
    fun `a purchase can be left for later`() = runTest {
        val page = page(backgroundScope)
        page.onToggle(1)
        assertEquals(listOf(2L), page.now.plan.purchases.map { it.purchase.id })
        page.onToggle(2)
        assertFalse(page.now.plan.isReady)
        page.save()
        assertEquals(0, writes.size)
        page.onToggle(1)
        page.onToggle(2)
        assertEquals(2, page.now.plan.purchases.size)
    }

    @Test
    fun `someone new joins the event but not the purchases that were equal so far`() = runTest {
        val page = page(backgroundScope)
        val kate = newPerson("Kate", EventFixture.PLN, emptyList())
        page.onSplit(1, SplitDraft(ShareRule.Equal, listOf(share(vadym), SplitPerson(kate.id), SplitPerson(igor.id))), listOf(kate))
        assertEquals(listOf("Kate", "Igor"), joined.map { it.name })
        assertEquals(listOf(null, 40L), joined.map { it.accountId })
        val (mine, theirs) = page.now.plan.purchases
        assertEquals(listOf(pln(7_500), pln(7_500), pln(7_500)), mine.split!!.people.map { it.share })
        // Pizza stays with me, Vadym and Anna.
        assertEquals(listOf(EventParty.ME, EventParty.idOf(anna)), theirs.split!!.people.map { it.accountId })
        assertEquals(listOf("Vadym → me 35.00 PLN", "Kate → me 75.00 PLN", "Igor → me 75.00 PLN", "Anna → Vadym 40.00 PLN"), page.now.plan.owed.lines())
    }

    @Test
    fun `an answer fills the page and leaves out what it got wrong`() = runTest {
        val page = page(backgroundScope)
        page.onAnswer(
            """Here: {"event":"k7m2","purchases":[
              {"id":1,"parts":[{"amount":"100","for":{"Me":1}}]},
              {"id":2,"parts":[{"amount":"rest","for":{"Me":1,"Anna":3}}]}]}""",
            "Me",
        )
        assertEquals(listOf(2L), page.now.plan.purchases.map { it.purchase.id })
        assertEquals(listOf(AnswerReason.WrongSum(pln(-20_000))), page.now.input.answerProblems?.map { it.reason })
        assertEquals(listOf("me → Vadym 30.00 PLN", "Anna → Vadym 90.00 PLN"), page.now.plan.owed.lines())
        // Nothing is written until I say so.
        assertEquals(0, writes.size)
        // What was left out can still be split by hand.
        page.onToggle(1)
        assertEquals(2, page.now.plan.purchases.size)
    }

    @Test
    fun `a text that is no answer changes nothing`() = runTest {
        val page = page(backgroundScope)
        val before = page.now.plan
        page.onAnswer(null, "Me")
        assertEquals(EventAnswer.Missing, page.now.input.answerError)
        page.onAnswer("""{"event":"zzzz","purchases":[]}""", "Me")
        assertEquals(EventAnswer.OtherEvent, page.now.input.answerError)
        assertEquals(before, page.now.plan)
        assertNull(page.now.input.answerProblems)
        page.onForgetAnswer()
        assertNull(page.now.input.answerError)
    }

    @Test
    fun `unknown names are matched before they are used`() = runTest {
        val page = page(backgroundScope)
        page.onAnswer("""{"event":"k7m2","purchases":[{"id":2,"parts":[{"amount":"rest","for":{"Kate":1,"Аня":1}}]}]}""", "Me")
        assertEquals(listOf("Kate", "Аня"), page.now.input.pendingAnswer?.unknownNames)
        assertNull(page.now.input.answerProblems)
        val kate = newPerson("Kate", EventFixture.PLN, emptyList())
        page.onNames(mapOf("Kate" to kate.id, "Аня" to EventParty.idOf(anna)), listOf(kate), "Me")
        assertNull(page.now.input.pendingAnswer)
        assertEquals(listOf("Anna → Vadym 60.00 PLN", "Kate → Vadym 60.00 PLN"), page.now.plan.owed.lines().sorted())
        assertEquals(listOf("Kate"), joined.map { it.name })
    }

    @Test
    fun `my share of theirs waits for a category`() = runTest {
        stored.value = event(listOf(theirs(2, vadym, pln(12_000), category = null)), listOf(vadym, anna))
        val page = page(backgroundScope)
        assertEquals(listOf(PlanProblem.CategoryMissing), page.now.plan.purchases.single().problems)
        page.save()
        assertEquals(0, writes.size)
        page.onCategory(2, EventFixture.food.id)
        assertTrue(page.now.plan.isReady)
    }

    @Test
    fun `an initial balance that is in the way is asked about`() = runTest {
        val page = page(backgroundScope, refuseOnce = true)
        page.save()
        assertTrue(page.now.askMoveBalance)
        assertFalse(page.now.done)
        page.save(moveOpeningBalanceBack = true)
        assertFalse(page.now.askMoveBalance)
        assertEquals(1, writes.size)
    }

    @Test
    fun `a split purchase starts as it was split`() = runTest {
        val split = PurchaseSplit(
            pln(9_000), ShareRule.exact("90", pln(12_000)), listOf(PersonShare(vadym, pln(3_000), ShareRule.exact("30", pln(12_000)))),
        )
        stored.value = event(listOf(auchan, pizza.copy(split = split, expense = EventFixture.expense(9, pln(9_000), from = vadym.account!!))), listOf(vadym, anna, denys))
        val page = page(backgroundScope, purchaseId = 2)
        assertEquals(listOf(2L), page.now.purchases.map { it.id })
        assertEquals(listOf("me → Vadym 90.00 PLN"), page.now.plan.owed.lines())
        assertFalse(page.now.hasUnsavedChanges)
        page.onSplit(2, SplitDraft(ShareRule.Equal, listOf(SplitPerson(EventParty.ME))), emptyList())
        assertTrue(page.now.hasUnsavedChanges)
    }

    @Test
    fun `opening the shares of a split purchase and changing nothing asks nothing`() = runTest {
        val slices = PurchaseSplit(pln(4_000), ShareRule.Equal, listOf(vadym, anna).map { PersonShare(it, pln(4_000), ShareRule.Equal) })
        stored.value = event(listOf(auchan, pizza.copy(split = slices, expense = EventFixture.expense(9, pln(4_000), from = vadym.account!!))), listOf(vadym, anna))
        val page = page(backgroundScope, purchaseId = 2)
        assertTrue(page.now.isAgain)
        // "Done" gives the people back in the order of the rows.
        page.onSplit(2, SplitDraft(ShareRule.Equal, listOf(share(anna), SplitPerson(EventParty.ME))), emptyList())
        assertFalse(page.now.hasUnsavedChanges)
        page.onToggleParty(2, anna)
        assertTrue(page.now.hasUnsavedChanges)
        // It is still split the old way: nothing is remembered as a plan.
        assertNull(stored.value!!.purchases.first { it.id == 2L }.plan)
    }

    @Test
    fun `a tap on a pill is remembered in the event`() = runTest {
        val page = page(backgroundScope)
        page.onToggleParty(1, anna)
        page.onToggleParty(2, null)
        assertEquals(listOf("Vadym → me 150.00 PLN", "Anna → Vadym 60.00 PLN"), page.now.plan.owed.lines())
        assertFalse(page.now.hasUnsavedChanges)
        // Another page, opened later and without anything saved with it, starts where this one was left.
        val later = page(backgroundScope)
        assertEquals(page.now.plan.owed, later.now.plan.owed)
        // Everybody again is no choice at all, so whoever joins the event is among them.
        page.onToggleParty(1, anna)
        assertNull(stored.value!!.purchases.first { it.id == 1L }.plan)
        assertEquals(0, writes.size)
    }

    @Test
    fun `one purchase can be split alone`() = runTest {
        val page = page(backgroundScope, purchaseId = 1)
        assertFalse(page.now.isAgain)
        assertEquals(listOf(1L), page.now.purchases.map { it.id })
        page.save()
        assertEquals(listOf(1L), writes.single().map { it.purchaseId })
    }

    @Test
    fun `the page comes back as it was after the process was killed`() = runTest {
        val saved = SavedStateHandle()
        val page = page(backgroundScope, saved = saved)
        page.onSplit(1, SplitDraft(null, listOf(SplitPerson(EventParty.idOf(anna), ShareRule.percent("12.5"), Recorded.Typed(pln(5), pln(7))))), emptyList())
        page.onSplit(2, null, emptyList())
        page.onToggle(2)
        page.onCategory(2, EventFixture.food.id)
        val restored = page(backgroundScope, saved = SavedStateHandle(mapOf("event_split_input" to saved.get<ArrayList<String>>("event_split_input"))))
        assertEquals(page.now.input, restored.now.input)
        assertEquals(page.now.plan, restored.now.plan)
    }

    @Test
    fun `a corrected answer can follow`() = runTest {
        val page = page(backgroundScope)
        fun answer(people: String) = """{"event":"k7m2","purchases":[{"id":2,"parts":[{"amount":"rest","for":{$people}}]}]}"""
        page.onAnswer(answer(""""Me":1"""), "Me")
        page.onAnswer(answer(""""Me":1,"Anna":1"""), "Me")
        assertEquals(2, page.now.input.answersApplied)
        assertEquals(listOf("me → Vadym 60.00 PLN", "Anna → Vadym 60.00 PLN"), page.now.plan.owed.lines())
    }

    @Test
    fun `the page closes when the event is gone`() = runTest {
        val page = page(backgroundScope)
        assertFalse(page.now.done)
        stored.value = null
        assertTrue(page.now.done)
    }
}
