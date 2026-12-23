package com.yehor.finora.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountDeletion
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountSection
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.OpeningDatePolicy
import com.yehor.finora.domain.account.moveAmongVisible
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.money.RecentCurrencies
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.designsystem.component.list.moved
import com.yehor.finora.ui.navigation.AccountEdit
import com.yehor.finora.ui.navigation.AccountForm
import com.yehor.finora.ui.navigation.KeyedFactory
import com.yehor.finora.ui.navigation.TabSharing
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import com.yehor.finora.ui.navigation.AccountDetail as AccountDetailRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

// ---- Accounts list ----

data class AccountsUiState(
    val loading: Boolean = true,
    val active: List<AccountWithBalance> = emptyList(),
    val archived: List<AccountWithBalance> = emptyList(),
    val valuation: ValuationCardState? = null,
    val displayCurrency: Currency? = null,
    /** Share of each active account in the total, for the split bar. */
    val shares: List<Pair<Long, Float>> = emptyList(),
    /** Sparkline and this-month change per active account; missing until the series arrive. */
    val trends: Map<Long, AccountTrend> = emptyMap(),
    /** True while the order is being edited; [active] and [layout] are then already in draft order. */
    val reordering: Boolean = false,
    val layout: AccountLayout = AccountLayout(),
    /** For the title of the Debts group; null shows no numbers. */
    val debtTotals: DebtTotals? = null,
) {
    /** [active] as it is drawn: by group, settled debts apart. */
    val sections: List<AccountSection<AccountWithBalance>> = layout.sections(active) { it.account }

    val canReorder: Boolean get() = sections.size > 1 || sections.any { it.open.size > 1 }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val repository: AccountRepository,
    rates: RateRepository,
    private val settings: SettingsRepository,
    analytics: AnalyticsRepository,
) : ViewModel() {

    // One flow for all accounts' series, so rows never run queries of their own. Debts show no trend.
    private val trends: Flow<Map<Long, AccountTrend>> = repository.observeAll()
        .map { list ->
            list.map { it.account }.filter { it.status == AccountStatus.ACTIVE && it.type != AccountType.DEBT }.map { it.id }
        }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            if (ids.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val buckets = trendBuckets(today, zone)
                val monthStart = today.withDayOfMonth(1)
                analytics.observeBalanceSeries(ids, buckets)
                    .map { series -> series.mapValues { accountTrend(it.value, monthStart) } }
            }
        }
        .onStart { emit(emptyMap()) }

    /** The order being edited: every active account, those not shown included, and the groups. */
    private data class Order(val ids: List<Long>, val groups: List<AccountGroup>)

    // Null outside reorder mode. Nothing is persisted until finishReorder.
    private val draft = MutableStateFlow<Order?>(null)
    private var startOrder: Order? = null

    /** The types chosen in the total's sheet: [temporary] ones last for this visit of the tab, the others are saved. */
    private data class TotalChoice(val types: Set<AccountType>, val temporary: Boolean)

    /** Null until the setting is read: a total of the default types would jump to the right one. */
    private val savedTypes = settings.totalTypes.stateIn<Set<AccountType>?>(viewModelScope, SharingStarted.Eagerly, null)
    private val totalChoice = MutableStateFlow<TotalChoice?>(null)
    private var tabVisit: Int? = null

    val state: StateFlow<AccountsUiState> = combine(
        combine(repository.observeAll(), repository.observeGroupOrder(), ::Pair),
        rates.observeTable(),
        settings.displayCurrency,
        trends,
        combine(draft, savedTypes.filterNotNull(), totalChoice, ::Triple),
    ) { (list, groupOrder), table, display, trendMap, (draftOrder, saved, choice) ->
        val (liveActive, archived) = list.partition { it.account.status == AccountStatus.ACTIVE }
        val active = if (draftOrder != null) applyDraftOrder(liveActive, draftOrder.ids) else liveActive
        val counted = choice?.types ?: saved
        val now = System.currentTimeMillis()
        AccountsUiState(
            loading = false,
            active = active,
            archived = archived,
            valuation = ValuationCardLogic.build(active, display.currency, table, now, counted, temporary = choice?.temporary == true),
            displayCurrency = display.currency,
            shares = accountShares(convertedBalances(active.filter { it.account.type in counted }, display.currency, table, now)),
            trends = trendMap,
            reordering = draftOrder != null,
            layout = AccountLayout(
                groupOrder = draftOrder?.groups ?: groupOrder,
                settledIds = active.filter { it.settled }.mapTo(HashSet()) { it.account.id },
            ),
            debtTotals = debtTotals(active.filter { it.account.type == AccountType.DEBT }, display.currency, table, now),
        )
    }
        .stateIn(viewModelScope, TabSharing, AccountsUiState())

    /** "Show now": counts [types] until the owner leaves the tab. */
    fun showTotal(types: Set<AccountType>) {
        val all = types + unlistedTypes()
        totalChoice.value = if (all == savedTypes.value) null else TotalChoice(all, temporary = true)
    }

    /** "By default": saves [types]. */
    fun saveTotalTypes(types: Set<AccountType>) {
        val all = types + unlistedTypes()
        // Held here as well, so the total does not jump back while the setting is being written.
        totalChoice.value = TotalChoice(all, temporary = false)
        viewModelScope.launch { settings.setTotalTypes(all) }
    }

    fun restoreTotal() {
        totalChoice.value = null
    }

    /** Called with the navigator's `tabVisit` whenever the tab shows; a new visit ends "Show now". */
    fun onTabVisit(visit: Int) {
        if (tabVisit != null && tabVisit != visit) totalChoice.value = null
        tabVisit = visit
    }

    /** Counted types the sheet does not list, because no account has them now: they keep their state. */
    private fun unlistedTypes(): Set<AccountType> {
        val listed = state.value.valuation?.types.orEmpty().map { it.type }.toSet()
        return savedTypes.value.orEmpty() - listed
    }

    fun startReorder() {
        if (draft.value != null || !state.value.canReorder) return
        startOrder = shownOrder()
        draft.value = startOrder
    }

    // Indices come from the list the UI shows, so moves are based on it (this also drops stale draft ids).
    private fun shownOrder() = Order(state.value.active.map { it.account.id }, state.value.layout.groupOrder)

    /** Moves an account within its [group]; settled debts and the other group keep their places. */
    fun moveAccount(group: AccountGroup, from: Int, to: Int) {
        if (draft.value == null) return
        val visible = state.value.sections.firstOrNull { it.group == group }?.open.orEmpty().map { it.account.id }
        val order = shownOrder()
        draft.value = order.copy(ids = moveAmongVisible(order.ids, visible, from, to))
    }

    fun moveGroup(from: Int, to: Int) {
        if (draft.value == null) return
        val moved = state.value.sections.map { it.group }.moved(from, to)
        draft.value = shownOrder().copy(groups = (moved + AccountGroup.entries).distinct())
    }

    fun finishReorder() {
        val final = draft.value ?: return
        draft.value = null
        if (final != startOrder) repository.saveOrder(final.ids, final.groups)
    }

    fun restore(accountId: Long) {
        viewModelScope.launch { repository.setArchived(accountId, false) }
    }
}

