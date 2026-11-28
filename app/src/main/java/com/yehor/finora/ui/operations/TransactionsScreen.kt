package com.yehor.finora.ui.operations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.yehor.finora.ui.navigation.QuickActionEffect
import kotlinx.coroutines.channels.ReceiveChannel
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import com.yehor.finora.ui.navigation.shellBottomPadding

@Composable
fun TransactionsScreen(
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onAddTransfer: () -> Unit,
    onRepeat: (RepeatSource) -> Unit = {},
    onOpenTransaction: (TransactionItem) -> Unit,
    onExportCsv: (TransactionFilter) -> Unit = {},
    // Set when the list is a preset sub-screen: a back button before the title.
    onBack: (() -> Unit)? = null,
    viewModel: TransactionsViewModel,
    listState: LazyListState = rememberLazyListState(),
    // Long press on the Transactions tab: focuses the search field. Null when this is not the tab root.
    quickSearchEvents: ReceiveChannel<Unit>? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pagedItems = viewModel.pagedTransactions.collectAsLazyPagingItems()
    var sortSheetOpen by rememberSaveable { mutableStateOf(false) }
    var categorySheetOpen by rememberSaveable { mutableStateOf(false) }
    var tagSheetOpen by rememberSaveable { mutableStateOf(false) }
    var sectionSheet by rememberSaveable { mutableStateOf<FilterSection?>(null) }
    var dateSheetOpen by rememberSaveable { mutableStateOf(false) }
    var searchInput by rememberSaveable { mutableStateOf(state.filter.text) }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // show() matters when the field already has focus but the keyboard was dismissed.
    val focusSearch: () -> Unit = { if (searchFocus.requestFocus()) keyboard?.show() }
    QuickActionEffect(quickSearchEvents) { focusSearch() }
    val snackbarHostState = remember { SnackbarHostState() }
    val amountDroppedMessage = stringResource(R.string.filter_amount_dropped)

    LaunchedEffect(Unit) {
        viewModel.amountRangeDropped.collect { snackbarHostState.showSnackbar(amountDroppedMessage) }
    }
    LaunchedEffect(Unit) {
        // Follows the view model both ways: a reset empties the field, a restore refills it (before the debounce too).
        viewModel.searchText.collect { if (it != searchInput) searchInput = it }
    }
    LaunchedEffect(state.filter.text) {
        if (state.filter.text.isEmpty()) searchInput = ""
    }
    LaunchedEffect(Unit) {
        viewModel.scrollToTopRequests.collect {
            // Wait for the reset filter's rows: until they are shown the list still holds the old ones. Same rows
            // after the reset: no change comes, hence the timeout.
            withTimeoutOrNull(RESET_RELOAD_TIMEOUT) {
                snapshotFlow { pagedItems.itemSnapshotList }.drop(1).first()
            }
            // requestScrollToItem, not scrollToItem: the list has not recomposed with the new rows yet, and on that
            // pass it would keep its old first row by key (seen on device: index 0 -> 127). The request wins over that.
            listState.requestScrollToItem(0)
        }
    }

    // The shell draws the floating add button; this screen only says what it opens.
    val latestAddExpense by rememberUpdatedState(onAddExpense)
    val latestAddIncome by rememberUpdatedState(onAddIncome)
    val latestAddTransfer by rememberUpdatedState(onAddTransfer)
    // A transfer needs two different active accounts.
    val canTransfer = state.accounts.count { it.status == AccountStatus.ACTIVE } >= 2
    val expenseLabel = stringResource(R.string.transaction_kind_expense)
    val incomeLabel = stringResource(R.string.transaction_kind_income)
    val transferLabel = stringResource(R.string.transaction_kind_transfer)
    val speedDial = remember(canTransfer, expenseLabel, incomeLabel, transferLabel) {
        // Listed top to bottom; the last item sits nearest the button.
        buildList {
            if (canTransfer) add(SpeedDialItem(transferLabel, AppIcons.Transfer, { latestAddTransfer() }))
            add(SpeedDialItem(incomeLabel, AppIcons.Add, { latestAddIncome() }))
            add(SpeedDialItem(expenseLabel, AppIcons.Remove, { latestAddExpense() }))
        }
    }
    // Long press repeats the newest transaction; with none yet there is nothing to repeat and it opens the dial.
    val lastRepeatable by viewModel.lastRepeatable.collectAsStateWithLifecycle()
    val latestOnRepeat by rememberUpdatedState(onRepeat)
    val repeatSource = lastRepeatable
    BindShellFab(
        listState,
        speedDial,
        stringResource(R.string.transactions_add),
        onLongClick = repeatSource?.let { src -> { latestOnRepeat(src) } },
    ) { latestAddExpense() }

    // Rows come from the snapshot the sections are built from. The list asks for item keys outside composition, after
    // Paging has already shrunk its data (a new search) but before the sections are rebuilt; reading live data there
    // went past its end.
    val rows = pagedItems.itemSnapshotList
    val source = RowSource(
        count = rows.size,
        peek = { rows.getOrNull(it) },
        // get() lets Paging prefetch; for an index the live data no longer has, the snapshot's row is shown.
        get = { if (it < pagedItems.itemCount) pagedItems[it] else rows.getOrNull(it) },
        endReached = pagedItems.loadState.append.endOfPaginationReached,
    )

    Box(Modifier.fillMaxSize()) {
        TransactionsContent(
            state = state,
            source = source,
            isLoading = pagedItems.loadState.refresh is LoadState.Loading,
            searchInput = searchInput,
            listState = listState,
            searchFocus = searchFocus,
            onPullToSearch = focusSearch,
            onSearchInput = {
                searchInput = it
                viewModel.onSearchText(it)
            },
            onFilterChange = viewModel::onFilterChange,
            onClearFilters = viewModel::clearFilters,
            onOpenSort = { sortSheetOpen = true },
            onOpenDate = { dateSheetOpen = true },
            onOpenCategories = { categorySheetOpen = true },
            onOpenTags = { tagSheetOpen = true },
            onOpenSection = { sectionSheet = it },
            onAdd = onAddExpense,
            onOpenTransaction = onOpenTransaction,
            onExportCsv = { onExportCsv(state.filter) },
            onBack = onBack,
        )
        // Above the shell FAB (drawn over this screen), so the message never hides under it.
        FinoraSnackbarHost(
            snackbarHostState, Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = shellBottomPadding + ShellFabClearance))
    }

    if (categorySheetOpen) {
        CategoryFilterSheet(
            filter = state.filter,
            categories = state.categories,
            onFilterChange = viewModel::onFilterChange,
            onDismiss = { categorySheetOpen = false },
        )
    }
    if (tagSheetOpen) {
        TagFilterSheet(
            filter = state.filter,
            tags = state.tags,
            usage = state.tagUsage,
            onFilterChange = viewModel::onFilterChange,
            onDismiss = { tagSheetOpen = false },
        )
    }
    if (sortSheetOpen) {
        SortSheet(
            sort = state.sort,
            amountAvailable = state.scopeCurrency != null,
            onSelect = viewModel::onSortChange,
            onDismiss = { sortSheetOpen = false },
        )
    }
    sectionSheet?.let { section ->
        TransactionFilterSheet(
            filter = state.filter,
            accounts = state.accounts,
            categories = state.categories,
            tags = state.tags,
            earliest = state.firstDate,
            onApply = viewModel::onFilterChange,
            onDismiss = { sectionSheet = null },
            sections = setOf(section),
        )
    }
    if (dateSheetOpen) {
        DateFilterSheet(
            filter = state.filter,
            earliest = state.firstDate,
            onApply = { from, to -> viewModel.onFilterChange(state.filter.copy(from = from, toExclusive = to)) },
            onDismiss = { dateSheetOpen = false },
        )
    }
}

