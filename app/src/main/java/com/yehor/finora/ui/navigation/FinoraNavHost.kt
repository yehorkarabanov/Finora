package com.yehor.finora.ui.navigation

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FabScroll
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.theme.grainyBackground
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.yehor.finora.R
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.accounts.AccountDetailViewModel
import com.yehor.finora.ui.accounts.AccountEditViewModel
import com.yehor.finora.ui.analytics.AccountAnalyticsViewModel
import com.yehor.finora.ui.analytics.StatisticsViewModel
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.categories.CategoryEditViewModel
import com.yehor.finora.ui.data.CsvExportViewModel
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.TransactionEditViewModel
import com.yehor.finora.ui.operations.TransactionsViewModel
import com.yehor.finora.ui.operations.TransferEditViewModel
import com.yehor.finora.ui.recurring.RecurringDetailViewModel
import com.yehor.finora.ui.recurring.RecurringEditViewModel
import com.yehor.finora.ui.accounts.AccountDetailScreen
import com.yehor.finora.ui.accounts.AccountEditScreen
import com.yehor.finora.ui.accounts.AccountsScreen
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.analytics.AccountAnalyticsScreen
import com.yehor.finora.ui.analytics.DashboardActions
import com.yehor.finora.ui.analytics.DashboardScreen
import com.yehor.finora.ui.analytics.StatisticsActions
import com.yehor.finora.ui.analytics.StatisticsScreen
import com.yehor.finora.ui.categories.CategoriesScreen
import com.yehor.finora.ui.categories.CategoryEditScreen
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.operations.TransactionEditScreen
import com.yehor.finora.ui.operations.TransactionsScreen
import com.yehor.finora.ui.recurring.RecurringDetailScreen
import com.yehor.finora.ui.recurring.RecurringEditScreen
import com.yehor.finora.ui.recurring.RecurringScreen
import com.yehor.finora.ui.tags.TagsScreen
import com.yehor.finora.ui.settings.SettingsScreen
import com.yehor.finora.ui.data.CsvExportScreen
import com.yehor.finora.ui.data.DataScreen

@Composable
fun FinoraShell(shellViewModel: ShellViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    // Full-screen forms with their own bottom CTA hide the bar (FinoraRoute.showsBottomBar).
    val showBottomBar = remember(backStackEntry) { backStackEntry?.finoraRoute()?.showsBottomBar ?: true }
    val fabController = remember { ShellFabController() }
    var showMore by remember { mutableStateOf(false) }

    val outcome = shellViewModel.restoreOutcome
    val accounts = outcome?.summary?.accounts ?: 0
    val transactions = outcome?.summary?.transactions ?: 0
    val outcomeMessage = when {
        outcome == null -> null
        outcome.success -> stringResource(
            R.string.data_restore_outcome_success,
            pluralStringResource(R.plurals.data_restore_outcome_accounts, accounts, accounts),
            pluralStringResource(R.plurals.data_restore_outcome_transactions, transactions, transactions),
        )
        else -> stringResource(R.string.data_restore_outcome_failed)
    }
    LaunchedEffect(outcomeMessage) {
        if (outcomeMessage != null) snackbarHostState.showSnackbar(outcomeMessage)
    }

    CompositionLocalProvider(
        LocalShellFab provides fabController,
        LocalOpenMore provides { showMore = true },
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // Content clears the floating bar (and the system nav inset) while it is visible.
            val contentModifier = if (showBottomBar) {
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = ShellContentBottomPaddingDp.dp)
            } else {
                Modifier
            }
            FinoraNavHost(navController, contentModifier)

            if (showBottomBar) {
                BottomFade(Modifier.align(Alignment.BottomCenter))
                val items = Tab.entries.map {
                    NavBarItem(stringResource(it.label), it.icon, it.selectedIcon)
                }
                FinoraNavBar(
                    items = items,
                    selectedIndex = tabFor(backStackEntry?.destination)?.ordinal ?: -1,
                    onSelect = { index ->
                        // Always open the tab's root screen. Sub-screens opened earlier in the tab
                        // are discarded, not saved and restored.
                        navController.navigate(Tab.entries[index].root) {
                            popUpTo(navController.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                ShellFabHost(fabController)
            }

            // Drawn after the FAB host so it stays on top; lifted over the FAB while a screen binds one.
            SnackbarHost(
                snackbarHostState,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        bottom = if (showBottomBar) shellSnackbarBottom(fabBound = fabController.registration != null) else 0.dp,
                    ),
            )
        }

        if (showMore) {
            MoreSheet(
                onDismiss = { showMore = false },
                onNavigate = { target ->
                    showMore = false
                    navController.navigate(target) { launchSingleTop = true }
                },
            )
        }
    }
}

/** Fade from the page background so scrolling content dissolves behind the floating bar. */
@Composable
private fun BottomFade(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier
            .fillMaxWidth()
            .height(110.dp + inset)
            .grainyBackground(Brush.verticalGradient(listOf(Color.Transparent, background))),
    )
}

