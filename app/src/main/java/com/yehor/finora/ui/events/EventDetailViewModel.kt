package com.yehor.finora.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.model.OperationType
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is open over the event's page. */
sealed interface EventDialog {
    /** Who had what of a split purchase. */
    data class Purchase(val id: Long) : EventDialog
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
) {
    /** The purchase the open dialog is about; it may have been changed or deleted meanwhile. */
    val dialogPurchase: EventPurchase?
        get() {
            val id = when (dialog) {
                is EventDialog.Purchase -> dialog.id
                is EventDialog.TakeBack -> dialog.id
                else -> null
            }
            return event?.purchases?.find { it.id == id && it.isSplit }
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

    val state: StateFlow<EventDetailUiState> = combine(events.observe(key.id), accounts.observeAll(), dialog) { event, accounts, dialog ->
        EventDetailUiState(
            event = event,
            isMissing = event == null,
            balances = accounts.mapNotNull { row -> (row.balance as? Balance.Value)?.let { row.account.id to it.money } }.toMap(),
            dialog = dialog,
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
