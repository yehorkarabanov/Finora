package com.yehor.finora.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.ExpandRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.NoAccountsPage
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding

@StringRes
fun AccountType.labelRes(): Int = when (this) {
    AccountType.BANK -> R.string.account_type_bank
    AccountType.CASH -> R.string.account_type_cash
    AccountType.SAVINGS -> R.string.account_type_savings
    AccountType.INVESTMENT -> R.string.account_type_investment
    AccountType.DEBT -> R.string.account_type_debt
    AccountType.OTHER -> R.string.account_type_other
}

@Composable
fun AccountsScreen(
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onAddTransfer: () -> Unit,
    onRestoreBackup: () -> Unit,
    /** The navigator's `tabVisit`: "Show now" ends when it changes. */
    tabVisit: Int,
    viewModel: AccountsViewModel = hiltViewModel(),
    listState: LazyListState = rememberLazyListState(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(tabVisit) { viewModel.onTabVisit(tabVisit) }
    AccountsContent(
        state,
        onOpen,
        onAdd,
        onAddTransfer,
        onRestore = viewModel::restore,
        onRestoreBackup = onRestoreBackup,
        onStartReorder = viewModel::startReorder,
        onMove = viewModel::moveAccount,
        onMoveGroup = viewModel::moveGroup,
        onFinishReorder = viewModel::finishReorder,
        onShowTotal = viewModel::showTotal,
        onSaveTotalTypes = viewModel::saveTotalTypes,
        onRestoreTotal = viewModel::restoreTotal,
        listState = listState,
    )
}

@Composable
fun AccountsContent(
    state: AccountsUiState,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onAddTransfer: () -> Unit,
    onRestore: (Long) -> Unit,
    onRestoreBackup: () -> Unit = {},
    onStartReorder: () -> Unit = {},
    onMove: (AccountGroup, Int, Int) -> Unit = { _, _, _ -> },
    onMoveGroup: (Int, Int) -> Unit = { _, _ -> },
    onFinishReorder: () -> Unit = {},
    onShowTotal: (Set<AccountType>) -> Unit = {},
    onSaveTotalTypes: (Set<AccountType>) -> Unit = {},
    onRestoreTotal: () -> Unit = {},
    initiallyExpanded: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
) {
    var archivedExpanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val inSquares = MaterialTheme.widgets
    var totalSheet by rememberSaveable { mutableStateOf(false) }
    val isEmpty = !state.loading && state.active.isEmpty() && state.archived.isEmpty()
    if (!isEmpty && !state.reordering) BindShellFab(listState, null, stringResource(R.string.fab_account), onClick = onAdd)

    // The order is written once: on Done, on back, or when the tab leaves (a no-op outside the mode).
    val finishReorder by rememberUpdatedState(onFinishReorder)
    BackHandler(enabled = state.reordering) { finishReorder() }
    DisposableEffect(Unit) { onDispose { finishReorder() } }

    Column(Modifier
        .fillMaxSize()
        .statusBarsPadding()) {
        Row(
            Modifier.padding(start = FinoraSpacing.xl, end = FinoraSpacing.md, top = FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.accounts_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (state.reordering) {
                TextAction(stringResource(R.string.selector_done), onFinishReorder)
            } else if (!isEmpty || !inSquares) {
                if (state.canReorder) {
                    RoundIconButton(AppIcons.Reorder, stringResource(R.string.accounts_reorder), onStartReorder)
                }
                // One active account is enough: the other side may be a new person.
                RoundIconButton(
                    AppIcons.Transfer,
                    stringResource(R.string.accounts_add_transfer),
                    onAddTransfer,
                    enabled = state.active.isNotEmpty(),
                )
            }
        }
        if (!state.reordering) PageGuide()
        if (isEmpty && inSquares) {
            NoAccountsPage(
                stringResource(R.string.accounts_empty_body), onAdd, onRestoreBackup,
                Modifier.padding(horizontal = FinoraSpacing.xl),
            )
        } else if (isEmpty) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.lg)
                    .padding(bottom = shellBottomPadding),
                verticalArrangement = Arrangement.Center,
            ) {
                AccountsEmptyState(
                    icon = AppIcons.Account,
                    title = stringResource(R.string.accounts_empty_title),
                    body = stringResource(R.string.accounts_empty_body),
                    actionLabel = stringResource(R.string.accounts_add),
                    onAction = onAdd,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                // No FAB in reorder mode, so no clearance: it would raise the auto-scroll bottom zone.
                contentPadding = PaddingValues(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.sm + if (state.reordering) 0.dp else ShellFabClearance),
            ) {
                if (!state.reordering) {
                    state.valuation?.let { valuation ->
                        item(key = "header") {
                            AccountsTotal(state, valuation, onOpenTypes = { totalSheet = true }, onRestoreTotal)
                        }
                    }
                }
                if (state.active.isNotEmpty()) {
                    // Keyed, so a long press that opens the mode (and drops the header) keeps this slot alive mid-drag.
                    item(key = "active") {
                        AccountGroupsList(state, onOpen, onStartReorder, onMove, onMoveGroup, listState, inSquares)
                    }
                } else if (state.archived.isNotEmpty()) {
                    item(key = "no-active") {
                        EmptyCard(stringResource(R.string.account_list_no_active_hint), icon = AppIcons.Account)
                    }
                }
                if (state.archived.isNotEmpty() && !state.reordering) {
                    item(key = "archived") {
                        ArchivedSection(
                            archived = state.archived,
                            expanded = archivedExpanded,
                            onToggle = { archivedExpanded = !archivedExpanded },
                            onOpen = onOpen,
                            onRestore = onRestore,
                        )
                    }
                }
            }
        }
    }
    val types = state.valuation?.types
    if (totalSheet && types != null) {
        TotalTypesSheet(
            types = types,
            onShowNow = { totalSheet = false; onShowTotal(it) },
            onByDefault = { totalSheet = false; onSaveTotalTypes(it) },
            onDismiss = { totalSheet = false },
        )
    }
}

