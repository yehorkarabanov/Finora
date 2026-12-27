package com.yehor.finora.ui.analytics

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.LedgerTotal
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.badgeContainer
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.operation.TransactionFilter
import java.time.LocalDate
import java.util.Locale

/**
 * "How it changed": the start balance, then each non-zero flow, in then out, so the card reads as a
 * sum. Income and Expenses carry their category split and open the category sheet; the other rows
 * open the filtered list. The hero shows the end balance; a look
 * whose card is a page of a ledger has it as its last line too.
 */
@Composable
internal fun AccountFlowList(
    loaded: AccountAnalyticsUiState.Loaded,
    figures: AccountFigures,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
) {
    val rows = accountFlowRows(figures)
    GroupedCard(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            AccountFlowItem(row, loaded, onShowAll, onOpenCategories)
        }
        val end = figures.balanceAtEnd
        val locale = LocalConfiguration.current.locales[0]
        LedgerTotal(
            balanceLabel(heroLabel(loaded.env.period, loaded.env.today), loaded.env.today, locale),
            end.format(),
            if (end.amountMinor < 0) MaterialTheme.finance.negative else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** "Balance now" or "Balance on 31 Oct". */
@Composable
internal fun balanceLabel(at: HeroLabel, today: LocalDate, locale: Locale): String = when (at) {
    HeroLabel.Now -> stringResource(R.string.stats_account_balance_now)
    is HeroLabel.On -> stringResource(R.string.stats_account_balance_on, stepDateLabel(at.date, today, locale))
}

/** One flow row: `ListRow` + `RoundIcon` + amount; Income and Expenses add the split and legend as one tap target. */
@Composable
private fun AccountFlowItem(
    row: AccountFlowRow,
    loaded: AccountAnalyticsUiState.Loaded,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val locale = LocalConfiguration.current.locales[0]
    val env = loaded.env
    val neutral = scheme.surfaceContainerHighest
    val measure = row.flow.categoryMeasure
    val report = when (measure) {
        Measure.INCOME -> loaded.income
        Measure.EXPENSE -> loaded.expense
        else -> null
    }
    // Loans and repayments are not income or expenses, so their rows are plain.
    val isDebt = loaded.detail.account.type == AccountType.DEBT
    val icon: @Composable () -> Unit = {
        when (row.flow) {
            AccountFlow.START -> RoundIcon(AppIcons.Time, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.INITIAL -> RoundIcon(AppIcons.Account, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.INCOME -> RoundIcon(AppIcons.Income, finance.income)
            AccountFlow.EXPENSES -> RoundIcon(AppIcons.Expense, finance.expense)
            AccountFlow.PAID_FOR_OTHERS, AccountFlow.PAID_FOR_ACCOUNT ->
                RoundIcon(AppIcons.People, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.TRANSFERS_IN -> TransferIcon(if (isDebt) scheme.onSurfaceVariant else finance.income)
            AccountFlow.TRANSFERS_OUT -> TransferIcon(if (isDebt) scheme.onSurfaceVariant else finance.expense)
        }
    }
    val title = when (row.flow) {
        AccountFlow.START -> stringResource(R.string.stats_account_balance_on, stepDateLabel(env.period.fromDate, env.today, locale))
        AccountFlow.INITIAL -> stringResource(R.string.stats_account_initial_balance)
        AccountFlow.INCOME -> stringResource(R.string.stats_account_income)
        AccountFlow.TRANSFERS_IN -> stringResource(R.string.stats_account_transfers_in)
        AccountFlow.EXPENSES -> stringResource(R.string.stats_account_expense)
        AccountFlow.TRANSFERS_OUT -> stringResource(R.string.stats_account_transfers_out)
        AccountFlow.PAID_FOR_OTHERS -> stringResource(R.string.paid_for_others)
        AccountFlow.PAID_FOR_ACCOUNT -> stringResource(R.string.paid_for_account, loaded.detail.account.name)
    }
    val subtitle = when {
        row.flow == AccountFlow.START -> stringResource(R.string.stats_account_period_start)
        row.count > 0 -> pluralStringResource(R.plurals.expenses_count, row.count, row.count)
        report != null -> report.total.operationCount.let { n -> pluralStringResource(R.plurals.analytics_operations, n, n) }
        else -> null
    }
    val amountColor = when (row.flow) {
        AccountFlow.START -> if (row.money.amountMinor < 0) finance.negative else scheme.onSurface
        // Paid for someone is a debt, neither spending nor income.
        AccountFlow.INITIAL, AccountFlow.PAID_FOR_OTHERS, AccountFlow.PAID_FOR_ACCOUNT -> scheme.onSurface
        AccountFlow.INCOME -> finance.income
        AccountFlow.EXPENSES -> finance.expense
        AccountFlow.TRANSFERS_IN -> if (isDebt) scheme.onSurface else finance.income
        AccountFlow.TRANSFERS_OUT -> if (isDebt) scheme.onSurface else finance.expense
    }
    val amount = if (row.flow == AccountFlow.START) row.money.format() else signedMoney(row.money)
    val trailing: @Composable () -> Unit = { AmountText(amount, AmountStyle, amountColor, animate = false) }

    if (measure != null && report != null) {
        val press = remember { MutableInteractionSource() }
        Column(
            Modifier
                .fillMaxWidth()
                .pressScale(press, PressScale.ROW)
                .clickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.stats_account_show_categories),
                    onClick = { onOpenCategories(measure) },
                )
                .semantics(mergeDescendants = true) {},
        ) {
            ListRow(icon = icon, title = title, subtitle = subtitle, trailing = trailing)
            CategorySplit(
                report = report,
                measure = measure,
                categories = env.categories,
                modifier = Modifier.padding(start = ListRowIconInset, end = FinoraSpacing.md, bottom = FinoraSpacing.md),
                legend = 3,
            )
        }
    } else {
        ListRow(
            icon = icon,
            title = title,
            subtitle = subtitle,
            trailing = trailing,
            onClick = { onShowAll(loaded.filter.copy(types = row.types)) },
            onClickLabel = stringResource(R.string.action_show_transactions),
            role = Role.Button,
        )
    }
}

/** A transfer flow: the transfer glyph in the flow's colour, lighter than the income / expense icon. */
@Composable
private fun TransferIcon(tint: Color) {
    RoundIcon(AppIcons.Transfer, tint.copy(alpha = FinoraAlpha.MUTED), container = badgeContainer(tint, FinoraAlpha.SOFT))
}
