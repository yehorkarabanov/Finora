package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AddFace
import com.yehor.finora.designsystem.component.display.FaceGrid
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.PersonFace
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.component.list.BareRows
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.PickMark
import com.yehor.finora.designsystem.component.list.PickerGroup
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.bareWeight
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.list.pickInk
import com.yehor.finora.designsystem.component.list.rowIcon
import com.yehor.finora.designsystem.component.list.rowInset
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDraftValidator
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountSection
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.account.isUnsaved
import com.yehor.finora.domain.account.titled
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.accounts.AccountBalanceAmount
import com.yehor.finora.ui.accounts.labelRes

/** What an account picker lists: groups while nothing is typed, one list of matches while something is. */
object AccountPickerModel {

    /**
     * The owner's groups. Money accounts keep the owner's order, people come by use. Settled debts are left out unless
     * [selectedId] is one of them or [showSettled]. With [canAdd] the Debts group is there even when it is empty.
     */
    fun sections(
        accounts: List<PickableAccount>,
        data: AccountPickerData,
        selectedId: Long?,
        canAdd: Boolean,
        showSettled: Boolean = false,
    ): List<AccountSection<PickableAccount>> {
        val hidden = if (showSettled) emptySet() else data.layout.settledIds - setOfNotNull(selectedId)
        val found = data.layout.copy(settledIds = hidden).sections(accounts) { it.account }.associateBy { it.group }
        return data.layout.groupOrder.mapNotNull { group ->
            val open = found[group]?.open.orEmpty()
            when {
                open.isEmpty() && !(canAdd && group == AccountGroup.DEBTS) -> null
                else -> AccountSection(group, ordered(group, open, data), emptyList())
            }
        }
    }

    /** Every account whose name matches [query], settled debts included, in the order of [sections]. */
    fun matches(accounts: List<PickableAccount>, data: AccountPickerData, query: String): List<PickableAccount> {
        val matches = data.names.search(query)
        return sections(accounts, data, selectedId = null, canAdd = false, showSettled = true)
            .flatMap { it.open }
            .filter { matches(it.account.name) }
    }

    private fun ordered(group: AccountGroup, items: List<PickableAccount>, data: AccountPickerData): List<PickableAccount> {
        if (group != AccountGroup.DEBTS) return items
        fun usage(item: PickableAccount) = data.usage[item.account.id]
        return items.sortedWith(
            compareByDescending<PickableAccount> { it.account.isUnsaved }
                .thenByDescending { usage(it)?.recentCount ?: 0 }
                .thenByDescending { usage(it)?.totalCount ?: 0 }
                .thenByDescending { usage(it)?.lastUsedAt ?: 0 },
        )
    }
}

/**
 * Lets a picker add a person by name. [currency] is preset; the owner may change it before [onAdd]. With [onlyName] the
 * person gets no debt yet (someone new in an event), so there is no currency to choose.
 */
class NewDebtOption(val currency: Currency, val onlyName: Boolean = false, val onAdd: (name: String, currency: Currency) -> Unit)

/** The way to pay from more than one account, offered by a picker; a tap shows [note] instead while it isn't possible yet. */
class SeveralAccountsOption(val note: String?, val onOpen: () -> Unit)

/**
 * The search field over the grouped accounts, the one place where a person is found or added by name. With [newDebt],
 * "Add ‹name›" is the last row under any matches, and "New debt" at the end of the Debts group puts the cursor in the
 * field. [row] draws one account and its second line, so a caller may use rows of its own (check boxes, say);
 * [showSettled] lists settled debts without a search too. With [several], the title of the Accounts group has
 * the action "Several". Where the look has dots, people are drawn by [face], if there is one, and somebody new is the last of them.
 */
