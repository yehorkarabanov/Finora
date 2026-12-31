package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.titled
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.AmountDecimals
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.SettledFold
import com.yehor.finora.ui.common.titleRes

// The Accounts tab: each account's money in, out and net over the period.

/** The owner's groups with settled debts folded away, then the archived accounts. */
internal fun LazyListScope.accountItems(rows: List<AccountPeriodView>, layout: AccountLayout, inWidgets: Boolean, onOpen: (Long) -> Unit) {
    if (rows.isEmpty()) {
        item(key = "accounts_empty") {
            EmptyCard(stringResource(R.string.stats_accounts_empty), icon = AppIcons.Account)
        }
        return
    }
    val (archived, active) = rows.partition { it.account.status == AccountStatus.ARCHIVED }
    val sections = layout.sections(active) { it.account }
    val titled = sections.titled()
    // Without groups there is one card, and what is archived ends it.
    if (inWidgets && !titled) {
        val section = sections.singleOrNull()
        item(key = "accounts_all") {
            AccountPeriodCard(section?.open.orEmpty(), onOpen, settled = section?.settled.orEmpty(), archived = archived, title = stringResource(R.string.stats_by_account))
        }
        return
    }
    sections.forEach { section ->
        item(key = "accounts_${section.group}") {
            Column(Modifier.padding(top = FinoraSpacing.xs)) {
                if (titled) SectionHeader(stringResource(section.group.titleRes()), Modifier.semantics { heading() })
                AccountPeriodCard(section.open, onOpen, settled = section.settled)
            }
        }
    }
    if (archived.isNotEmpty()) {
        item(key = "accounts_archived") {
            Column(Modifier.padding(top = FinoraSpacing.xs)) {
                SectionHeader(stringResource(R.string.accounts_archived_section, archived.size))
                AccountPeriodCard(archived, onOpen, muted = true)
            }
        }
    }
}

/**
 * Grouped rows: icon, name, "Income +x · Expenses −y", and the net change; a row opens account analytics. [settled]
 * debts are folded into the last row. [muted] for archived accounts: faded icons, grey text.
 */
@Composable
internal fun AccountPeriodCard(
    views: List<AccountPeriodView>,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    settled: List<AccountPeriodView> = emptyList(),
    /** Faded rows at the end, which say that they are archived. */
    archived: List<AccountPeriodView> = emptyList(),
    title: String? = null,
) {
    GroupedCard(modifier.fillMaxWidth()) {
        if (title != null) {
            BriefTitle(title, link = null, Modifier.padding(start = FinoraSpacing.lg, top = FinoraSpacing.lg, end = FinoraSpacing.lg, bottom = FinoraSpacing.xs)) {}
        }
        views.forEach { AccountPeriodRow(it, onOpen, muted) }
        if (settled.isNotEmpty()) {
            SettledFold(settled.size) {
                settled.forEach { AccountPeriodRow(it, onOpen, muted = true, iconSize = FinoraSize.badgeSm) }
            }
        }
        archived.forEach { AccountPeriodRow(it, onOpen, muted = true) }
    }
}

@Composable
private fun AccountPeriodRow(view: AccountPeriodView, onOpen: (Long) -> Unit, muted: Boolean, iconSize: Dp = FinoraSize.badge) = BoxWithConstraints {
    val width = maxWidth
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val account = view.account
    val row = view.row
    val net = row.netChange.amountMinor
    val brief = statsInWidgets
    val amount: @Composable (Modifier) -> Unit = {
        AmountText(
            signedMoney(row.netChange),
            style = AmountStyle,
            color = when {
                muted -> scheme.onSurfaceVariant
                // Lending money is not income, and being repaid is not a loss.
                account.type == AccountType.DEBT -> scheme.onSurface
                net > 0 -> finance.income
                net < 0 -> finance.negative
                else -> scheme.onSurface
            },
            modifier = it,
            animate = false,
        )
    }
    val flows = if (brief) {
        shortFlows(row, archived = account.status == AccountStatus.ARCHIVED)
    } else {
        stringResource(R.string.stats_account_income) + " " + row.income.format() + " · " +
            stringResource(R.string.stats_account_expense) + " " + row.expense.format()
    }
    // With a large text the amount would cut the name beside it, so it goes under.
    val under = brief && isLargeText()
    val whole = under || !brief || flowsFit(flows, signedMoney(row.netChange), width)
    ListRow(
        icon = {
            IconBadge(
                account.icon,
                account.color,
                ColorPalette.ACCOUNT_DEFAULT,
                if (muted) Modifier.alpha(FinoraAlpha.MUTED) else Modifier,
                size = iconSize,
            )
        },
        title = account.name,
        subtitle = flows.takeIf { whole },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!under) amount(Modifier)
                if (!brief) Icon(
                    AppIcons.Next,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = FinoraSpacing.xs),
                )
            }
        },
        onClick = { onOpen(account.id) },
        titleColor = if (muted) scheme.onSurfaceVariant else Color.Unspecified,
        below = when {
            under -> ({ amount(Modifier.shrinkToFit()) })
            whole -> null
            else -> ({ Text(flows, Modifier.shrinkToFit(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) })
        },
    )
}

/** Whether [flows] is whole beside [amount] in a row [width] wide; otherwise it has a line of its own. */
@Composable
private fun flowsFit(flows: String, amount: String, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.bodySmall
    val large = AmountStyle
    val density = LocalDensity.current
    return remember(flows, amount, width, small, large, density) {
        val taken = measurer.measure(flows, small, maxLines = 1, softWrap = false).size.width + measurer.measure(amount, large, maxLines = 1, softWrap = false).size.width
        with(density) { taken.toDp() } + FinoraSpacing.md <= width - ListRowIconInset - ListRowInset
    }
}

/** "+4 200 · −1 610", short enough for the narrowest phone; the currency is in the amount beside it. */
@Composable
private fun shortFlows(row: AccountPeriodRow, archived: Boolean): String {
    fun part(amount: Money, sign: Int) =
        amount.takeIf { it.amountMinor != 0L }?.let { shownAmount(it.amountMinor * sign, it.currency, AmountSigns.LongMinus, AmountDecimals.None, symbol = false) }
    val flows = listOfNotNull(part(row.income, 1), part(row.expense, -1))
    val said = flows.ifEmpty { listOf(stringResource(if (row.netChange.amountMinor == 0L) R.string.stats_account_still else R.string.stats_account_only_moved)) }
    return (listOfNotNull(if (archived) stringResource(R.string.stats_account_in_archive) else null) + said).joinToString(" · ")
}

/** How much all accounts together changed in the period called [name], with the income and expenses of it. */
@Composable
internal fun AccountsTotalCard(total: AccountsTotal, name: String) = FigureCard {
    Overline(stringResource(R.string.stats_accounts_total, name), Modifier.shrinkToFit(), heading = true)
    StatsFigure(total.net, AmountSigns.Both)
    val none = stringResource(R.string.analytics_none)
    fun short(cell: Cell) = cell.estimate?.takeIf { !cell.overflowed }
        ?.let { wholeUnits(it.amountMinor, it.currency, converted = false, symbol = false) } ?: none
    Text(
        stringResource(R.string.stats_accounts_flows, short(total.income), short(total.expense)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