/** The total as this look has it; [sum] is for the amount, where the guide points at it. */
@Composable
internal fun AccountsTotal(
    state: AccountsUiState,
    valuation: ValuationCardState,
    onOpenTypes: () -> Unit,
    onRestore: () -> Unit,
    sum: Modifier = Modifier,
) = if (MaterialTheme.widgets) {
    AccountsTotalCard(state, valuation, onOpenTypes, onRestore, sum)
} else {
    AccountsTotalHeader(state, valuation, onOpenTypes, onRestore, sum)
}

/**
 * My own accounts as this look has them, for the guide's drawn phone: squares, or the [rows]. While they are put in order they
 * are rows in every look, then [ordering] is true. [mark] is for the square of an account.
 */
@Composable
internal fun AccountsPicture(
    items: List<AccountWithBalance>,
    trends: (Int) -> AccountTrend,
    ordering: Boolean = false,
    mark: (Account) -> Modifier = { Modifier },
    rows: @Composable () -> Unit,
) {
    if (MaterialTheme.widgets && !ordering) {
        AccountSquares(items, items.withIndex().associate { (index, item) -> item.account.id to trends(index) }, {}, null, mark)
    } else {
        rows()
    }
}

/**
 * "TOTAL · USD", the total, how many accounts are in it, what is left out and the split bar. No card behind it. A tap
 * on the amount ([onOpenTypes]) chooses which account types count.
 */
