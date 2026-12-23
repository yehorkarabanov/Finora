package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.titled
import com.yehor.finora.ui.common.SettledFold
import com.yehor.finora.ui.common.titleRes

// The Accounts tab: each account's money in, out and net over the period.

/** The owner's groups with settled debts folded away, then the archived accounts. */
internal fun LazyListScope.accountItems(rows: List<AccountPeriodView>, layout: AccountLayout, onOpen: (Long) -> Unit) {
    if (rows.isEmpty()) {
        item(key = "accounts_empty") {
            Text(
                stringResource(R.string.stats_accounts_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val (archived, active) = rows.partition { it.account.status == AccountStatus.ARCHIVED }
    val sections = layout.sections(active) { it.account }
    val titled = sections.titled()
    sections.forEach { section ->
        item(key = "accounts_${section.group}") {
            Column {
                if (titled) SectionHeader(stringResource(section.group.titleRes()), Modifier.semantics { heading() })
                AccountPeriodCard(section.open, onOpen, settled = section.settled)
            }
        }
    }
    if (archived.isNotEmpty()) {
        item(key = "accounts_archived") {
            Column {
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
) {
    GroupedCard(modifier.fillMaxWidth()) {
        views.forEach { AccountPeriodRow(it, onOpen, muted) }
        if (settled.isNotEmpty()) {
            SettledFold(settled.size) {
                settled.forEach { AccountPeriodRow(it, onOpen, muted = true, iconSize = FinoraSize.badgeSm) }
            }
        }
    }
}

@Composable
private fun AccountPeriodRow(view: AccountPeriodView, onOpen: (Long) -> Unit, muted: Boolean, iconSize: Dp = FinoraSize.badge) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val account = view.account
    val row = view.row
    val net = row.netChange.amountMinor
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
        subtitle = stringResource(R.string.stats_account_income) + " " + row.income.format() + " · " +
            stringResource(R.string.stats_account_expense) + " " + row.expense.format(),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    animate = false,
                )
                Icon(
                    AppIcons.Next,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = FinoraSpacing.xs),
                )
            }
        },
        onClick = { onOpen(account.id) },
        titleColor = if (muted) scheme.onSurfaceVariant else Color.Unspecified,
    )
}
