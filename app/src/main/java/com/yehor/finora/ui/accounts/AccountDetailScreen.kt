package com.yehor.finora.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.OpeningBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.button.QuickAction
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.grainyBackground
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.ui.analytics.signedMoney
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.designsystem.theme.PreviewTheme
import java.text.DateFormat
import java.util.Date
import com.yehor.finora.ui.navigation.shellBottomPadding

internal fun formatDate(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

@Composable
fun AccountDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onTransfer: (Long) -> Unit,
    onAddExpense: (Long) -> Unit,
    onAddIncome: (Long) -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onShowAllTransactions: (Long) -> Unit,
    onOpenStatistics: (Long) -> Unit,
    viewModel: AccountDetailViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The account disappears after a successful delete.
    LaunchedEffect(state) {
        if (state is AccountDetailUiState.Missing) onBack()
    }

    val loaded = state as? AccountDetailUiState.Loaded
    if (loaded == null) {
        AccountDetailLoading(onBack)
        return
    }
    AccountDetailContent(
        state = loaded,
        onBack = onBack,
        onEdit = onEdit,
        onTransfer = onTransfer,
        onAddExpense = onAddExpense,
        onAddIncome = onAddIncome,
        onOpenTransaction = onOpenTransaction,
        onShowAllTransactions = onShowAllTransactions,
        onOpenStatistics = onOpenStatistics,
        onSetArchived = viewModel::setArchived,
        onDelete = viewModel::delete,
    )
}

