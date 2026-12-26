package com.yehor.finora.ui.events

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.DebtsDontFitException
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.InvariantViolationException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.AnswerProblem
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventAnswer
import com.yehor.finora.domain.event.EventAnswerReader
import com.yehor.finora.domain.event.EventNames
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventSplitPlan
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.asPlan
import com.yehor.finora.domain.event.draft
import com.yehor.finora.domain.event.equalSplit
import com.yehor.finora.domain.event.toggled
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.navigation.EventSplit
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the page changes. Who shares a purchase and its category are remembered in the event at once, unless a purchase is
 * split again; accounts are not touched before "Split".
 */
data class EventSplitInput(
    /** How a purchase is shared, null when nobody shares it with its payer; without an entry it is as planned. */
    val drafts: Map<Long, SplitDraft?> = emptyMap(),
    /** Purchases left for another time. */
    val skipped: Set<Long> = emptySet(),
    val categories: Map<Long, Long> = emptyMap(),
    /** Set once an AI's answer filled the page, with what it got wrong. */
    val answerProblems: List<AnswerProblem>? = null,
    /** Counts the answers that filled the page: each one closes the sheet it was pasted into. */
    val answersApplied: Int = 0,
    /** An answer with names the event doesn't know yet. */
    val pendingAnswer: EventAnswer.Read? = null,
    /** Why the pasted text is not an answer. */
    val answerError: EventAnswer? = null,
)

/** Why nothing was written. */
enum class EventSplitError { OVERFLOW, DEBTS_DONT_FIT, CHANGED }

data class EventSplitUiState(
    val loading: Boolean = true,
    val event: Event? = null,
    /** What this page can split, the oldest first. */
    val purchases: List<EventPurchase> = emptyList(),
    val input: EventSplitInput = EventSplitInput(),
    /** How the purchase that is split again was split; empty for those that weren't. */
    val savedDrafts: Map<Long, SplitDraft?> = emptyMap(),
    /** "Split" would write something else than there is: only for a purchase that is split again. */
    val hasUnsavedChanges: Boolean = false,
    /** The chosen purchases exactly as they will be written. */
    val plan: EventSplitPlan = EventSplitPlan(emptyList(), emptyList(), emptyMap()),
    val categories: List<Category> = emptyList(),
    /** Debts of people who aren't in the event. */
    val otherDebts: List<Account> = emptyList(),
    val rates: RateTable = RateTable.EMPTY,
    val pickerData: AccountPickerData = AccountPickerData(),
    /** A purchase that is split already: one at a time, without an AI. */
    val isAgain: Boolean = false,
    val askMoveBalance: Boolean = false,
    val error: EventSplitError? = null,
    /** From the tap on "Split" until it is refused. */
    val writing: Boolean = false,
    /** Written, or there is nothing left to split: the page closes. */
    val done: Boolean = false,
) {
    fun draftOf(purchase: EventPurchase): SplitDraft? =
        if (purchase.id in input.drafts) input.drafts[purchase.id] else purchase.draft(event?.people.orEmpty())
}