/** Renders the FAB registered by the current screen; owns the speed-dial expanded state and scroll-driven mode. */
@Composable
private fun ShellFabHost(controller: ShellFabController) {
    val registration = controller.registration ?: return
    var mode by remember { mutableStateOf(FabMode.EXTENDED) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(registration.listState) {
        val list = registration.listState
        mode = FabMode.EXTENDED
        expanded = false
        var prevIndex = list.firstVisibleItemIndex
        var prevOffset = list.firstVisibleItemScrollOffset
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            val delta = when {
                index == prevIndex -> (offset - prevOffset).toFloat()
                index > prevIndex -> FabScroll.FLING_PX + 1f
                else -> -FabScroll.FLING_PX - 1f
            }
            prevIndex = index
            prevOffset = offset
            mode = FabScroll.next(mode, index == 0, offset, delta)
            if (mode == FabMode.HIDDEN) expanded = false
        }
    }

    val dial = registration.items?.map { item ->
        item.copy(onClick = {
            expanded = false
            item.onClick()
        })
    }
    AddFab(
        mode = mode,
        expanded = expanded,
        onToggle = { if (dial == null) registration.onClick() else expanded = !expanded },
        label = registration.label,
        speedDial = dial,
    )
}

@Composable
private fun FinoraNavHost(navController: NavHostController, modifier: Modifier) {
    NavHost(
        navController = navController,
        startDestination = DashboardRoute,
        modifier = modifier,
    ) {
        composable<DashboardRoute> {
            DashboardScreen(
                DashboardActions(
                    onAddTransaction = { navController.navigate(TransactionNew()) },
                    onAddIncome = { navController.navigate(TransactionNew(EditorMode.INCOME)) },
                    onAddTransfer = { navController.navigate(TransactionNew(EditorMode.TRANSFER)) },
                    onAddAccount = { navController.navigate(AccountNew) },
                    onOpenTransactions = { navController.openTransactions(it) },
                    onOpenTransaction = { navController.navigate(openRoute(it)) },
                    onOpenSchedule = { navController.navigate(RecurringDetail(it)) },
                    onOpenRecurring = { navController.navigate(Recurring) },
                ),
            )
        }
        composable<TransactionsRoute> {
            TransactionsEntry(navController, TransactionFilter())
        }
        composable<TransactionsPreset> { entry ->
            TransactionsEntry(navController, entry.toRoute<TransactionsPreset>().initialFilter())
        }
        composable<AccountsRoute> {
            AccountsScreen(
                onOpen = { navController.navigate(AccountDetail(it)) },
                onAdd = { navController.navigate(AccountNew) },
                onAddTransfer = { navController.navigate(TransactionNew(EditorMode.TRANSFER)) },
            )
        }
        composable<AccountNew> {
            AccountEditScreen(
                onBack = { navController.popBackStack() },
                viewModel = keyedViewModel<AccountEditViewModel.Factory, _, _>(AccountNew),
            )
        }
        composable<AccountDetail> { entry ->
            AccountDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(AccountEdit(it)) },
                onTransfer = { navController.navigate(TransactionNew(EditorMode.TRANSFER, sourceAccountId = it)) },
                onAddExpense = { navController.navigate(TransactionNew(sourceAccountId = it)) },
                onAddIncome = { navController.navigate(TransactionNew(EditorMode.INCOME, sourceAccountId = it)) },
                onOpenTransaction = { navController.navigate(openRoute(it)) },
                onOpenStatistics = { navController.navigate(AccountAnalytics(it)) },
                onShowAllTransactions = { accountId ->
                    navController.navigate(TransactionsPreset.forAccount(accountId)) {
                        launchSingleTop = true
                        restoreState = false
                    }
                },
                viewModel = keyedViewModel<AccountDetailViewModel.Factory, _, _>(entry.toRoute<AccountDetail>()),
            )
        }
        composable<AccountEdit> { entry ->
            AccountEditScreen(
                onBack = { navController.popBackStack() },
                viewModel = keyedViewModel<AccountEditViewModel.Factory, _, _>(entry.toRoute<AccountEdit>()),
            )
        }
        composable<TransactionNew> { entry ->
            val args = entry.toRoute<TransactionNew>().toEditorArgs()
            TransactionEditScreen(
                onBack = { navController.popBackStack() },
                onNavigateCreateCategory = { type -> navController.navigate(categoryForForm(type)) },
                viewModel = keyedViewModel<TransactionEditViewModel.Factory, _, _>(args),
                transferViewModel = keyedViewModel<TransferEditViewModel.Factory, _, _>(args),
            )
        }
        composable<TransactionEdit> { entry ->
            val args = entry.toRoute<TransactionEdit>().toEditorArgs()
            TransactionEditScreen(
                onBack = { navController.popBackStack() },
                onDuplicate = { id, mode ->
                    navController.navigate(TransactionNew(kind = mode, duplicateOf = id)) {
                        popUpTo<TransactionEdit> { inclusive = true }
                    }
                },
                onNavigateCreateCategory = { type -> navController.navigate(categoryForForm(type)) },
                onOpenSchedule = { navController.navigate(RecurringDetail(it)) },
                viewModel = keyedViewModel<TransactionEditViewModel.Factory, _, _>(args),
                transferViewModel = keyedViewModel<TransferEditViewModel.Factory, _, _>(args),
            )
        }
        composable<StatisticsRoute> {
            StatisticsEntry(navController, StatisticsPreset(StatsTab.EXPENSES))
        }
        composable<StatisticsPreset> { entry ->
            StatisticsEntry(navController, entry.toRoute<StatisticsPreset>())
        }
        composable<AccountAnalytics> { entry ->
            AccountAnalyticsScreen(
                onBack = { navController.popBackStack() },
                onOpenTransaction = { navController.navigate(openRoute(it)) },
                onShowAll = { navController.openTransactions(it) },
                viewModel = keyedViewModel<AccountAnalyticsViewModel.Factory, _, _>(entry.toRoute<AccountAnalytics>()),
            )
        }
        composable<Categories> {
            CategoriesScreen(
                onBack = { navController.popBackStack() },
                onAdd = { type, parentId -> navController.navigate(CategoryNew(type, parentId)) },
                onEdit = { navController.navigate(CategoryEdit(it)) },
                onReviewTransactions = { categoryId ->
                    navController.navigate(TransactionsPreset.forCategory(categoryId)) {
                        launchSingleTop = true
                        restoreState = false
                    }
                },
            )
        }
        composable<CategoryNew> { entry ->
            val route = entry.toRoute<CategoryNew>()
            CategoryEditScreen(
                onBack = { navController.popBackStack() },
                onCreated = { id ->
                    if (route.returnResult) {
                        navController.previousBackStackEntry?.savedStateHandle?.set(CREATED_CATEGORY_ID_KEY, id)
                    }
                    navController.popBackStack()
                },
                viewModel = keyedViewModel<CategoryEditViewModel.Factory, _, _>(route),
            )
        }
        composable<CategoryEdit> { entry ->
            CategoryEditScreen(
                onBack = { navController.popBackStack() },
                viewModel = keyedViewModel<CategoryEditViewModel.Factory, _, _>(entry.toRoute<CategoryEdit>()),
            )
        }
        composable<Tags> {
            TagsScreen(
                onBack = { navController.popBackStack() },
                onShowTransactions = { tagId ->
                    navController.navigate(TransactionsPreset.forTag(tagId)) {
                        launchSingleTop = true
                        restoreState = false
                    }
                },
                onAnalyze = { tagId ->
                    navController.navigate(StatisticsPreset(StatsTab.TAGS, tagId)) {
                        launchSingleTop = true
                        restoreState = false
                    }
                },
            )
        }
        composable<Recurring> {
            RecurringScreen(
                onBack = { navController.popBackStack() },
                onAdd = { navController.navigate(RecurringNew) },
                onOpen = { navController.navigate(RecurringDetail(it)) },
            )
        }
        composable<RecurringNew> {
            RecurringEditScreen(
                onBack = { navController.popBackStack() },
                onNavigateCreateCategory = { type -> navController.navigate(CategoryNew(CategoryType.valueOf(type))) },
                viewModel = keyedViewModel<RecurringEditViewModel.Factory, _, _>(RecurringNew),
            )
        }
        composable<RecurringDetail> { entry ->
            RecurringDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(RecurringEdit(it)) },
                onOpenTransaction = { navController.navigate(TransactionEdit(it)) },
                viewModel = keyedViewModel<RecurringDetailViewModel.Factory, _, _>(entry.toRoute<RecurringDetail>()),
            )
        }
        composable<RecurringEdit> { entry ->
            RecurringEditScreen(
                onBack = { navController.popBackStack() },
                onNavigateCreateCategory = { type -> navController.navigate(CategoryNew(CategoryType.valueOf(type))) },
                viewModel = keyedViewModel<RecurringEditViewModel.Factory, _, _>(entry.toRoute<RecurringEdit>()),
            )
        }
        composable<Settings> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenData = { navController.navigate(Data) },
            )
        }
        composable<Data> {
            DataScreen(
                onBack = { navController.popBackStack() },
                onOpenCsvExport = { navController.navigate(DataCsv.of()) },
            )
        }
        composable<DataCsv> { entry ->
            CsvExportScreen(
                onBack = { navController.popBackStack() },
                viewModel = keyedViewModel<CsvExportViewModel.Factory, _, _>(entry.toRoute<DataCsv>()),
            )
        }
    }
}