@Composable
internal fun AccountsTotalHeader(
    state: AccountsUiState,
    valuation: ValuationCardState,
    onOpenTypes: () -> Unit,
    onRestore: () -> Unit,
    sum: Modifier = Modifier,
) {
    Column(Modifier
        .fillMaxWidth()
        .padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg)) {
        // The count moves under the total when both do not fit one line.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.Bottom,
        ) {
            Column(sum) {
                Overline(stringResource(R.string.accounts_total, state.totalCurrency(valuation)))
                TotalAmount(valuation, onOpenTypes)
            }
            AccountsCount(valuation, Modifier.padding(bottom = FinoraSpacing.lg))
        }
        TotalNotes(valuation, onRestore)
        if (state.shares.isNotEmpty()) {
            SplitBar(parts = shareColors(state).map { (_, share, color) -> share to color }, modifier = Modifier.padding(top = FinoraSpacing.md))
        }
    }
}

internal fun AccountsUiState.totalCurrency(valuation: ValuationCardState): String = valuation.total?.currency?.code ?: displayCurrency?.code.orEmpty()

/** "7 accounts", or "3 of 7 accounts". */
@Composable
internal fun AccountsCount(valuation: ValuationCardState, modifier: Modifier = Modifier) {
    val all = valuation.allAccounts
    Text(
        if (valuation.countedAccounts == all) {
            pluralStringResource(R.plurals.accounts_count, all, all)
        } else {
            pluralStringResource(R.plurals.accounts_count_of, all, valuation.countedAccounts, all)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** What the total leaves out, or the way back from a total that was changed for now, and how it was converted. */
@Composable
internal fun TotalNotes(valuation: ValuationCardState, onRestore: () -> Unit) {
    when {
        valuation.temporary -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.total_temporary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextAction(stringResource(R.string.accounts_restore), onRestore)
        }
        valuation.leftOut.isNotEmpty() -> LeftOutLine(valuation.leftOut)
    }
    ValuationNotes(valuation)
}

/** Each counted account with its share of the total and its colour. */
@Composable
internal fun shareColors(state: AccountsUiState): List<Triple<Long, Float, Color>> {
    val finance = MaterialTheme.finance
    return remember(state.active, state.shares, finance) {
        val colors = state.active.associate { it.account.id to finance.accent(ColorPalette.resolve(it.account.color, ColorPalette.ACCOUNT_DEFAULT)) }
        state.shares.mapNotNull { (id, share) -> colors[id]?.let { Triple(id, share, it) } }
    }
}

/** The total with a caret, one button of at least 48dp. With a [figure] it is drawn as the main number of the screen. */
@Composable
internal fun TotalAmount(valuation: ValuationCardState, onClick: () -> Unit, figure: FigureSize? = null) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.headlineLarge
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressScale(interaction)
            .clip(FinoraShape.md)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = stringResource(R.string.total_sheet_title),
                onClick = onClick,
            )
            .heightIn(min = FinoraSize.touch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        val total = valuation.total
        // The caret is measured first, the amount shrinks into the rest.
        val amount = Modifier.weight(1f, fill = false)
        if (total != null) {
            val number = shownAmount(total.amountMinor, total.currency, converted = valuation.estimated, symbol = false)
            MainFigure(number, figure, style, scheme.onSurface, amount.shrinkToFit(), total.currency.symbol, FigureMotion.Value)
        } else {
            Text(stringResource(R.string.valuation_unavailable), style = style, color = scheme.onSurfaceVariant, modifier = amount)
        }
        Icon(AppIcons.Dropdown, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

/** "Not included: Investments 12 000 · Debts +115"; a type whose sum is not whole is named without a number. */
@Composable
private fun LeftOutLine(types: List<TypeTotal>) {
    val names = types.map { item ->
        val name = stringResource(item.type.totalLabelRes())
        item.whole?.let { "$name ${shortEstimate(it, signed = item.type == AccountType.DEBT)}" } ?: name
    }
    Text(
        stringResource(R.string.total_not_included, names.joinToString(" · ")),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun AccountRow(
    item: AccountWithBalance,
    trend: AccountTrend?,
    onOpen: (Long) -> Unit,
    /** Non-null for archived rows: their icon is dimmed and their text is grey, they have no sparkline and offer Restore. */
    onRestore: ((Long) -> Unit)?,
) {
    val a = item.account
    val archived = onRestore != null
    // Lending money isn't income: a debt shows its balance only, no trend and no change.
    val isDebt = a.type == AccountType.DEBT
    val tint = if (archived) MaterialTheme.colorScheme.onSurfaceVariant else accountTint(a)
    // The sparkline goes and the name wraps, or only "Mai…" would be left of it.
    val largeText = isLargeText()
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button
            ) { onOpen(a.id) }
            .heightIn(min = FinoraSize.row)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(
            IconCatalog.get(a.icon),
            tint,
            if (archived) Modifier.alpha(FinoraAlpha.MUTED) else Modifier,
            shape = TileIconShape,
        )
        Column(Modifier.weight(1f)) {
            Text(
                a.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = if (largeText) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${stringResource(a.type.labelRes())} · ${a.currency.code}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (largeText) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!archived && !largeText && !isDebt) {
            val points = trend?.sparkline.orEmpty()
            // Fixed slot so rows don't jump when the series arrives. The wave's 16dp bleed holds only line caps.
            Box(Modifier.size(Dimens.Accounts.SparklineWidth, Dimens.Accounts.SparklineHeight)) {
                if (points.size >= 2) {
                    WaveChart(
                        values = points,
                        modifier = Modifier.fillMaxSize(),
                        sparkline = true,
                        color = tint,
                        label = { "" },
                    )
                }
            }
        }
        if (onRestore != null) {
            // Beside the balance, so an archived row is no taller than an active one.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                AccountBalanceAmount(item.balance, AmountSmallStyle, Modifier.widthIn(min = Dimens.Accounts.ArchivedBalanceMinWidth), muted = true)
                SoftButton(stringResource(R.string.accounts_restore), onClick = { onRestore(a.id) })
            }
        } else {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = Dimens.Accounts.BalanceMinWidth)) {
                AccountBalanceAmount(item.balance, AmountSmallStyle)
                if (!isDebt) AccountChangeText(trend?.monthChange, a.currency)
            }
        }
    }
}

/** Quiet bottom row that expands into the greyed list of archived accounts. */
@Composable
private fun ArchivedSection(
    archived: List<AccountWithBalance>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (Long) -> Unit,
    onRestore: (Long) -> Unit,
) {
    val reduce = rememberReduceMotion()
    val scheme = MaterialTheme.colorScheme
    Column(Modifier
        .fillMaxWidth()
        .padding(top = FinoraSpacing.lg)) {
        ExpandRow(
            icon = {
                RoundIcon(
                    AppIcons.Archive,
                    scheme.onSurfaceVariant,
                    container = scheme.surfaceContainer,
                    shape = TileIconShape,
                )
            },
            title = stringResource(R.string.accounts_archived_row),
            subtitle = pluralStringResource(R.plurals.accounts_hidden_from_totals, archived.size, archived.size),
            expanded = expanded,
            onToggle = onToggle,
            outlined = true,
        )
        AnimatedVisibility(
            visible = expanded,
            enter = FinoraMotion.expandIn(reduce),
            exit = FinoraMotion.collapseOut(reduce),
        ) {
            GroupedCard(Modifier
                .fillMaxWidth()
                .padding(top = FinoraSpacing.sm)) {
                archived.forEachIndexed { index, item ->
                    if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    AccountRow(item, trend = null, onOpen = onOpen, onRestore = onRestore)
                }
            }
        }
    }
}

// ---- Previews ----

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun AccountsLightPreview() = AccountsPreviewContent(dark = false, sample = AccountsSample.Several)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800)
@Composable
private fun AccountsDarkPreview() = AccountsPreviewContent(dark = true, sample = AccountsSample.Several)

