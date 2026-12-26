package com.yehor.finora.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.FutureDateException
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.SharedBy
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.draft
import com.yehor.finora.domain.event.isSimple
import com.yehor.finora.domain.event.parties
import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDateTime
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EventPurchaseForm
import com.yehor.finora.ui.navigation.KeyedFactory
import com.yehor.finora.ui.operations.formCurrency
import com.yehor.finora.ui.operations.newPerson
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the form saves. [payerId] is an [EventCandidate] id. */
data class EventPurchaseInput(
    val amountText: String = "",
    val currency: Currency,
    val payerId: Long? = null,
    val typed: List<NewDebt> = emptyList(),
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.now().withSecond(0).withNano(0),
    val note: String = "",
    val categoryId: Long? = null,
    /** Who shares it: [EventCandidate] ids, and [EventParty.ME] for me. Null is everybody, also whoever joins later. */
    val parties: Set<Long>? = null,
)

data class EventPurchaseUiState(
    val isEdit: Boolean = false,
    val loading: Boolean = true,
    val eventName: String = "",
    val input: EventPurchaseInput = EventPurchaseInput(currency = formCurrency(null, null)),
    val baseline: EventPurchaseInput? = null,
    val candidates: List<EventCandidate> = emptyList(),
    val categories: List<Category> = emptyList(),
    val pickerData: AccountPickerData = AccountPickerData(),
    val errors: Set<TransactionDraftError> = emptySet(),
    val confirmDelete: Boolean = false,
    /** Somebody set the shares one by one, on the split page. */
    val hasExactShares: Boolean = false,
    /** The form stays open for the next purchase. */
    val addAnother: Boolean = false,
    /** How many were saved that way. */
    val savedCount: Int = 0,
    /** Saved or deleted: the form closes. */
    val done: Boolean = false,
) {
    val payer: EventCandidate? get() = candidates.find { it.id == input.payerId }

    /** Whoever may share it besides me: the people of the event, and a payer who is about to join. */
    val people: List<EventCandidate> get() = candidates.filter { it.inEvent || it.id == input.payerId }
    val total: Money? get() = (AmountParser.parse(input.amountText, input.currency) as? AmountParseResult.Value)?.let { Money(it.minor, input.currency) }

    fun takesPart(id: Long): Boolean = input.parties?.contains(id) ?: true

    /** Those who share it, by the ids of [EventPurchaseInput.parties]; nobody who was only about to pay for a moment. */
    val sharing: List<Long> get() = (listOf(EventParty.ME) + people.map { it.id }).filter(::takesPart)

    /** Nobody touched who shares it, and the same person pays: whatever was set stays. */
    val keepsShares: Boolean get() = isEdit && input.parties == baseline?.parties && input.payerId == baseline?.payerId
    val canSave: Boolean get() = !loading && errors.isEmpty() && payer != null
    val hasUnsavedChanges: Boolean get() = baseline != null && input != baseline
}