@Composable
fun AccountSearchColumn(
    accounts: List<PickableAccount>,
    data: AccountPickerData,
    selectedId: Long?,
    newDebt: NewDebtOption?,
    modifier: Modifier = Modifier,
    showSettled: Boolean = false,
    several: SeveralAccountsOption? = null,
    face: (@Composable (PickableAccount) -> Unit)? = null,
    row: @Composable (account: PickableAccount, subtitle: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    Column(modifier) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(if (newDebt != null) R.string.account_picker_search else R.string.action_search),
            modifier = Modifier.focusRequester(searchFocus),
            capitalization = if (newDebt != null) KeyboardCapitalization.Words else KeyboardCapitalization.Unspecified,
        )
        // The gap scrolls with the list: the first title's action may reach into it.
        Column(Modifier.weight(1f, fill = false).fadesBelow { scroll.canScrollForward }.verticalScroll(scroll).padding(top = FinoraSpacing.sm)) {
            if (query.isBlank()) BareRows {
                AccountSections(
                    sections = AccountPickerModel.sections(accounts, data, selectedId, canAdd = newDebt != null, showSettled),
                    newDebt = newDebt,
                    onNewDebt = { searchFocus.requestFocus() },
                    several = several,
                    face = face.takeIf { hasDots() },
                    row = row,
                )
            } else {
                // Remembered: the form's state changes while the sheet is open, the search does not.
                val matches = remember(accounts, data, query) { AccountPickerModel.matches(accounts, data, query) }
                // Someone added is chosen: the search is over, and a second tap must not add them again.
                val add = newDebt?.let { option ->
                    NewDebtOption(option.currency, option.onlyName) { name, currency ->
                        query = ""
                        option.onAdd(name, currency)
                    }
                }
                Matches(matches, query.trim(), add, data.recentCurrencies, row)
            }
        }
    }
}

@Composable
private fun AccountSections(
    sections: List<AccountSection<PickableAccount>>,
    newDebt: NewDebtOption?,
    onNewDebt: () -> Unit,
    several: SeveralAccountsOption?,
    face: (@Composable (PickableAccount) -> Unit)?,
    row: @Composable (account: PickableAccount, subtitle: String) -> Unit,
) {
    val titled = sections.titled()
    sections.forEachIndexed { position, section ->
        val action = several.takeIf { section.group == AccountGroup.ACCOUNTS }
        if (titled || action != null) {
            val title = if (face != null && section.group == AccountGroup.DEBTS) R.string.account_picker_people else section.group.titleRes()
            GroupTitle(stringResource(title), action, if (position > 0) Modifier.padding(top = FinoraSpacing.sm) else Modifier)
        }
        if (face != null && section.group == AccountGroup.DEBTS) {
            FaceGrid {
                section.open.forEach { face(it) }
                if (newDebt != null) AddFace(stringResource(R.string.account_picker_new_person), onNewDebt, size = FinoraSize.touch)
            }
            return@forEachIndexed
        }
        PickerGroup(Modifier.fillMaxWidth()) {
            section.open.forEachIndexed { index, item ->
                if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                row(item, item.account.currency.code)
            }
            if (section.group == AccountGroup.DEBTS && newDebt != null) {
                if (section.open.isNotEmpty()) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                ListRow(
                    icon = { RoundIcon(AppIcons.Add, MaterialTheme.colorScheme.primary) },
                    title = stringResource(if (newDebt.onlyName) R.string.event_new_person else R.string.account_picker_new_debt),
                    subtitle = null,
                    trailing = {},
                    onClick = onNewDebt,
                    titleColor = pickInk(false),
                )
            }
        }
    }
}

