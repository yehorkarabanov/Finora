package com.yehor.finora.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventRules
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EventEdit
import com.yehor.finora.ui.navigation.EventForm
import com.yehor.finora.ui.navigation.KeyedFactory
import com.yehor.finora.ui.operations.formCurrency
import com.yehor.finora.ui.operations.newPerson
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the form changes. [people] are [EventCandidate] ids in the event's order. */
data class EventFormInput(val name: String = "", val people: List<Long> = emptyList(), val typed: List<NewDebt> = emptyList())

data class EventFormUiState(
    val isEdit: Boolean = false,
    val loading: Boolean = true,
    val input: EventFormInput = EventFormInput(),
    val baseline: EventFormInput = EventFormInput(),
    val candidates: List<EventCandidate> = emptyList(),
    /** People a purchase needs, who can't be left out. */
    val busy: Set<Long> = emptySet(),
    val pickerData: AccountPickerData = AccountPickerData(),
    /** For the stand-in of someone without a debt; never shown as theirs. */
    val currency: Currency = formCurrency(null, null),
    /** The latest event, whose people a new one may have as well. */
    val lastEvent: Event? = null,
    /** The event, once it is saved. */
    val savedId: Long? = null,
) {
    /** The people of [lastEvent] who can be chosen, while nobody is; those who are only a name there are added by it. */
    val offered: Event? get() = lastEvent?.takeIf { !isEdit && !loading && input.people.isEmpty() && it.people.isNotEmpty() }

    val selected: List<EventCandidate> get() = input.people.mapNotNull { id -> candidates.find { it.id == id } }
    val nameMissing: Boolean get() = input.name.isBlank()
    val nameTooLong: Boolean get() = input.name.trim().length > EventRules.NAME_MAX
    val canSave: Boolean get() = !loading && !nameMissing && !nameTooLong
    val hasUnsavedChanges: Boolean get() = !loading && input != baseline
}

@HiltViewModel(assistedFactory = EventFormViewModel.Factory::class)
class EventFormViewModel @AssistedInject constructor(
    @Assisted key: EventForm,
    private val events: EventRepository,
    accounts: AccountRepository,
    settings: SettingsRepository,
    pickerSource: AccountPickerSource,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EventForm, EventFormViewModel>

    private val eventId: Long? = (key as? EventEdit)?.id

    /** The event as it was opened, null for a new one. */
    private val original = MutableStateFlow<Event?>(null)
    private val form = MutableStateFlow(EventFormUiState(isEdit = eventId != null))

    val state: StateFlow<EventFormUiState> = combine(
        form, original, accounts.observeAll(), settings.displayCurrency, pickerSource.observe(),
    ) { form, event, accounts, display, picker ->
        val currency = formCurrency(null, display.currency)
        form.copy(
            candidates = candidates(event, accounts.map { it.account }, form.input.typed, currency),
            busy = event?.people.orEmpty().filter { it.id in event!!.busyPeople }.map { EventParty.idOf(it) }.toSet(),
            pickerData = picker,
            currency = currency,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value)

    init {
        viewModelScope.launch {
            val event = eventId?.let { events.get(it) }
            original.value = event
            val input = EventFormInput(event?.name.orEmpty(), event?.people.orEmpty().map { EventParty.idOf(it) })
            val last = if (eventId == null) events.observeAll().first().firstOrNull() else null
            form.update { it.copy(loading = false, input = input, baseline = input, lastEvent = last) }
        }
    }

    private fun candidates(event: Event?, accounts: List<Account>, typed: List<NewDebt>, currency: Currency) =
        eventCandidates(event?.people.orEmpty(), accounts, typed, currency)

    private fun change(edit: (EventFormInput) -> EventFormInput) = form.update { it.copy(input = edit(it.input)) }

    fun onName(name: String) = change { it.copy(name = name) }

    fun onToggle(id: Long) {
        if (id in state.value.busy) return
        change { input ->
            when (id) {
                !in input.people -> input.copy(people = input.people + id)
                // Someone typed here is forgotten once they are unticked.
                else -> input.copy(people = input.people - id, typed = input.typed.filter { it.id != id })
            }
        }
    }

    fun onAdd(name: String) {
        val current = state.value
        val person = newPerson(name, current.currency, current.candidates.map { it.account })
        change { it.copy(people = it.people + person.id, typed = it.typed + person) }
    }

    /** Chooses everybody who was in the last event: those with a debt by it, the others by their name. */
    fun onSamePeople() {
        val current = state.value
        val last = current.offered ?: return
        val debts = current.candidates.map { it.id }.toSet()
        val (known, named) = last.people.partition { it.account?.id in debts }
        val taken = current.candidates.map { it.account }.toMutableList()
        val typed = named.map { person -> newPerson(person.name, current.currency, taken).also { taken += it.toAccount() } }
        change { it.copy(people = known.mapNotNull { person -> person.account?.id } + typed.map { person -> person.id }, typed = typed) }
    }

    private var saving = false

    fun save() {
        val current = state.value
        if (saving || !current.canSave) return
        saving = true
        viewModelScope.launch {
            val people = current.selected.map { it.draft }
            val id = if (eventId == null) events.create(current.input.name, people) else eventId.also { events.update(it, current.input.name, people) }
            form.update { it.copy(savedId = id) }
        }
    }
}