@Preview(showBackground = true, heightDp = 500)
@Composable
internal fun AccountsOneLightPreview() = AccountsPreviewContent(dark = false, sample = AccountsSample.One)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 500)
@Composable
private fun AccountsOneDarkPreview() = AccountsPreviewContent(dark = true, sample = AccountsSample.One)

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun AccountsArchivedLightPreview() =
    AccountsPreviewContent(dark = false, sample = AccountsSample.Several, archivedOpen = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800)
@Composable
private fun AccountsArchivedDarkPreview() =
    AccountsPreviewContent(dark = true, sample = AccountsSample.Several, archivedOpen = true)

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun AccountsReorderLightPreview() =
    AccountsPreviewContent(dark = false, sample = AccountsSample.Several, reordering = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800)
@Composable
private fun AccountsReorderDarkPreview() =
    AccountsPreviewContent(dark = true, sample = AccountsSample.Several, reordering = true)

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun AccountsDebtsLightPreview() = AccountsPreviewContent(dark = false, sample = AccountsSample.Debts)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800)
@Composable
private fun AccountsDebtsDarkPreview() = AccountsPreviewContent(dark = true, sample = AccountsSample.Debts)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800)
@Composable
internal fun AccountsDebtsReorderPreview() =
    AccountsPreviewContent(dark = true, sample = AccountsSample.Debts, reordering = true)