/** The title of a group, with the way to choose several of its accounts at once. */
@Composable
private fun GroupTitle(title: String, several: SeveralAccountsOption?, modifier: Modifier = Modifier) {
    var noteShown by rememberSaveable { mutableStateOf(false) }
    SectionHeader(
        title,
        modifier.semantics { heading() },
        actionLabel = several?.let { stringResource(R.string.payment_several) },
        onAction = several?.let { { if (it.note == null) it.onOpen() else noteShown = true } },
        actionIcon = AppIcons.Linked,
        onActionLabel = stringResource(R.string.payment_open),
    )
    if (noteShown && several?.note != null) {
        Text(
            several.note,
            Modifier.padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, bottom = FinoraSpacing.sm),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Matches(
    matches: List<PickableAccount>,
    name: String,
    newDebt: NewDebtOption?,
    recentCurrencies: List<Currency>,
    row: @Composable (account: PickableAccount, subtitle: String) -> Unit,
) {
    PickerGroup(Modifier.fillMaxWidth()) {
        matches.forEachIndexed { index, item ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            row(item, "${stringResource(item.account.type.labelRes())} · ${item.account.currency.code}")
        }
        when {
            newDebt != null -> {
                if (matches.isNotEmpty()) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                AddPersonRow(name, newDebt, recentCurrencies)
            }
            matches.isEmpty() -> NoMatches()
        }
    }
}

/** The only line of a list whose search found nothing. */
@Composable
internal fun NoMatches(modifier: Modifier = Modifier) = Text(
    stringResource(R.string.picker_no_results),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(horizontal = if (LocalBareRows.current) FinoraSpacing.xs else FinoraSpacing.lg, vertical = FinoraSpacing.lg),
)

/** `Add “Igor” / New debt / [PLN ▾]`, without the pill for someone who is only a name; a name too long for an account says so and can't be added. */
@Composable
internal fun AddPersonRow(name: String, newDebt: NewDebtOption, recentCurrencies: List<Currency>) {
    var chosenCode by rememberSaveable { mutableStateOf<String?>(null) }
    var pickCurrency by rememberSaveable { mutableStateOf(false) }
    val currency = chosenCode?.let { CurrencyRegistry.findOrNull(it) } ?: newDebt.currency
    val tooLong = name.length > AccountDraftValidator.NAME_MAX
    val largeText = isLargeText()

    @Composable
    fun CurrencyPill(modifier: Modifier = Modifier) = FilterPill(
        label = currency.code,
        active = false,
        onClick = { pickCurrency = true },
        modifier = modifier,
        trailingIcon = AppIcons.Dropdown,
        onClickLabel = stringResource(R.string.account_form_currency_choose),
    )

    ListRow(
        icon = { RoundIcon(AppIcons.Add, MaterialTheme.colorScheme.primary) },
        title = stringResource(R.string.account_picker_add, name),
        subtitle = stringResource(
            when {
                tooLong -> R.string.account_form_error_name_long
                newDebt.onlyName -> R.string.event_new_person
                else -> R.string.account_picker_new_debt
            },
        ),
        trailing = { if (!largeText && !newDebt.onlyName) CurrencyPill() },
        onClick = if (tooLong) null else ({ newDebt.onAdd(name, currency) }),
        titleColor = if (tooLong) MaterialTheme.colorScheme.onSurfaceVariant else pickInk(true),
    )
    // Beside a large name there is no room for the pill.
    if (largeText && !newDebt.onlyName) CurrencyPill(Modifier.padding(start = rowInset + rowIcon() + FinoraSpacing.md, bottom = FinoraSpacing.sm))
    if (pickCurrency) {
        CurrencyPickerSheet(
            selected = currency,
            recent = recentCurrencies,
            onSelect = { chosenCode = it.code; pickCurrency = false },
            onDismiss = { pickCurrency = false },
        )
    }
}

/**
 * Chooses one account. An archived one is there only as the edited operation's own account: it carries an "Archived"
 * badge and stays selectable (design 4.7).
 */
@Composable
fun AccountPickerContent(
    accounts: List<PickableAccount>,
    data: AccountPickerData,
    selectedAccountId: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    newDebt: NewDebtOption? = null,
    several: SeveralAccountsOption? = null,
) {
    val face: @Composable (PickableAccount) -> Unit = { pickable ->
        val account = pickable.account
        PersonFace(
            account.avatar(),
            onClick = { onSelect(account.id) },
            value = when {
                pickable.isArchivedOriginal -> stringResource(R.string.picker_archived_badge)
                account.isUnsaved -> stringResource(R.string.account_new_badge)
                else -> null
            },
            size = FinoraSize.touch,
            chosen = account.id == selectedAccountId,
        )
    }
    AccountSearchColumn(accounts, data, selectedAccountId, newDebt, modifier, several = several, face = face) { pickable, subtitle ->
        val account = pickable.account
        val archived = stringResource(R.string.picker_archived_badge).takeIf { pickable.isArchivedOriginal }
        val bare = LocalBareRows.current
        AccountChoiceRow(account, if (bare && archived != null) archived else subtitle, account.id == selectedAccountId, { onSelect(account.id) }, balance = data.balances[account.id], keepsSubtitle = archived != null) {
            if (archived != null && !bare) FinoraBadge(archived)
        }
    }
}

/**
 * One account or person of a picker that chooses one of them: a check mark on the chosen one, "new" on an unsaved one. Where rows
 * lie on their sheet, the [balance] stands in place of the [subtitle], at the end or, where that is too tight, under the name.
 */
@Composable
internal fun AccountChoiceRow(
    account: Account,
    subtitle: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    balance: Balance? = null,
    /** The [subtitle] says more than what the balance is in. */
    keepsSubtitle: Boolean = false,
    badge: @Composable () -> Unit = {},
) {
    val shown = balance.takeIf { LocalBareRows.current }
    val tight = isTight()
    ListRow(
        icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT) },
        title = account.name,
        subtitle = subtitle.takeIf { shown == null || keepsSubtitle },
        titleColor = pickInk(isSelected),
        titleWeight = bareWeight(),
        below = if (shown != null && tight) ({ AccountBalanceAmount(shown, AmountSmallStyle, muted = !isSelected) }) else null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (LocalBareRows.current) FinoraSpacing.md else FinoraSpacing.sm)) {
                badge()
                if (account.isUnsaved) NewAccountBadge()
                if (shown != null && !tight) AccountBalanceAmount(shown, AmountStyle, muted = !isSelected)
                PickMark(isSelected)
            }
        },
        onClick = onClick,
        modifier = Modifier.semantics { selected = isSelected },
    )
}

