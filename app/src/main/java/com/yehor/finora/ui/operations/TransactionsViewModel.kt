package com.yehor.finora.ui.operations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import com.yehor.finora.domain.operation.DayGrouping
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.NormalizedFilter
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagWithUsage
import com.yehor.finora.ui.navigation.KeyedFactory
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.TabSharing
import com.yehor.finora.ui.navigation.TabSnapshot
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A row of the history list: a day header or a transaction. */
sealed interface TransactionListRow {
    val key: String

    data class Header(val group: DayGroup) : TransactionListRow {
        override val key: String get() = "header_$group"
    }

    data class Entry(val item: TransactionItem) : TransactionListRow {
        override val key: String get() = "entry_${item.id}"
    }
}

data class TransactionsUiState(
    val filter: TransactionFilter = TransactionFilter(),
    val sort: TransactionSort = TransactionSort.DATE_DESC,
    /** The single currency in scope, or null when the amount filter is unavailable. */
    val scopeCurrency: Currency? = null,
    /** The resolved display currency, which a mixed-currency amount sort converts to. */
    val displayCurrency: Currency? = null,
    val summary: List<CurrencySummary> = emptyList(),
    /** Converted line, only for a summary that spans several currencies. */
    val convertedSummary: ConvertedSummary? = null,
    val accounts: List<Account> = emptyList(),
    /** How the account filter draws [accounts]. */
    val accountLayout: AccountLayout = AccountLayout(),
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    /** Tag id to the number of transactions that carry it. */
    val tagUsage: Map<Long, Int> = emptyMap(),
    /** Date of the first transaction, the earliest year the date filter wheels offer. Null without data. */
    val firstDate: LocalDate? = null,
)

/** Totals of one [month], for the top of a list without a filter. [converted] is there when it has several currencies. */
data class MonthSummary(val month: YearMonth, val summary: List<CurrencySummary>, val converted: ConvertedSummary?, val display: Currency)