/** The screen without ViewModel, sheets or shell: title row, search, filter pills, then the list or an empty state. */
@Composable
internal fun TransactionsContent(
    state: TransactionsUiState,
    source: RowSource,
    isLoading: Boolean,
    searchInput: String,
    listState: LazyListState,
    searchFocus: FocusRequester,
    onSearchInput: (String) -> Unit,
    onFilterChange: (TransactionFilter) -> Unit,
    onClearFilters: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenDate: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenSection: (FilterSection) -> Unit,
    onAdd: () -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onExportCsv: () -> Unit,
    onPullToSearch: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    Column(Modifier
        .fillMaxSize()
        .statusBarsPadding()) {
        TitleRow(onOpenSort = onOpenSort, onExportCsv = onExportCsv, onBack = onBack)
        SearchField(
            query = searchInput,
            onQueryChange = onSearchInput,
            placeholder = stringResource(R.string.transactions_search_hint),
            modifier = Modifier
                .padding(horizontal = FinoraSpacing.screen, vertical = 4.dp)
                .focusRequester(searchFocus),
        )
        FilterBar(
            state = state,
            onFilterChange = onFilterChange,
            onOpenDate = onOpenDate,
            onOpenCategories = onOpenCategories,
            onOpenTags = onOpenTags,
            onOpenSection = onOpenSection,
            onClearAll = onClearFilters,
        )
        val isEmpty = source.count == 0
        when {
            isEmpty && isLoading -> Box(Modifier.fillMaxSize())
            isEmpty -> TransactionsEmptyState(
                filtered = state.filter.isActive,
                onClearFilters = onClearFilters,
                onAdd = onAdd,
                modifier = Modifier.padding(bottom = shellBottomPadding),
            )
            else -> TransactionsList(state, source, listState, onOpenTransaction, onPullToSearch)
        }
    }
}