/** The Transactions screen, as the tab root (empty filter) or as a preset. */
@Composable
private fun TransactionsEntry(navController: NavHostController, initialFilter: TransactionFilter) {
    TransactionsScreen(
        onAddExpense = { navController.navigate(TransactionNew()) },
        onAddIncome = { navController.navigate(TransactionNew(EditorMode.INCOME)) },
        onAddTransfer = { navController.navigate(TransactionNew(EditorMode.TRANSFER)) },
        onOpenTransaction = { navController.navigate(openRoute(it)) },
        onExportCsv = { navController.navigate(DataCsv.of(it)) },
        viewModel = keyedViewModel<TransactionsViewModel.Factory, _, _>(initialFilter),
    )
}

/** The Statistics screen, as the tab root or as a preset; [start] gives its start values. */
@Composable
private fun StatisticsEntry(navController: NavHostController, start: StatisticsPreset) {
    StatisticsScreen(
        StatisticsActions(
            onOpenTransactions = { navController.openTransactions(it) },
            onOpenAccountAnalytics = { navController.navigate(AccountAnalytics(it)) },
            onOpenTransaction = { navController.navigate(openRoute(it)) },
        ),
        viewModel = keyedViewModel<StatisticsViewModel.Factory, _, _>(start),
    )
}

/** Category form opened from the transaction form, which wants the created category back. */
private fun categoryForForm(type: String): CategoryNew =
    CategoryNew(CategoryType.valueOf(type), returnResult = true)

private fun NavHostController.openTransactions(filter: TransactionFilter) {
    navigate(TransactionsPreset.of(filter)) {
        launchSingleTop = true
        restoreState = false
    }
}

private fun openRoute(item: TransactionItem): TransactionEdit =
    TransactionEdit(item.id, kind = if (item.type == OperationType.TRANSFER) EditorMode.TRANSFER else null)