/** Someone else's purchase: a draft that belongs to the event only. */
@HiltViewModel(assistedFactory = EventPurchaseViewModel.Factory::class)
class EventPurchaseViewModel @AssistedInject constructor(
    @Assisted private val key: EventPurchaseForm,
    private val events: EventRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    private val settings: SettingsRepository,
    pickerSource: AccountPickerSource,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EventPurchaseForm, EventPurchaseViewModel>

    private val event = MutableStateFlow<Event?>(null)
    private val form = MutableStateFlow(EventPurchaseUiState(isEdit = key.purchaseId != null))

    val state: StateFlow<EventPurchaseUiState> = combine(
        form, event, accounts.observeAll(), categories.observeAll(), pickerSource.observe(),
    ) { form, event, accounts, categories, picker ->
        val input = form.input
        form.copy(
            eventName = event?.name.orEmpty(),
            candidates = eventCandidates(event?.people.orEmpty(), accounts.map { it.account }, input.typed, input.currency),
            categories = categories,
            pickerData = picker,
            errors = TransactionDraftValidator.validate(
                amountText = input.amountText,
                accountId = input.payerId,
                categoryId = input.categoryId,
                occurredAt = occurredAt(input),
                description = input.note,
                currency = input.currency,
                // The category can wait until a split needs it.
                isEdit = true,
                hadCategoryBefore = false,
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value)

    init {
        viewModelScope.launch {
            val opened = events.get(key.eventId)
            event.value = opened
            val saved = opened?.purchases?.filterIsInstance<TheirPurchase>()?.find { it.id == key.purchaseId }
            val input = saved?.toInput(opened.people) ?: EventPurchaseInput(
                // What the event was last paid in, and the only person there is.
                currency = opened?.purchases?.firstOrNull()?.total?.currency ?: formCurrency(null, settings.displayCurrency.first().currency),
                payerId = opened?.people?.singleOrNull()?.let { EventParty.idOf(it) },
            )
            val exact = saved != null && !saved.draft(opened.people).isSimple()
            form.update { it.copy(loading = false, input = input, baseline = input, hasExactShares = exact, done = opened == null) }
        }
    }

    private fun TheirPurchase.toInput(people: List<EventPerson>): EventPurchaseInput {
        val at = TransactionDateTime.split(occurredAt, ZoneId.systemDefault())
        return EventPurchaseInput(
            total.toPlainString(), total.currency, EventParty.idOf(payer), emptyList(), at.date, at.time, note.orEmpty(), category?.id,
            parties = if (plan == null) null else parties(people).filter { it.takesPart }.map { party -> party.person?.let { EventParty.idOf(it) } ?: EventParty.ME }.toSet(),
        )
    }

    private fun change(edit: (EventPurchaseInput) -> EventPurchaseInput) = form.update { it.copy(input = edit(it.input)) }

    fun onAmount(text: String) = change { it.copy(amountText = text) }
    fun onCurrency(currency: Currency) = change { it.copy(currency = currency) }
    fun onPayer(id: Long) = change { input -> input.copy(payerId = id, typed = input.typed.filter { it.id == id }) }
    fun onDate(date: LocalDate) = change { it.copy(date = date) }
    fun onTime(time: LocalTime) = change { it.copy(time = time) }
    fun onNote(note: String) = change { it.copy(note = note) }
    fun onCategory(id: Long?) = change { it.copy(categoryId = id) }
    fun onAddAnother(on: Boolean) = form.update { it.copy(addAnother = on) }

    /** Takes [id] in or out. Somebody has to share it, and all of them together are everybody. */
    fun onToggleParty(id: Long) {
        val current = state.value
        val all = current.people.map { it.id }.toSet() + EventParty.ME
        change { input ->
            val now = input.parties ?: all
            val next = (if (id in now) now - id else now + id).ifEmpty { setOfNotNull(input.payerId).ifEmpty { now } }
            input.copy(parties = next.takeIf { it != all })
        }
    }

    /** Someone new paid: they join the event when the purchase is saved. */
    fun onNewPayer(name: String) {
        val person = newPerson(name, form.value.input.currency, state.value.candidates.map { it.account })
        change { it.copy(payerId = person.id, typed = listOf(person)) }
    }

    private var saving = false

    fun save() {
        val current = state.value
        val payer = current.payer
        if (saving || !current.canSave || payer == null) return
        val input = current.input
        val minor = (AmountParser.parse(input.amountText, input.currency) as? AmountParseResult.Value)?.minor ?: return
        saving = true
        viewModelScope.launch {
            try {
                val sharedBy = when {
                    current.keepsShares -> SharedBy.AsBefore
                    input.parties == null -> SharedBy.Everybody
                    else -> SharedBy.Only(
                        current.sharing.map { id -> current.people.find { it.id == id }?.draft },
                    )
                }
                val id = events.savePurchase(
                    key.eventId, key.purchaseId,
                    TheirPurchaseDraft(payer.draft, Money(minor, input.currency), occurredAt(input), input.note, input.categoryId, sharedBy),
                )
                if (current.addAnother) next(id) else form.update { it.copy(done = true) }
            } catch (_: FutureDateException) {
                // The form refuses future dates; this only happens when the clock passes the chosen minute.
                saving = false
            }
        }
    }

    /** Whoever paid for this often paid for the next thing too, on the same day and in the same currency. */
    private suspend fun next(savedId: Long) {
        val saved = events.get(key.eventId)
        event.value = saved
        val payer = saved?.purchases?.find { it.id == savedId }?.payer
        val before = form.value.input
        val input = EventPurchaseInput(currency = before.currency, payerId = payer?.let { EventParty.idOf(it) }, date = before.date)
        form.update { it.copy(input = input, baseline = input, savedCount = it.savedCount + 1) }
        saving = false
    }

    fun onDeleteRequest() = form.update { it.copy(confirmDelete = true) }
    fun onDismissDelete() = form.update { it.copy(confirmDelete = false) }

    fun onConfirmDelete() {
        val id = key.purchaseId ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            events.deletePurchase(id)
            form.update { it.copy(confirmDelete = false, done = true) }
        }
    }

    private fun occurredAt(input: EventPurchaseInput): Long = TransactionDateTime.combine(
        TransactionDateTime.pickerUtcMidnight(input.date), input.time.hour, input.time.minute, ZoneId.systemDefault(),
    )
}