@Composable
private fun TitleRow(onOpenSort: () -> Unit, onExportCsv: () -> Unit, onBack: (() -> Unit)?) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        // With a back button the row starts like TopBar: 12dp, then the button's own hit area.
        Modifier.padding(start = if (onBack != null) 12.dp else FinoraSpacing.screen, end = 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundIconButton(AppIcons.Back, stringResource(R.string.navigate_back), onBack)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            stringResource(R.string.transactions_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        RoundIconButton(AppIcons.Sort, stringResource(R.string.sort_title), onOpenSort)
        Box {
            RoundIconButton(AppIcons.More, stringResource(R.string.action_more_options), { menuOpen = true })
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.transactions_export_csv)) },
                    onClick = {
                        menuOpen = false
                        onExportCsv()
                    },
                )
            }
        }
    }
}

/** How long a re-tap reset waits for its rows before it scrolls to the top anyway. */
private val RESET_RELOAD_TIMEOUT = 1.seconds

// ---- Previews ----

private const val PREVIEW_DAY_MS = 86_400_000L

private fun previewData(): Pair<TransactionsUiState, List<TransactionListRow>> {
    val usd = CurrencyRegistry.get("USD")
    val uah = CurrencyRegistry.get("UAH")
    fun account(id: Long, name: String, currency: com.yehor.finora.domain.money.Currency) =
        Account(id, name, currency, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)
    fun category(id: Long, name: String, icon: String, color: Long, type: CategoryType = CategoryType.EXPENSE) =
        Category(id, name, icon, color, type, null, 0)
    val mono = account(1, "Monobank", usd)
    val cash = account(2, "Cash", usd)
    val uahCard = account(3, "Privat", uah)
    val groceries = category(1, "Groceries", "shopping", 0xFF00E599)
    val cafes = category(2, "Cafes", "food", 0xFFC4A0FF)
    val salary = category(3, "Salary", "income", 0xFF4DA3FF, CategoryType.INCOME)
    val trip = Tag(1, "trip", null, 0)
    val now = System.currentTimeMillis()
    fun tx(
        id: Long,
        type: OperationType,
        daysAgo: Long,
        description: String?,
        category: Category?,
        vararg entries: TransactionEntryView,
        tags: List<Tag> = emptyList(),
    ) = TransactionItem(
        id, type, now - daysAgo * PREVIEW_DAY_MS, description, category, listOfNotNull(category), tags,
        entries.toList(), 0, 0,
    )
    fun usd(minor: Long) = Money(minor, usd)

    val rows = listOf(
        TransactionListRow.Header(DayGroup.Today),
        TransactionListRow.Entry(tx(1, OperationType.EXPENSE, 0, "Silpo", groceries, TransactionEntryView(mono, usd(-6420)), tags = listOf(trip))),
        TransactionListRow.Entry(tx(2, OperationType.EXPENSE, 0, "Coffee", cafes, TransactionEntryView(cash, usd(-1000)))),
        TransactionListRow.Header(DayGroup.Yesterday),
        TransactionListRow.Entry(tx(3, OperationType.INCOME, 1, "Salary", salary, TransactionEntryView(mono, usd(260000)))),
        TransactionListRow.Entry(
            tx(
                4, OperationType.TRANSFER, 1, null, null,
                TransactionEntryView(uahCard, Money(-400000, uah)), TransactionEntryView(cash, usd(9650)),
            ),
        ),
        TransactionListRow.Header(DayGroup.Date(LocalDate.now().minusDays(5))),
        TransactionListRow.Entry(tx(5, OperationType.EXPENSE, 5, null, null, TransactionEntryView(cash, usd(-2500)))),
    )
    val state = TransactionsUiState(
        accounts = listOf(mono, cash, uahCard),
        categories = listOf(groceries, cafes, salary),
        tags = listOf(trip),
    )
    return state to rows
}