/** The list controls before a re-tap reset. [searchText] is the field as typed, which may be ahead of [filter]. */
data class TransactionsSnapshot(
    val filter: TransactionFilter,
    val sort: TransactionSort,
    val searchText: String,
) : TabSnapshot

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel(assistedFactory = TransactionsViewModel.Factory::class)
class TransactionsViewModel @AssistedInject constructor(
    /** Empty for the tab root; the preset's filter for a `TransactionsPreset`. */
    @Assisted private val initialFilter: TransactionFilter,
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    tagRepository: TagRepository,
    rateRepository: RateRepository,
    settingsRepository: SettingsRepository,
    clock: AnalyticsClock,
) : ViewModel(), ResettableTab {
    @AssistedFactory interface Factory : KeyedFactory<TransactionFilter, TransactionsViewModel>

    private val _filter = MutableStateFlow(initialFilter)
    private val _sort = MutableStateFlow(DEFAULT_SORT)
    private val _searchText = MutableStateFlow(DEFAULT_SEARCH)

    /** The search field as typed; the filter follows it after a pause. The screen clears its field when this empties. */
    val searchText: StateFlow<String> = _searchText.asStateFlow()
    private val _amountRangeDropped = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when an amount range was removed because more than one currency is now in scope. */
    val amountRangeDropped: SharedFlow<Unit> = _amountRangeDropped

    private val _scrollToTopRequests = Channel<Unit>(Channel.CONFLATED)

    /**
     * Emits after a re-tap reset and after a filter, sort or clear. The new rows load later than that, and the list
     * keeps its first visible row by key across that load, so the screen scrolls to the top once they
     * are shown, not right away.
     */
    val scrollToTopRequests: Flow<Unit> = _scrollToTopRequests.receiveAsFlow()

    // Each upstream is subscribed once and shared by normalized, summary, state and paging.
    private val accounts: Flow<List<Account>> = accountRepository.observeAll()
        .map { list -> list.map { it.account } }
        .distinctUntilChanged()
        .shareIn(viewModelScope, TabSharing, replay = 1)
    private val categories: Flow<List<Category>> = categoryRepository.observeAll()
        .shareIn(viewModelScope, TabSharing, replay = 1)
    private val tagsWithUsage: Flow<List<TagWithUsage>> = tagRepository.observeAllWithUsage()
        .distinctUntilChanged()
        .shareIn(viewModelScope, TabSharing, replay = 1)
    private val tags: Flow<List<Tag>> = tagsWithUsage
        .map { list -> list.map { it.tag } }
        .distinctUntilChanged()

    private val normalized: Flow<NormalizedFilter> = combine(_filter, _sort, accounts, categories, tags) { f, s, a, c, t ->
        FilterScope.normalize(f, s, a, c.map { it.id }.toSet(), t.map { it.id }.toSet())
    }.distinctUntilChanged()
        .shareIn(viewModelScope, TabSharing, replay = 1)

    private val summary: Flow<List<CurrencySummary>> = normalized
        .map { it.filter }
        .distinctUntilChanged()
        .flatMapLatest { filter ->
            if (filter.isActive) transactionRepository.observeSummary(filter) else flowOf(emptyList())
        }

    private val summaryWithConversion: Flow<Triple<List<CurrencySummary>, ConvertedSummary?, Currency>> = combine(
        summary,
        rateRepository.observeTable(),
        settingsRepository.displayCurrency,
    ) { s, table, display ->
        Triple(s, SummaryConversion.build(s, display.currency, table, System.currentTimeMillis()), display.currency)
    }

    /** The month that is now, null until it is loaded; only a look that shows it collects it. */
    val month: StateFlow<MonthSummary?> = combine(
        clock.days().map { YearMonth.from(it) }.distinctUntilChanged().flatMapLatest { month ->
            fun start(of: YearMonth) = of.atDay(1).atStartOfDay(clock.zone()).toInstant().toEpochMilli()
            transactionRepository.observeSummary(TransactionFilter(from = start(month), toExclusive = start(month.plusMonths(1))))
                .map { month to it }
        },
        rateRepository.observeTable(),
        settingsRepository.displayCurrency,
    ) { (month, summary), table, display ->
        MonthSummary(month, summary, SummaryConversion.build(summary, display.currency, table, clock.now()), display.currency)
    }.stateIn(viewModelScope, TabSharing, null)

    /** The newest repeatable operation, or null with no transactions; a long press on the add button repeats it. */
    val lastRepeatable: StateFlow<RepeatSource?> = transactionRepository.observeLastRepeatable()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val state: StateFlow<TransactionsUiState> = combine(
        normalized,
        combine(summaryWithConversion, transactionRepository.observeFirstDate(), ::Pair),
        combine(accounts, accountRepository.observeLayout(), ::Pair),
        categories,
        tagsWithUsage,
    ) { n, (s, firstDate), (a, layout), c, tu ->
        TransactionsUiState(
            filter = n.filter,
            sort = n.sort,
            scopeCurrency = n.scopeCurrency,
            summary = s.first,
            convertedSummary = s.second,
            displayCurrency = s.third,
            accounts = a,
            accountLayout = layout,
            categories = c,
            tags = tu.map { it.tag },
            tagUsage = tu.associate { it.tag.id to it.usageCount },
            firstDate = firstDate,
        )
    }.stateIn(viewModelScope, TabSharing, TransactionsUiState(filter = initialFilter))

    private val _jump = MutableStateFlow<Jump?>(null)
    private val _dayRequests = Channel<LocalDate>(Channel.CONFLATED)

    /** Emits a day to scroll to; its rows load after that. */
    val dayRequests: Flow<LocalDate> = _dayRequests.receiveAsFlow()

    val pagedTransactions: Flow<PagingData<TransactionListRow>> = combine(normalized, _jump) { n, jump ->
        // A jump is a place in one list only: another filter starts from the top.
        Triple(n.filter, n.sort, jump?.takeIf { it.filter == n.filter && it.sort == n.sort }?.start)
    }
        .distinctUntilChanged()
        .flatMapLatest { (filter, sort, start) ->
            transactionRepository.observePage(filter, sort, start).map { withDayHeaders(it, sort) }
        }
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            _searchText.debounce(300).distinctUntilChanged().collect { text ->
                _filter.value = _filter.value.copy(text = text)
            }
        }
        // Write the repaired filter back, so the sheet and the chips start from what is shown.
        viewModelScope.launch {
            normalized.collect { n ->
                if (n.filter != _filter.value) _filter.value = n.filter
                if (n.sort != _sort.value) _sort.value = n.sort
                if (n.amountRangeDropped) _amountRangeDropped.tryEmit(Unit)
            }
        }
    }

    fun onSearchText(text: String) {
        _searchText.value = text
    }

    /** The day the list shows for [day] with its filter: that one or the nearest with operations. Null for an empty list. */
    suspend fun dayShownFor(day: LocalDate): LocalDate? {
        val (lastBefore, firstFrom) = transactionRepository.daysAround(normalized.first().filter, day)
        return nearestDay(day, lastBefore, firstFrom)
    }

    /** Loads the list from a little before [day], however far that is, and asks the screen to scroll there. The filter stays. */
    fun jumpTo(day: LocalDate) {
        viewModelScope.launch {
            val n = normalized.first()
            val before = transactionRepository.rowsBefore(n.filter, n.sort, day)
            _jump.value = Jump(n.filter, n.sort, (before - ROWS_ABOVE_JUMP).coerceAtLeast(0))
            _dayRequests.trySend(day)
        }
    }

    // A new filter or sort shows its result from the top, where the summary card is.
    fun onFilterChange(filter: TransactionFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        _jump.value = null
        _scrollToTopRequests.trySend(Unit)
    }

    fun onSortChange(sort: TransactionSort) {
        if (sort == _sort.value) return
        _sort.value = sort
        _jump.value = null
        _scrollToTopRequests.trySend(Unit)
    }

    fun clearFilters() {
        _searchText.value = ""
        _filter.value = TransactionFilter()
        _jump.value = null
        _scrollToTopRequests.trySend(Unit)
    }

    /** The start state: the filter the screen was opened with (empty for the tab root), no search, newest first. */
    override fun resetToDefault(): TabSnapshot? {
        val snapshot = TransactionsSnapshot(_filter.value, _sort.value, _searchText.value)
        val wasFar = _jump.value != null
        _jump.value = null
        if (snapshot == TransactionsSnapshot(initialFilter, DEFAULT_SORT, DEFAULT_SEARCH)) {
            // The top of the list is not loaded yet.
            if (wasFar) _scrollToTopRequests.trySend(Unit)
            return null
        }
        _searchText.value = DEFAULT_SEARCH
        _filter.value = initialFilter
        _sort.value = DEFAULT_SORT
        _scrollToTopRequests.trySend(Unit)
        return snapshot
    }

    override fun restore(snapshot: TabSnapshot) {
        if (snapshot !is TransactionsSnapshot) return
        _jump.value = null
        _searchText.value = snapshot.searchText
        _filter.value = snapshot.filter
        _sort.value = snapshot.sort
    }

    /** Day headers only make sense when the list is ordered by date. */
    private fun withDayHeaders(data: PagingData<TransactionItem>, sort: TransactionSort): PagingData<TransactionListRow> {
        val rows = data.map<TransactionItem, TransactionListRow> { TransactionListRow.Entry(it) }
        if (sort != TransactionSort.DATE_DESC && sort != TransactionSort.DATE_ASC) return rows
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        return rows.insertSeparators { before, after ->
            val next = (after as? TransactionListRow.Entry)?.item ?: return@insertSeparators null
            val nextGroup = DayGrouping.group(next.occurredAt, now, zone)
            val previous = (before as? TransactionListRow.Entry)?.item
            if (previous == null || DayGrouping.group(previous.occurredAt, now, zone) != nextGroup) {
                TransactionListRow.Header(nextGroup)
            } else {
                null
            }
        }
    }

    /** The list of [filter] and [sort] is loaded from its row [start] on. */
    private data class Jump(val filter: TransactionFilter, val sort: TransactionSort, val start: Int)

    private companion object {
        /** Loaded above the day of a jump, so that its header is there from the start. */
        const val ROWS_ABOVE_JUMP = 20
        val DEFAULT_SORT = TransactionSort.DATE_DESC
        const val DEFAULT_SEARCH = ""
    }
}
