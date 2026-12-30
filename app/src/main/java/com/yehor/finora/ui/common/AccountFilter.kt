package com.yehor.finora.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.list.pickInk
import com.yehor.finora.designsystem.component.sheet.ChoicePage
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.account.titled
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.ui.accounts.AccountBalanceAmount

/** FilterPill with a dropdown glyph; active when something is excluded. */
@Composable
fun AccountsPill(
    accounts: List<Account>,
    excluded: Set<Long>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterPill(
        label = accountsLabel(accounts, excluded),
        active = AccountSelection.normalize(excluded, accounts.map { it.id }).isNotEmpty(),
        onClick = onClick,
        modifier = modifier,
        trailingIcon = AppIcons.Dropdown,
    )
}

/** "All accounts", the name of the only one, "3 accounts" or "No accounts". */
@Composable
fun accountsLabel(accounts: List<Account>, excluded: Set<Long>): String {
    val normalized = AccountSelection.normalize(excluded, accounts.map { it.id })
    val included = accounts.filter { AccountSelection.isIncluded(it.id, normalized) }
    return when {
        normalized.isEmpty() -> stringResource(R.string.filter_all_accounts_selected)
        included.isEmpty() -> stringResource(R.string.filter_no_accounts_selected)
        included.size == 1 -> included.single().name
        else -> pluralStringResource(R.plurals.analytics_accounts_selected, included.size, included.size)
    }
}

/**
 * "All accounts" tri-state row plus one check row per account, in the owner's groups. Any selection is allowed, none
 * included: "All accounts" while on deselects every account; while off or partial it selects all. Settled debts share
 * the last row of their group, but [accounts] must hold them too: a filter stores the accounts still shown, so a list
 * without the settled ones would change the sums.
 */
@Composable
fun AccountChecklist(
    accounts: List<Account>,
    layout: AccountLayout,
    excluded: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val universe = accounts.map { it.id }
    val allState = AccountSelection.allState(excluded, universe)
    val sections = layout.sections(accounts) { it }
    val titled = sections.titled()

    @Composable
    fun AccountCheck(account: Account, iconSize: Dp = FinoraSize.badge) {
        val included = AccountSelection.isIncluded(account.id, AccountSelection.normalize(excluded, universe))
        val balance = layout.balances[account.id].takeIf { LocalBareRows.current }
        val tight = isTight()
        SelectableRow(
            title = account.name,
            selected = included,
            onClick = { onChange(AccountSelection.toggle(account.id, excluded, universe)) },
            icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT, size = iconSize) },
            subtitle = account.currency.code.takeIf { balance == null },
            below = if (balance != null && tight) ({ AccountBalanceAmount(balance, AmountSmallStyle, muted = !included) }) else null,
            value = if (balance != null && !tight) ({ AccountBalanceAmount(balance, AmountStyle, muted = !included) }) else null,
        )
    }

    Column(modifier) {
        SelectableRow(
            title = stringResource(R.string.filter_all_accounts_selected),
            selected = allState == ToggleableState.On,
            // On deselects every account; Off or partial selects all.
            onClick = {
                onChange(if (allState == ToggleableState.On) AccountSelection.NONE else emptySet())
            },
            control = RowControl.TriState(allState),
            // A name for the whole list, so a part of it is no choice of this row.
            titleColor = pickInk(allState == ToggleableState.On),
            icon = { RoundIcon(AppIcons.Account, MaterialTheme.colorScheme.primary) },
        )
        FinoraDivider(start = ListRowInset, end = ListRowInset)
        sections.forEach { section ->
            // With the header's own padding the title starts where the rows do.
            if (titled) {
                SectionHeader(
                    stringResource(section.group.titleRes()),
                    Modifier.padding(horizontal = ListRowInset - FinoraSpacing.xs).semantics { heading() },
                )
            }
            section.open.forEach { AccountCheck(it) }
            if (section.settled.isNotEmpty()) {
                SettledChecks(
                    count = section.settled.size,
                    state = AccountSelection.groupState(section.settled.map { it.id }, excluded, universe),
                    onToggle = { onChange(AccountSelection.toggleGroup(section.settled.map { it.id }, excluded, universe)) },
                ) {
                    section.settled.forEach { AccountCheck(it, FinoraSize.badgeSm) }
                }
            }
        }
    }
}