// ---- Account detail ----

sealed interface AccountDetailUiState {
    data object Loading : AccountDetailUiState
    data object Missing : AccountDetailUiState
    data class Loaded(
        val detail: AccountDetail,
        val scheduleCount: Int = 0,
        val recentTransactions: List<TransactionItem> = emptyList(),
        val trend: AccountTrend = AccountTrend(emptyList(), null),
        /** What a delete would do. */
        val deletion: AccountDeletion = AccountDeletion(),
    ) : AccountDetailUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = AccountDetailViewModel.Factory::class)
class AccountDetailViewModel @AssistedInject constructor(
    @Assisted route: AccountDetailRoute,
    private val repository: AccountRepository,
    transactionRepository: TransactionRepository,
    analytics: AnalyticsRepository,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<AccountDetailRoute, AccountDetailViewModel>

    private val accountId: Long = route.id

    private val trend: Flow<AccountTrend> = run {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        analytics.observeBalanceSeries(accountId, trendBuckets(today, zone))
            .catch { e -> if (e is MoneyOverflowException) emit(emptyList<BalancePoint>()) else throw e }
            .map { accountTrend(it, today.withDayOfMonth(1)) }
            .onStart { emit(AccountTrend(emptyList(), null)) }
    }

    val state: StateFlow<AccountDetailUiState> = combine(
        repository.observe(accountId),
        transactionRepository.observeRecent(TransactionFilter(accountIds = setOf(accountId)), RECENT_LIMIT),
        trend,
    ) { detail, recent, trend ->
        if (detail == null) {
            AccountDetailUiState.Missing
        } else {
            AccountDetailUiState.Loaded(
                detail,
                repository.scheduleCount(accountId),
                recent,
                trend,
                repository.deletionOf(accountId),
            )
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailUiState.Loading)

    private companion object {
        const val RECENT_LIMIT = 10
    }

    fun setArchived(archived: Boolean) {
        viewModelScope.launch { repository.setArchived(accountId, archived) }
    }

    fun delete() {
        viewModelScope.launch { repository.delete(accountId) }
    }
}

// ---- Account form ----

@HiltViewModel(assistedFactory = AccountEditViewModel.Factory::class)
class AccountEditViewModel @AssistedInject constructor(
    @Assisted route: AccountForm,
    private val repository: AccountRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<AccountForm, AccountEditViewModel>

    private val accountId: Long? = (route as? AccountEdit)?.id
    private val policy = OpeningDatePolicy(ZoneId.systemDefault())

    private val _state = MutableStateFlow(AccountFormState(isEdit = accountId != null))
    val state: StateFlow<AccountFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
        // State-only: unlike edit(), this must not clear the error flags.
        viewModelScope.launch {
            repository.observeCurrencyUsage().collect { usage ->
                val recent = RecentCurrencies.ordered(usage, settings.regionCurrencyCode())
                _state.update { it.copy(recentCurrencies = recent) }
            }
        }
    }

    fun policy(): OpeningDatePolicy = policy

    private suspend fun load() {
        if (accountId == null) {
            val usage = repository.observeCurrencyUsage().first()
            val region = settings.regionCurrencyCode()
            _state.update {
                it.copy(
                    loaded = true,
                    currency = AccountFormLogic.newAccountCurrency(false, it.currency, usage, region),
                    dateMillis = policy.defaultForNewAccount(System.currentTimeMillis()),
                )
            }
            return
        }
        val detail = repository.observe(accountId).first() ?: return
        val account = detail.account
        val opening = detail.openingBalance
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                loaded = true,
                name = account.name,
                type = account.type,
                currency = account.currency,
                icon = account.icon,
                color = account.color,
                description = account.description.orEmpty(),
                archived = account.status == AccountStatus.ARCHIVED,
                originalOpeningMinor = opening?.money?.amountMinor,
                earliestOtherEntryAt = detail.earliestOtherEntryAt,
                amountText = AccountFormLogic.amountTextOf(opening?.money?.amountMinor, account.currency),
                dateMillis = opening?.occurredAt ?: policy.defaultForExistingAccount(now, detail.earliestOtherEntryAt),
            )
        }
    }

    private fun edit(block: (AccountFormState) -> AccountFormState) {
        _state.update { block(it).copy(dateOrderRejected = false, saveFailed = false) }
    }

    fun onName(v: String) = edit { it.copy(name = v) }
    fun onType(v: AccountType) = edit { it.copy(type = v) }
    fun onCurrency(v: Currency) = edit { it.copy(currency = v) }
    fun onIcon(v: String) = edit { it.copy(icon = v) }
    fun onColor(v: Long) = edit { it.copy(color = v) }
    fun onDescription(v: String) = edit { it.copy(description = v) }
    fun onAmount(v: String) = edit { it.copy(amountText = v) }
    fun onDate(startOfDayMillis: Long) = edit { it.copy(dateMillis = startOfDayMillis) }

    fun save() {
        val s = _state.value
        val now = System.currentTimeMillis()
        if (!AccountFormLogic.canSave(s, policy, now)) return
        _state.update { it.copy(saving = true, dateOrderRejected = false, saveFailed = false) }
        viewModelScope.launch {
            val name = s.name.trim()
            val description = s.description.trim().ifEmpty { null }
            val openingMinor = if (AccountFormLogic.openingSectionEnabled(s)) AccountFormLogic.openingMinor(s) else null
            try {
                if (accountId == null) {
                    repository.create(
                        name = name, currencyCode = checkNotNull(s.currency).code, type = s.type.name,
                        icon = s.icon, color = s.color, description = description,
                        openingMinor = openingMinor, openingDate = policy.defaultForNewAccount(now), now = now,
                    )
                } else {
                    repository.updateWithOpeningBalance(
                        id = accountId, name = name, type = s.type.name, icon = s.icon, color = s.color,
                        description = description, openingMinor = openingMinor, openingDate = s.dateMillis, now = now,
                    )
                }
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: OpeningBalanceOrderException) {
                _state.update { it.copy(saving = false, dateOrderRejected = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }
}