@Preview(showBackground = true)
@Composable
internal fun AccountsEmptyLightPreview() = AccountsPreviewContent(dark = false, sample = AccountsSample.Empty)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun AccountsEmptyDarkPreview() = AccountsPreviewContent(dark = true, sample = AccountsSample.Empty)

@Preview(showBackground = true, heightDp = 900)
@Composable
internal fun AccountsFivePreview() = AccountsPreviewContent(dark = false, sample = AccountsSample.Five)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 1100)
@Composable
private fun AccountsTenDarkPreview() = AccountsPreviewContent(dark = true, sample = AccountsSample.Ten)

private enum class AccountsSample { Several, One, Debts, Empty, Five, Ten }

private fun previewAccount(
    id: Long, name: String, code: String, type: AccountType, color: Long?,
    status: AccountStatus = AccountStatus.ACTIVE,
) = Account(id, name, CurrencyRegistry.get(code), type, null, color, null, status, 0)

@Composable
private fun AccountsPreviewContent(
    dark: Boolean,
    sample: AccountsSample,
    archivedOpen: Boolean = false,
    reordering: Boolean = false,
) {
    fun bal(minor: Long, code: String) = Balance.Value(Money(minor, CurrencyRegistry.get(code)))
    val usd = CurrencyRegistry.get("USD")
    fun total(minor: Long) = ValuationCardState(Estimate(minor, usd, EstimateBasis.NATIVE), emptyList(), null)
    val state = when (sample) {
        AccountsSample.Empty -> AccountsUiState(loading = false)
        AccountsSample.One -> AccountsUiState(
            loading = false,
            active = listOf(AccountWithBalance(previewAccount(1, "Wallet", "USD", AccountType.CASH, 0xFFFFA05A), bal(47_800, "USD"))),
            valuation = total(47_800),
            displayCurrency = usd,
            shares = listOf(1L to 1f),
            trends = mapOf(1L to AccountTrend(listOf(40_000, 40_000, 44_000, 43_000, 47_800), 0L)),
        )
        AccountsSample.Debts -> {
            fun debt(id: Long, name: String, color: Long, minor: Long) =
                AccountWithBalance(previewAccount(id, name, "USD", AccountType.DEBT, color).copy(icon = DEBT_ICON), bal(minor, "USD"), true)
            val active = listOf(
                AccountWithBalance(previewAccount(1, "Main card", "USD", AccountType.BANK, null), bal(320_000, "USD"), true),
                AccountWithBalance(previewAccount(2, "Cash wallet", "USD", AccountType.CASH, 0xFF16A34A), bal(30_000, "USD"), true),
                debt(3, "Denys", 0xFFEA6A0C, 3_500),
                debt(4, "Anna", 0xFFDB2777, 12_000),
                debt(5, "Vadym", 0xFF4F46E5, -4_000),
                debt(6, "Max", 0xFF0D9488, 0),
            )
            AccountsUiState(
                loading = false,
                active = active,
                valuation = total(350_000),
                displayCurrency = usd,
                shares = listOf(1L to 0.9f, 2L to 0.1f),
                trends = mapOf(1L to AccountTrend(listOf(10, 12, 9, 15), -12_000), 2L to AccountTrend(listOf(20, 18, 14), 0)),
                layout = AccountLayout(settledIds = setOf(6)),
                debtTotals = debtTotals(active.drop(2), usd, RateTable.EMPTY, 0),
            )
        }
        AccountsSample.Five, AccountsSample.Ten -> {
            val names = listOf("Card", "Cash", "Savings", "Stocks", "Monobank", "Euro", "Travel fund for the next year", "Gold", "Crypto", "Coins")
            val minor = listOf(421_840L, 31_200L, 850_000L, 312_075L, 174_010L, 990_000L, 1_250_000_050L, 0L, -45_00L, 1_280L)
            val count = if (sample == AccountsSample.Five) 5 else 10
            val active = List(count) { i ->
                AccountWithBalance(previewAccount(i + 1L, names[i], if (i == 5) "EUR" else "USD", AccountType.BANK, ColorPalette.colors[i * 2]), bal(minor[i], "USD"), true)
            }
            val whole = minor.take(count).sumOf { it.coerceAtLeast(0) }
            AccountsUiState(
                loading = false,
                active = active,
                valuation = total(minor.take(count).sum()).copy(countedAccounts = count, allAccounts = count + 1),
                displayCurrency = usd,
                shares = active.mapIndexed { i, item -> item.account.id to minor[i].coerceAtLeast(0).toFloat() / whole },
                trends = active.mapIndexed { i, item -> item.account.id to AccountTrend(List(8) { (it * (i + 3L) % 7) * 100 }, (i - 4) * 9_445L) }.toMap(),
            )
        }
        AccountsSample.Several -> {
            val accounts = listOf(
                previewAccount(1, "Monobank", "USD", AccountType.BANK, 0xFF00E599),
                previewAccount(2, "Revolut", "USD", AccountType.BANK, 0xFFC4A0FF),
                previewAccount(3, "Wallet", "USD", AccountType.CASH, 0xFFFFA05A),
                previewAccount(4, "Savings", "USD", AccountType.SAVINGS, 0xFF78B4FF),
            )
            val balances = listOf(11_080_000L, 421_000L, 47_800L, 1_901_200L)
            AccountsUiState(
                loading = false,
                active = accounts.mapIndexed { i, acc -> AccountWithBalance(acc, bal(balances[i], "USD")) },
                archived = listOf(
                    AccountWithBalance(previewAccount(5, "Old PrivatBank", "USD", AccountType.BANK, null, AccountStatus.ARCHIVED), bal(0, "USD")),
                    AccountWithBalance(previewAccount(6, "Travel cash", "EUR", AccountType.CASH, null, AccountStatus.ARCHIVED), bal(3_500, "EUR")),
                ),
                valuation = total(balances.sum()),
                displayCurrency = usd,
                shares = accounts.mapIndexed { i, acc -> acc.id to balances[i].toFloat() / balances.sum() },
                trends = mapOf(
                    1L to AccountTrend(listOf(10, 12, 9, 15, 18, 22, 26), 324_000),
                    2L to AccountTrend(listOf(20, 18, 14, 15, 11, 9, 8), -12_000),
                    3L to AccountTrend(listOf(14, 14, 14, 14, 14), 0),
                    4L to AccountTrend(listOf(4, 6, 10, 16, 22, 24), 40_000),
                ),
            )
        }
    }
    PreviewTheme(dark) {
        AccountsContent(
            state.copy(reordering = reordering),
            onOpen = {},
            onAdd = {},
            onAddTransfer = {},
            onRestore = {},
            initiallyExpanded = archivedOpen,
        )
    }
}