// ---- Previews ----

private val previewAccounts: List<PickableAccount> = run {
    val pln = CurrencyRegistry.get("PLN")
    fun account(id: Long, name: String, icon: String, type: AccountType, color: Long?, status: AccountStatus = AccountStatus.ACTIVE) =
        PickableAccount(Account(id, name, pln, type, icon, color, null, status, 0), status == AccountStatus.ARCHIVED)
    listOf(
        account(1, "Main card", "bank", AccountType.BANK, null),
        account(2, "Cash wallet", "cash", AccountType.CASH, 0xFF16A34A),
        account(3, "Old savings", "savings", AccountType.SAVINGS, null, AccountStatus.ARCHIVED),
        account(4, "Denys", "person", AccountType.DEBT, 0xFFEA6A0C),
        account(5, "Anna", "person", AccountType.DEBT, 0xFFDB2777),
        PickableAccount(NewDebt(-2, "Igor", pln, 0xFF9C3FE0).toAccount(), false),
    )
}

private val previewBalances: Map<Long, Balance> = listOf(1L to 482_050L, 2L to 31_000L, 3L to 1_200_000L)
    .associate { (id, minor) -> id to Balance.Value(Money(minor, CurrencyRegistry.get("PLN"))) }

@Composable
private fun AccountPickerPreview(dark: Boolean, selected: Long = 1L, several: SeveralAccountsOption? = null) = PreviewTheme(dark) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        AccountPickerContent(
            previewAccounts,
            AccountPickerData(AccountLayout(), balances = previewBalances),
            selectedAccountId = selected,
            onSelect = {},
            modifier = Modifier.padding(FinoraSpacing.xl),
            newDebt = NewDebtOption(CurrencyRegistry.get("PLN")) { _, _ -> },
            several = several,
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 600, name = "Account picker with several, light")
@Composable
internal fun AccountPickerSeveralPreviewLight() = AccountPickerPreview(dark = false, several = SeveralAccountsOption(null) {})

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, widthDp = 360, heightDp = 600, name = "Account picker with several, dark")
@Composable
private fun AccountPickerSeveralPreviewDark() = AccountPickerPreview(dark = true, several = SeveralAccountsOption(null) {})

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, widthDp = 360, heightDp = 600, name = "Account picker, somebody chosen")
@Composable
private fun AccountPickerPersonPreview() = AccountPickerPreview(dark = true, selected = 4L)

@Preview(showBackground = true, heightDp = 800, name = "Account picker light")
@Composable
internal fun AccountPickerPreviewLight() = AccountPickerPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 800, name = "Account picker dark")
@Composable
private fun AccountPickerPreviewDark() = AccountPickerPreview(dark = true)