/** The settled debts' shared check row; the chevron opens [rows]. A partial choice keeps it open, so it is never hidden. */
@Composable
private fun SettledChecks(count: Int, state: ToggleableState, onToggle: () -> Unit, rows: @Composable () -> Unit) {
    val partial = state == ToggleableState.Indeterminate
    var opened by rememberSaveable { mutableStateOf(partial) }
    // Stays open after the last box is ticked: the rows must not vanish under the finger.
    LaunchedEffect(partial) { if (partial) opened = true }
    val expanded = opened || partial
    val reduceMotion = rememberReduceMotion()
    SelectableRow(
        title = stringResource(R.string.accounts_settled),
        selected = state == ToggleableState.On,
        onClick = onToggle,
        control = RowControl.TriState(state),
        icon = { SettledIcon() },
        subtitle = pluralStringResource(R.plurals.accounts_count, count, count),
        titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
        value = {
            RoundIconButton(
                if (expanded) AppIcons.Collapse else AppIcons.Expand,
                stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                onClick = { opened = !expanded },
                enabled = !partial,
                contained = false,
            )
        },
    )
    AnimatedVisibility(
        visible = expanded,
        enter = FinoraMotion.expandIn(reduceMotion),
        exit = FinoraMotion.collapseOut(reduceMotion),
    ) {
        Column(Modifier.padding(start = SettledIndent)) { rows() }
    }
}

/** [AccountChecklist] in a look with dots, as a sheet or, with [onBack], as a step of one. */
@Composable
internal fun AccountsPage(
    accounts: List<Account>,
    layout: AccountLayout,
    excluded: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    onDone: () -> Unit,
    onBack: (() -> Unit)? = null,
) = ChoicePage(
    stringResource(R.string.filter_accounts),
    onDone,
    onReset = if (AccountSelection.normalize(excluded, accounts.map { it.id }).isNotEmpty()) ({ onChange(emptySet()) }) else null,
    onBack = onBack,
) {
    val scroll = rememberScrollState()
    AccountChecklist(accounts, layout, excluded, onChange, Modifier.weight(1f, fill = false).fadesBelow { scroll.canScrollForward }.verticalScroll(scroll))
}

/** Sheet around [AccountChecklist]; "Done" closes it. */
@Composable
fun AccountsSheet(
    accounts: List<Account>,
    layout: AccountLayout,
    excluded: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        if (hasDots()) {
            AccountsPage(accounts, layout, excluded, onChange, onDone = onDismiss)
            return@FinoraSheet
        }
        SheetHeader(
            title = stringResource(R.string.filter_accounts),
            trailing = { TextAction(stringResource(R.string.selector_done), onClick = onDismiss) },
        )
        AccountChecklist(
            accounts = accounts,
            layout = layout,
            excluded = excluded,
            onChange = onChange,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = FinoraSpacing.lg),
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

private val sampleDebts = listOf(
    sampleAccount(4, "Denys", "USD", 0xFFFFA05A),
    sampleAccount(5, "Max", "USD", 0xFF4CAF50),
    sampleAccount(6, "Olga", "USD", 0xFF26A69A),
).map { it.copy(type = AccountType.DEBT, icon = DEBT_ICON) }

@Composable
private fun AccountFilterPreviewContent(dark: Boolean) {
    PreviewTheme(dark) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            AccountsPill(sampleAccounts.take(1), emptySet(), {})
            AccountsPill(sampleAccounts, emptySet(), {})
            AccountsPill(sampleAccounts, setOf(3L), {})
            AccountChecklist(sampleAccounts, AccountLayout(), setOf(3L), {})
            AccountChecklist(sampleAccounts + sampleDebts, AccountLayout(settledIds = setOf(5, 6)), setOf(3L), {})
            AccountChecklist(sampleAccounts + sampleDebts, AccountLayout(settledIds = setOf(5, 6)), setOf(1L, 6L), {})
        }
    }
}

@Preview(showBackground = true, heightDp = 1500)
@Composable
internal fun AccountFilterLightPreview() = AccountFilterPreviewContent(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 1500)
@Composable
private fun AccountFilterDarkPreview() = AccountFilterPreviewContent(dark = true)
