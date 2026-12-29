package com.yehor.finora.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.balances
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.SettleRoutes
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.fewerTransfers
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.event.toggled
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.navigation.EventDetail
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What is open over the event's page. */
sealed interface EventDialog {
    /** Who had what of a purchase, split or not. */
    data class Purchase(val id: Long) : EventDialog

    /** What a line of "who owes whom" is made of; ids of people, null for me. */
    data class Line(val fromId: Long?, val toId: Long?, val currency: Currency) : EventDialog {
        constructor(line: Owed) : this(line.from?.id, line.to?.id, line.amount.currency)
    }

    /** Who paid and who had what, over everything that is split. */
    data object Balances : EventDialog

    /** Who settles up through whom. */
    data object Routes : EventDialog
    data class TakeBack(val id: Long) : EventDialog
    data object Delete : EventDialog

    /** Expenses of mine that can be put into the event. */
    data object Expenses : EventDialog
}

data class EventDetailUiState(
    val event: Event? = null,
    /** The event is gone: the page closes. */
    val isMissing: Boolean = false,
    /** Current balance per account id. */
    val balances: Map<Long, Money> = emptyMap(),
    val dialog: EventDialog? = null,
    /** How many payments are left now, and how many there would be with the debts folded; null when that saves nothing. */
    val fewest: Pair<Int, Int>? = null,
    /** Accounts of mine that money can come back to, the likeliest first. */
    val moneyAccounts: List<Account> = emptyList(),
) {
    /** The line the open sheet explains; it is gone once it is paid, or the debts were folded another way. */
    val dialogLine: Owed?
        get() = (dialog as? EventDialog.Line)?.let { open ->
            event?.owed()?.find { it.from?.id == open.fromId && it.to?.id == open.toId && it.amount.currency == open.currency }
        }

    /** Where the money of [line] goes, or comes from: the account used last, but rather one in the same currency. */
    fun accountFor(line: Owed): Account? = moneyAccounts.firstOrNull { it.currency == line.amount.currency } ?: moneyAccounts.firstOrNull()

    /** The purchase the open dialog is about; it may have been changed or deleted meanwhile. */
    val dialogPurchase: EventPurchase?
        get() {
            val id = when (dialog) {
                is EventDialog.Purchase -> dialog.id
                is EventDialog.TakeBack -> dialog.id
                else -> null
            }
            return event?.purchases?.find { it.id == id && (it.isSplit || dialog is EventDialog.Purchase) }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = EventDetailViewModel.Factory::class)
class EventDetailViewModel @AssistedInject constructor(
    @Assisted private val key: EventDetail,
    private val events: EventRepository,
    accounts: AccountRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EventDetail, EventDetailViewModel>

    private val dialog = MutableStateFlow<EventDialog?>(null)
    private val query = MutableStateFlow("")

    /** The account the latest entry was paid from. */
    private val lastUsed = flow { emit(transactions.defaultAccountId()) }

    val state: StateFlow<EventDetailUiState> = combine(events.observe(key.id), accounts.observeAll(), dialog, lastUsed) { event, accounts, dialog, lastUsed ->
        val balances = accounts.balances()
        EventDetailUiState(
            event = event,
            isMissing = event == null,
            balances = balances,
            dialog = dialog,
            fewest = event?.fewerTransfers(balances::get),
            moneyAccounts = accounts.map { it.account }
                .filter { it.status == AccountStatus.ACTIVE && it.type != AccountType.DEBT }.sortedByDescending { it.id == lastUsed },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventDetailUiState())

    /** My latest expenses that are in no event, while the sheet is open; searched by [onSearch]. */
    val expenses: Flow<List<TransactionItem>> = combine(
        query.flatMapLatest { text ->
            transactions.observeRecent(TransactionFilter(types = setOf(OperationType.EXPENSE), text = text.trim()), EXPENSES_LOADED)
        },
        // My shares of other people's purchases are in their events already, whatever account pays them now.
        events.observeAll().map { all -> all.flatMap { it.purchases }.mapNotNull { (it as? TheirPurchase)?.expense?.id }.toSet() },
    ) { items, written ->
        items.filter { it.event == null && it.id !in written && it.payer.account.type != AccountType.DEBT }.take(EXPENSES_SHOWN)
    }

    fun open(dialog: EventDialog) {
        query.value = ""
        this.dialog.value = dialog
    }

    fun onSearch(text: String) {
        query.value = text
    }

    fun onDismiss() {
        dialog.value = null
    }

    fun addExpenses(ids: Set<Long>) {
        onDismiss()
        viewModelScope.launch { ids.forEach { events.setEvent(it, key.id) } }
    }

    /** One tap after another: each starts from what the one before has stored. */
    private val planning = Mutex()

    /** A tap on somebody's pill of a purchase that isn't split, null for me. */
    fun onToggleParty(purchase: EventPurchase, person: EventPerson?) {
        viewModelScope.launch {
            planning.withLock {
                // Read anew: the screen may not have followed the last tap yet.
                val event = events.get(key.id) ?: return@launch
                val current = event.purchases.find { it.id == purchase.id } ?: return@launch
                events.savePlan(current.id, current.toggled(person, event.people))
            }
        }
    }

    fun onRoutes(routes: SettleRoutes) {
        onDismiss()
        viewModelScope.launch { events.setRoutes(key.id, routes) }
    }

    fun onFewestTransfers(on: Boolean) {
        viewModelScope.launch { events.setFewestTransfers(key.id, on) }
    }

    fun onConfirmTakeBack() {
        val id = (dialog.value as? EventDialog.TakeBack)?.id ?: return
        onDismiss()
        viewModelScope.launch { events.takeBack(id) }
    }

    fun onConfirmDelete() {
        dialog.update { null }
        viewModelScope.launch { events.delete(key.id) }
    }

    private companion object {
        /** Loaded with a reserve, since those in events and paid from debts are dropped. */
        const val EXPENSES_LOADED = 200
        const val EXPENSES_SHOWN = 50
    }
}
