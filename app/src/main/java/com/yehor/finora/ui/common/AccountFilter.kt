package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry

/** FilterPill with a dropdown glyph; active when something is excluded. */
@Composable
fun AccountsPill(
    accounts: List<Account>,
    excluded: Set<Long>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalized = AccountSelection.normalize(excluded, accounts.map { it.id })
    val included = accounts.filter { AccountSelection.isIncluded(it.id, normalized) }
    val label = when {
        normalized.isEmpty() -> stringResource(R.string.filter_all_accounts_selected)
        included.size == 1 -> included.single().name
        else -> pluralStringResource(R.plurals.analytics_accounts_selected, included.size, included.size)
    }
    FilterPill(
        label = label,
        active = normalized.isNotEmpty(),
        onClick = onClick,
        modifier = modifier,
        trailingIcon = AppIcons.Dropdown,
    )
}

/**
 * "All accounts" tri-state row plus one check row per account; the last included account is locked. Tapping
 * "All accounts" while it is on deselects all but the first account; tapping it while partial selects all.
 */
@Composable
fun AccountChecklist(
    accounts: List<Account>,
    excluded: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val universe = accounts.map { it.id }
    val allState = AccountSelection.allState(excluded, universe)
    val needOne = stringResource(R.string.filter_accounts_need_one)
    Column(modifier) {
        SelectableRow(
            title = stringResource(R.string.filter_all_accounts_selected),
            selected = allState == ToggleableState.On,
            // Tapping it while on clears the list down to the first account (at least one must stay shown).
            onClick = {
                onChange(if (allState == ToggleableState.On) AccountSelection.keepFirstOnly(universe) else emptySet())
            },
            control = RowControl.TriState(allState),
            icon = { RoundIcon(AppIcons.Account, MaterialTheme.colorScheme.primary, size = 36.dp) },
        )
        FinoraDivider(start = 16.dp, end = 16.dp)
        accounts.forEach { account ->
            val included = AccountSelection.isIncluded(account.id, AccountSelection.normalize(excluded, universe))
            SelectableRow(
                title = account.name,
                selected = included,
                onClick = { onChange(AccountSelection.toggle(account.id, excluded, universe)) },
                icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT, size = 36) },
                subtitle = account.currency.code,
                enabled = AccountSelection.canExclude(account.id, excluded, universe) || !included,
                disabledReason = needOne,
            )
        }
    }
}

/** Sheet around [AccountChecklist]; "Done" closes it. */
@Composable
fun AccountsSheet(
    accounts: List<Account>,
    excluded: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.filter_accounts),
            trailing = { TextAction(stringResource(R.string.selector_done), onClick = onDismiss) },
        )
        AccountChecklist(
            accounts = accounts,
            excluded = excluded,
            onChange = onChange,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        )
    }
}

private fun sampleAccount(id: Long, name: String, code: String, color: Long) =
    Account(id, name, CurrencyRegistry.get(code), AccountType.BANK, null, color, null, AccountStatus.ACTIVE, 0)

private val sampleAccounts = listOf(
    sampleAccount(1, "Monobank", "USD", 0xFF00E599),
    sampleAccount(2, "Revolut", "EUR", 0xFFC4A0FF),
    sampleAccount(3, "Wallet", "UAH", 0xFFFFA05A),
)

@Composable
private fun AccountFilterPreviewContent(dark: Boolean) {
    PreviewTheme(dark) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountsPill(sampleAccounts.take(1), emptySet(), {})
            AccountsPill(sampleAccounts, emptySet(), {})
            AccountsPill(sampleAccounts, setOf(3L), {})
            AccountChecklist(sampleAccounts.take(1), emptySet(), {})
            AccountChecklist(sampleAccounts, emptySet(), {})
            AccountChecklist(sampleAccounts, setOf(3L), {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountFilterLightPreview() = AccountFilterPreviewContent(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun AccountFilterDarkPreview() = AccountFilterPreviewContent(dark = true)