@Composable
private fun TransactionsPreviewContent(dark: Boolean, mode: PreviewMode) {
    val (base, allRows) = remember { previewData() }
    val usd = CurrencyRegistry.get("USD")
    val state = when (mode) {
        PreviewMode.LIST -> base
        PreviewMode.EMPTY -> base
        PreviewMode.FILTERED_EMPTY -> base.copy(filter = TransactionFilter(types = setOf(OperationType.INCOME), text = "rent"))
    }
    val rows = if (mode == PreviewMode.LIST) allRows else emptyList()
    val withSummary = if (mode == PreviewMode.LIST) {
        state.copy(
            filter = TransactionFilter(types = setOf(OperationType.EXPENSE)),
            summary = listOf(CurrencySummary(usd, Money(266000, usd), Money(142000, usd), 5)),
        )
    } else {
        state
    }
    PreviewTheme(dark) {
        Box(Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)) {
            TransactionsContent(
                state = withSummary,
                source = RowSource(rows.size, { rows.getOrNull(it) }, { rows.getOrNull(it) }, endReached = true),
                isLoading = false,
                searchInput = withSummary.filter.text,
                listState = rememberLazyListState(),
                searchFocus = remember { FocusRequester() },
                onPullToSearch = {},
                onSearchInput = {},
                onFilterChange = {},
                onClearFilters = {},
                onOpenSort = {},
                onOpenDate = {},
                onOpenCategories = {},
                onOpenTags = {},
                onOpenSection = {},
                onAdd = {},
                onOpenTransaction = {},
                onExportCsv = {},
            )
        }
    }
}

private enum class PreviewMode { LIST, EMPTY, FILTERED_EMPTY }

@Preview(showBackground = true, heightDp = 780)
@Composable
private fun TransactionsListLightPreview() = TransactionsPreviewContent(dark = false, PreviewMode.LIST)

@Preview(showBackground = true, backgroundColor = 0xFF121314, heightDp = 780)
@Composable
private fun TransactionsListDarkPreview() = TransactionsPreviewContent(dark = true, PreviewMode.LIST)

@Preview(showBackground = true, heightDp = 560)
@Composable
private fun TransactionsEmptyLightPreview() = TransactionsPreviewContent(dark = false, PreviewMode.EMPTY)

@Preview(showBackground = true, backgroundColor = 0xFF121314, heightDp = 560)
@Composable
private fun TransactionsEmptyDarkPreview() = TransactionsPreviewContent(dark = true, PreviewMode.EMPTY)

@Preview(showBackground = true, heightDp = 560)
@Composable
private fun TransactionsFilteredEmptyLightPreview() = TransactionsPreviewContent(dark = false, PreviewMode.FILTERED_EMPTY)

@Preview(showBackground = true, backgroundColor = 0xFF121314, heightDp = 560)
@Composable
private fun TransactionsFilteredEmptyDarkPreview() = TransactionsPreviewContent(dark = true, PreviewMode.FILTERED_EMPTY)