/** Splits purchases of an event: by hand, or filled in from an AI's answer. The page is the preview of the write. */
@HiltViewModel(assistedFactory = EventSplitViewModel.Factory::class)
class EventSplitViewModel @AssistedInject constructor(
    @Assisted private val key: EventSplit,
    private val events: EventRepository,
    private val accounts: AccountRepository,
    categories: CategoryRepository,
    rates: RateRepository,
    pickerSource: AccountPickerSource,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EventSplit, EventSplitViewModel>

    /** Restored after the process was killed, which is likely while the user talks to an AI in another app. */
    private val input = MutableStateFlow(savedState.get<ArrayList<String>>(KEY_INPUT)?.let(::eventSplitInputFrom) ?: EventSplitInput())

    /** The parts of the state that a write changes. */
    private val write = MutableStateFlow(EventSplitUiState())

    val state: StateFlow<EventSplitUiState> = combine(
        input,
        write,
        events.observe(key.eventId),
        combine(accounts.observeAll(), categories.observeAll(), ::Pair),
        combine(rates.observeTable(), pickerSource.observe(), ::Pair),
    ) { input, write, event, (accounts, categories), (rates, picker) ->
        val purchases = event?.purchases.orEmpty()
            .filter { if (key.purchaseId == null) !it.isSplit else it.id == key.purchaseId }
            .sortedWith(compareBy({ it.occurredAt }, { it.id }))
        val byId = categories.associateBy { it.id }
        val inEvent = event?.people.orEmpty().mapNotNull { it.account?.id }.toSet()
        val planner = EventSplitPlanner(event?.people.orEmpty(), rates)
        val plan = planner.plan(
            purchases.filter { it.id !in input.skipped }, input.drafts, input.categories.mapNotNull { (id, category) -> byId[category]?.let { id to it } }.toMap(),
        )
        val isAgain = write.savedDrafts.isNotEmpty()
        write.copy(
            event = event,
            purchases = purchases,
            input = input,
            plan = plan,
            isAgain = isAgain,
            hasUnsavedChanges = isAgain && plan.writes() != planner.plan(purchases, write.savedDrafts).writes(),
            categories = categories,
            otherDebts = accounts.map { it.account }.filter { it.type == AccountType.DEBT && it.status == AccountStatus.ACTIVE && it.id !in inEvent },
            rates = rates,
            pickerData = picker,
            done = write.done || purchases.isEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), write.value)

    init {
        viewModelScope.launch {
            // A purchase that is split again starts as it was split.
            key.purchaseId?.let { id ->
                val purchase = events.get(key.eventId)?.purchases?.find { it.id == id } as? TheirPurchase
                if (purchase?.isSplit == true) {
                    val saved = mapOf(id to purchase.toDraft())
                    write.update { it.copy(savedDrafts = saved) }
                    input.update { if (id in it.drafts) it else it.copy(drafts = it.drafts + saved) }
                }
            }
            write.update { it.copy(loading = false) }
            input.collect { savedState[KEY_INPUT] = it.save() }
        }
    }

    fun onToggle(purchaseId: Long) = input.update {
        it.copy(skipped = if (purchaseId in it.skipped) it.skipped - purchaseId else it.skipped + purchaseId)
    }

    fun onCategory(purchaseId: Long, categoryId: Long?) {
        input.update { it.copy(categories = if (categoryId == null) it.categories - purchaseId else it.categories + (purchaseId to categoryId)) }
        if (!state.value.isAgain) viewModelScope.launch { events.setCategory(purchaseId, categoryId) }
    }

    /** A tap on somebody's pill, null for me: in with an equal part, or out. */
    fun onToggleParty(purchaseId: Long, person: EventPerson?) {
        val current = state.value
        val people = current.event?.people ?: return
        input.update { before ->
            // From the latest choice: the state may still be on its way after a tap a moment ago.
            val purchase = current.purchases.find { it.id == purchaseId } ?: return@update before
            val now = if (purchaseId in before.drafts) before.drafts[purchaseId] else purchase.draft(people)
            val plan = purchase.toggled(person, people, now)
            before.copy(drafts = before.drafts + (purchaseId to if (plan == null) equalSplit(purchase, people) else plan.draft))
        }
        remember(setOf(purchaseId))
    }

    /** Keeps who shares the purchases with [ids] in the event, so that it is there after the page is closed. */
    private fun remember(ids: Set<Long>) {
        val current = state.value
        val event = current.event ?: return
        if (current.isAgain) return
        val drafts = input.value.drafts
        val plans = current.purchases.filter { it.id in ids && it.id in drafts }.associate { it.id to drafts[it.id].asPlan(it, event.people) }
        viewModelScope.launch { events.savePlans(plans) }
    }

    /** The split sheet's result. People found or typed there join the event at once: until a split they are only names. */
    fun onSplit(purchaseId: Long, draft: SplitDraft?, typed: List<NewDebt>) {
        val current = state.value
        viewModelScope.launch {
            val joined = join(current, draft?.people.orEmpty().map { it.accountId }, typed)
            val split = draft?.let { d -> d.copy(people = d.people.map { person -> SplitPerson(joined[person.accountId] ?: person.accountId, person.rule, person.recorded) }) }
            input.update { it.copy(drafts = keep(current, it.drafts, joined) + (purchaseId to split)) }
            if (joined.isEmpty()) remember(setOf(purchaseId)) else rememberAll()
        }
    }

    /** Everything chosen so far, after somebody joined the event: "everybody" of before is a list of names now. */
    private suspend fun rememberAll() {
        val before = state.value
        if (before.isAgain) return
        val people = events.get(key.eventId)?.people ?: return
        val drafts = input.value.drafts
        events.savePlans(before.purchases.filter { it.id in drafts }.associate { it.id to drafts[it.id].asPlan(it, people) })
    }

    // ---- The AI's answer ----

    /** Reads a pasted [text]; [me] is what the prompt called me. */
    fun onAnswer(text: String?, me: String) {
        val event = state.value.event ?: return
        when (val answer = reader(event, me).read(text.orEmpty())) {
            is EventAnswer.Read ->
                if (answer.unknownNames.isEmpty()) apply(answer, emptyMap(), emptyList(), me)
                else input.update { it.copy(pendingAnswer = answer, answerError = null) }
            else -> input.update { it.copy(answerError = answer, pendingAnswer = null) }
        }
    }

    /** The unknown names are [people]: ids of [EventCandidate]s, [typed] ones among them. */
    fun onNames(people: Map<String, Long>, typed: List<NewDebt>, me: String) {
        val answer = input.value.pendingAnswer ?: return
        apply(answer, people, typed, me)
    }

    fun onForgetAnswer() = input.update { it.copy(pendingAnswer = null, answerError = null) }

    /** From the choice of names until the people are in the event: a second tap must not add them twice. */
    private var applying = false

    private fun apply(answer: EventAnswer.Read, people: Map<String, Long>, typed: List<NewDebt>, me: String) {
        val current = state.value
        val event = current.event ?: return
        if (applying) return
        applying = true
        viewModelScope.launch {
            val joined = join(current, people.values, typed)
            val splits = reader(event, me).splits(answer, people.mapValues { (_, id) -> joined[id] ?: id })
            val answered = splits.keys
            input.update { before ->
                before.copy(
                    drafts = keep(current, before.drafts, joined) + splits,
                    // What the answer leaves out, or got wrong, waits for another time.
                    skipped = current.purchases.map { it.id }.toSet() - answered,
                    answerProblems = answer.problems,
                    answersApplied = before.answersApplied + 1,
                    pendingAnswer = null,
                    answerError = null,
                )
            }
            rememberAll()
            applying = false
        }
    }

    private fun reader(event: Event, me: String) = EventAnswerReader(event, EventNames(event.people, me))

    /** Adds those of [ids] who aren't in the event to it; the result maps their ids to the ones they have there. */
    private suspend fun join(current: EventSplitUiState, ids: Collection<Long>, typed: List<NewDebt>): Map<Long, Long> {
        val strangers = ids.distinct().filter { it != EventParty.ME && EventParty.personId(it) == null }
        if (strangers.isEmpty()) return emptyMap()
        val drafts = strangers.mapNotNull { id ->
            typed.find { it.id == id }?.let { id to EventPersonDraft(null, it.name, it.color, null) }
                ?: current.otherDebts.find { it.id == id }?.let { id to EventPersonDraft(null, it.name, it.color ?: ColorPalette.ACCOUNT_DEFAULT, it.id) }
        }
        val added = events.addPeople(key.eventId, drafts.map { it.second })
        return drafts.map { it.first }.zip(added) { id, personId -> id to EventParty.idOf(personId) }.toMap()
    }

    /** Someone who has just [joined] must not slip into purchases that are "equally among everybody" so far. */
    private fun keep(current: EventSplitUiState, drafts: Map<Long, SplitDraft?>, joined: Map<Long, Long>): Map<Long, SplitDraft?> =
        if (joined.isEmpty()) drafts else current.purchases.associate { it.id to current.draftOf(it) } + drafts

    // ---- Writing ----

    private var saving = false

    fun save(moveOpeningBalanceBack: Boolean = false) {
        val plan = state.value.plan
        if (saving || !plan.isReady) return
        saving = true
        write.update { it.copy(askMoveBalance = false, error = null, writing = true) }
        viewModelScope.launch {
            try {
                events.split(key.eventId, plan.writes(), plan.newDebts, moveOpeningBalanceBack)
                write.update { it.copy(done = true) }
            } catch (_: OpeningBalanceOrderException) {
                refused { it.copy(askMoveBalance = true) }
            } catch (_: MoneyOverflowException) {
                refused { it.copy(error = EventSplitError.OVERFLOW) }
            } catch (_: DebtsDontFitException) {
                refused { it.copy(error = EventSplitError.DEBTS_DONT_FIT) }
            } catch (_: InvariantViolationException) {
                // Something the plan was made from changed a moment ago; the page already shows the new state.
                refused { it.copy(error = EventSplitError.CHANGED) }
            }
        }
    }

    private fun refused(change: (EventSplitUiState) -> EventSplitUiState) {
        saving = false
        write.update { change(it).copy(writing = false) }
    }

    fun onDismissMoveBalance() = write.update { it.copy(askMoveBalance = false) }

    private companion object {
        const val KEY_INPUT = "event_split_input"
    }
}