@Composable
private fun AccountDetailLoading(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.account_detail_title), onBack)
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(bottom = shellBottomPadding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountDetailContent(
    state: AccountDetailUiState.Loaded,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onTransfer: (Long) -> Unit,
    onAddExpense: (Long) -> Unit,
    onAddIncome: (Long) -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onShowAllTransactions: (Long) -> Unit,
    onOpenStatistics: (Long) -> Unit,
    onSetArchived: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmArchive by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }

    val detail = state.detail
    val account = detail.account
    val archived = account.status == AccountStatus.ARCHIVED

    val toggleArchive = {
        when {
            archived -> onSetArchived(false)
            archiveNeedsConfirmation(detail.balance) || state.scheduleCount > 0 -> confirmArchive = true
            else -> onSetArchived(true)
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.padding(start = FinoraSpacing.md, end = FinoraSpacing.md, top = FinoraSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(AppIcons.Back, stringResource(R.string.navigate_back), onBack)
                Text(
                    account.name.ifBlank { stringResource(R.string.account_detail_title) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = FinoraSpacing.sm).semantics { heading() },
                )
                Box {
                    RoundIconButton(AppIcons.More, stringResource(R.string.action_more_options), { menuOpen = true })
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(AppIcons.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onEdit(account.id) },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(if (archived) R.string.action_unarchive else R.string.action_archive))
                            },
                            leadingIcon = { Icon(AppIcons.Archive, contentDescription = null) },
                            onClick = { menuOpen = false; toggleArchive() },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                            },
                            leadingIcon = {
                                Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = { menuOpen = false; confirmDelete = true },
                        )
                    }
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.md).padding(bottom = shellBottomPadding),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
            ) {
                AccountHeaderCard(detail, archived, state.trend)

                if (archived) {
                    StatusBanner(
                        stringResource(R.string.account_detail_archived_banner),
                        action = { TextAction(stringResource(R.string.action_unarchive), onClick = { onSetArchived(false) }) },
                    )
                }

                // Same actions row as the Dashboard's.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    QuickAction(
                        stringResource(R.string.transaction_kind_expense),
                        AppIcons.Expense,
                        onClick = { onAddExpense(account.id) },
                        modifier = Modifier.weight(1f),
                        primary = true,
                        enabled = !archived,
                    )
                    QuickAction(
                        stringResource(R.string.transaction_kind_income),
                        AppIcons.Income,
                        onClick = { onAddIncome(account.id) },
                        modifier = Modifier.weight(1f),
                        enabled = !archived,
                    )
                    QuickAction(
                        stringResource(R.string.account_detail_transfer),
                        AppIcons.Transfer,
                        onClick = { onTransfer(account.id) },
                        modifier = Modifier.weight(1f),
                        enabled = !archived,
                    )
                    QuickAction(
                        stringResource(R.string.action_statistics),
                        AppIcons.NavStatistics,
                        onClick = { onOpenStatistics(account.id) },
                        modifier = Modifier.weight(1f),
                    )
                }

                val hasTransactions = state.recentTransactions.isNotEmpty()
                // Same section as the Dashboard's recent list: small-caps header, one card, no dividers.
                Column {
                    SectionHeader(
                        stringResource(R.string.account_detail_recent_title),
                        Modifier.semantics { heading() },
                        actionLabel = if (hasTransactions) stringResource(R.string.dashboard_see_all) else null,
                        onAction = { onShowAllTransactions(account.id) },
                    )
                    if (!hasTransactions) {
                        EmptyCard(stringResource(R.string.account_detail_history_placeholder), icon = AppIcons.Calendar)
                    } else {
                        GroupedCard(Modifier.fillMaxWidth()) {
                            state.recentTransactions.forEach { item ->
                                TransactionRow(item = item, onClick = { onOpenTransaction(item) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        FinoraAlert(
            title = stringResource(R.string.account_delete_title),
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            body = {
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                    if (state.transactionCount == 0) {
                        AlertParagraph(stringResource(R.string.account_delete_body))
                    } else {
                        AlertParagraph(
                            pluralStringResource(
                                R.plurals.account_delete_body_with_transactions,
                                state.transactionCount, state.transactionCount,
                            ),
                        )
                    }
                    if (state.scheduleCount > 0) {
                        AlertParagraph(
                            pluralStringResource(
                                R.plurals.account_delete_schedules,
                                state.scheduleCount, state.scheduleCount,
                            ),
                        )
                    }
                }
            },
        )
    }
    if (confirmArchive) {
        val balanceText = (detail.balance as? Balance.Value)?.money?.format()
            ?: stringResource(R.string.accounts_balance_overflow)
        FinoraAlert(
            title = stringResource(R.string.account_archive_title),
            onConfirm = { confirmArchive = false; onSetArchived(true) },
            onDismiss = { confirmArchive = false },
            confirmLabel = stringResource(R.string.action_archive),
            body = {
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                    AlertParagraph(stringResource(R.string.account_archive_body, balanceText))
                    if (state.scheduleCount > 0) {
                        AlertParagraph(stringResource(R.string.account_archive_schedules_note))
                    }
                }
            },
        )
    }
}

/** Card with a vertical gradient from the account color to the surface: type, balance, wave, opening, month change. */
@Composable
private fun AccountHeaderCard(detail: AccountDetail, archived: Boolean, trend: AccountTrend) {
    val account = detail.account
    val scheme = MaterialTheme.colorScheme
    val tint = accountTint(account)
    val shape = FinoraShape.xl
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .grainyBackground(Brush.verticalGradient(listOf(tint.copy(alpha = FinoraAlpha.GRADIENT), scheme.surfaceContainerLow)), shape)
            .border(hairline(MaterialTheme.finance.isDark), shape)
            .padding(FinoraSpacing.xl),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            RoundIcon(
                IconCatalog.get(account.icon),
                tint,
                size = 36.dp,
                container = tint.copy(alpha = FinoraAlpha.TINT),
                shape = TileIconShape,
            )
            Text(
                "${stringResource(account.type.labelRes())} · ${account.currency.code}".uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (archived) FinoraBadge(stringResource(R.string.account_status_archived))
        }
        Text(
            stringResource(R.string.account_detail_balance),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = FinoraSpacing.xl),
        )
        AccountBalanceAmount(
            detail.balance,
            MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp, lineHeight = 42.sp, fontFeatureSettings = "tnum"),
        )
        if (trend.sparkline.size >= 2) {
            WaveChart(
                values = trend.sparkline,
                modifier = Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).height(56.dp),
                color = tint,
                label = { Money(trend.sparkline[it], account.currency).format() },
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.Top) {
            val opening = detail.openingBalance
            Text(
                if (opening == null) {
                    stringResource(R.string.account_detail_no_initial_balance)
                } else {
                    stringResource(R.string.account_detail_initial_balance, formatDate(opening.occurredAt), opening.money.format())
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = FinoraSpacing.sm),
            )
            trend.monthChange?.takeIf { it != 0L }?.let { change ->
                val color = if (change > 0) MaterialTheme.finance.income else MaterialTheme.finance.negative
                Text(
                    stringResource(R.string.account_detail_this_month, signedMoney(Money(change, account.currency))),
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                )
            }
        }
        account.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = FinoraSpacing.md),
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun AccountDetailLightPreview() = AccountDetailPreviewContent(dark = false, archived = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 900)
@Composable
private fun AccountDetailDarkPreview() = AccountDetailPreviewContent(dark = true, archived = true)

@Composable
private fun AccountDetailPreviewContent(dark: Boolean, archived: Boolean) {
    val usd = CurrencyRegistry.get("USD")
    val account = Account(
        1, "Main card", usd, AccountType.BANK, "wallet", null, "Everyday spending",
        if (archived) AccountStatus.ARCHIVED else AccountStatus.ACTIVE, 0,
    )
    PreviewTheme(dark) {
        AccountDetailContent(
            state = AccountDetailUiState.Loaded(
                detail = AccountDetail(account, Balance.Value(Money(4_620_000, usd)), OpeningBalance(1, Money(1_200_000, usd), 1_735_689_600_000L), null),
                transactionCount = 0,
                trend = AccountTrend(listOf(30, 28, 34, 26, 18, 22, 8, 6).map { 5_000_000L - it * 10_000L }, 324_000),
            ),
            onBack = {}, onEdit = {}, onTransfer = {}, onAddExpense = {}, onAddIncome = {}, onOpenTransaction = {},
            onShowAllTransactions = {}, onOpenStatistics = {}, onSetArchived = {}, onDelete = {},
        )
    }
}

/** Body paragraph of an alert, styled like [FinoraAlert]'s own `text`. */
@Composable
private fun AlertParagraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
