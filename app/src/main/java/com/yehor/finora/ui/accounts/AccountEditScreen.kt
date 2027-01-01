package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.HeadlineField
import com.yehor.finora.designsystem.component.input.MinusFlipsSign
import com.yehor.finora.designsystem.component.input.PickerStrip
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.bleed
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.component.sheet.DateSheet
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyLabel
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.formSectionLead
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.account.AccountDraftError
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.OpeningDatePolicy
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.ColorPicker
import com.yehor.finora.ui.common.ColorSwatch
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.IconColorEmblem
import com.yehor.finora.ui.common.IconPicker
import com.yehor.finora.ui.common.errorOutline
import com.yehor.finora.ui.common.utcDate
import com.yehor.finora.ui.common.utcMillis
import java.time.ZoneOffset

@Composable
fun AccountEditScreen(
    onBack: () -> Unit,
    viewModel: AccountEditViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    val policy = remember { viewModel.policy() }
    val now = remember { System.currentTimeMillis() }

    AccountEditContent(
        state = state,
        policy = policy,
        now = now,
        onBack = onBack,
        onName = viewModel::onName,
        onType = viewModel::onType,
        onCurrency = viewModel::onCurrency,
        onIcon = viewModel::onIcon,
        onColor = viewModel::onColor,
        onDescription = viewModel::onDescription,
        onAmount = viewModel::onAmount,
        onDate = viewModel::onDate,
        onSave = viewModel::save,
    )
}

@Composable
internal fun AccountEditContent(
    state: AccountFormState,
    policy: OpeningDatePolicy,
    now: Long,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onType: (AccountType) -> Unit,
    onCurrency: (Currency) -> Unit,
    onIcon: (String) -> Unit,
    onColor: (Long) -> Unit,
    onDescription: (String) -> Unit,
    onAmount: (String) -> Unit,
    onDate: (Long) -> Unit,
    onSave: () -> Unit,
) {
    val errors = AccountFormLogic.errors(state)
    val blocker = AccountFormLogic.blocker(state, policy, now)
    val dateTooLate = AccountFormLogic.dateTooLate(state, policy, now)
    val openingEnabled = AccountFormLogic.openingSectionEnabled(state)

    var showCurrencies by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    // The empty-name error appears only once the user has typed in the field; the CTA explains it before that.
    var nameTouched by rememberSaveable { mutableStateOf(false) }

    FormScreen(
        title = stringResource(if (state.isEdit) R.string.account_form_edit_title else R.string.account_form_new_title),
        onBack = onBack,
        bottomBar = {
            FormCtaBar(
                label = ctaLabel(state.isEdit, blocker, ofPerson = state.type == AccountType.DEBT),
                enabled = blocker == null,
                onClick = onSave,
                error = if (state.saveFailed) stringResource(R.string.account_form_error_generic) else null,
            )
        },
    ) {
        NameGroup(
            state = state,
            nameError = when {
                AccountDraftError.NAME_TOO_LONG in errors -> R.string.account_form_error_name_long
                nameTouched && AccountDraftError.NAME_EMPTY in errors ->
                    if (state.type == AccountType.DEBT) R.string.account_form_person_name_empty else R.string.account_form_error_name_empty
                else -> null
            },
            onName = { nameTouched = true; onName(it) },
            onCurrencyClick = { showCurrencies = true },
            onIcon = onIcon,
            onColor = onColor,
        )

        TitledSection(stringResource(R.string.account_form_type), Modifier.padding(top = formSectionLead)) {
            AccountTypeGrid(selected = state.type, onSelect = onType)
        }

        TitledSection(stringResource(R.string.account_form_initial_balance), Modifier.padding(top = formSectionLead)) {
            OpeningGroup(
                state = state,
                enabled = openingEnabled,
                errors = errors,
                dateTooLate = dateTooLate,
                onAmount = onAmount,
                onDateClick = { showDatePicker = true },
            )
        }

        if (!hasDots()) TitledSection(stringResource(R.string.picker_icon) + " · " + stringResource(R.string.picker_color), Modifier.padding(top = formSectionLead)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                IconPicker(IconKeys.accountGroups, state.icon, state.color, ColorPalette.ACCOUNT_DEFAULT, onIcon)
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                Column(Modifier.padding(ListRowInset)) {
                    Text(
                        stringResource(R.string.picker_color),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = FinoraSpacing.md),
                    )
                    ColorPicker(state.color, onColor)
                }
            }
        }

        TitledSection(stringResource(R.string.account_form_description), Modifier.padding(top = formSectionLead)) {
            DescriptionCard(
                value = state.description,
                isError = AccountDraftError.DESCRIPTION_TOO_LONG in errors,
                onValueChange = onDescription,
            )
        }
    }

    if (showCurrencies) {
        CurrencyPickerSheet(
            selected = state.currency,
            recent = state.recentCurrencies,
            onSelect = { onCurrency(it); showCurrencies = false },
            onDismiss = { showCurrencies = false },
        )
    }
    if (showDatePicker) {
        OpeningDateDialog(
            initialMillis = state.dateMillis,
            policy = policy,
            latestAllowed = policy.latestAllowed(now, state.earliestOtherEntryAt),
            onSelect = { onDate(it); showDatePicker = false },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
private fun ctaLabel(isEdit: Boolean, blocker: AccountFormBlocker?, ofPerson: Boolean): String = stringResource(
    when (blocker) {
        null -> if (isEdit) R.string.account_form_cta_save else R.string.account_form_cta_create
        AccountFormBlocker.LOADING -> R.string.account_form_cta_loading
        AccountFormBlocker.SAVING -> R.string.account_form_cta_saving
        AccountFormBlocker.NAME_EMPTY -> if (ofPerson) R.string.account_form_person_name_empty else R.string.account_form_blocker_name
        AccountFormBlocker.NAME_TOO_LONG -> R.string.account_form_blocker_name_long
        AccountFormBlocker.CURRENCY_MISSING -> R.string.account_form_blocker_currency
        AccountFormBlocker.AMOUNT_INVALID -> R.string.account_form_blocker_amount
        AccountFormBlocker.DESCRIPTION_TOO_LONG -> R.string.account_form_blocker_description
        AccountFormBlocker.DATE_TOO_LATE -> R.string.account_form_blocker_date
    },
)

/**
 * Name with the live icon badge, then the currency row (locked once the account exists). In a look with dots the account shows
 * itself, as a category does: its large icon, which opens the sheet for it and its colour, the name under it, and the
 * colours in a line, for the colour is what tells accounts apart.
 */
@Composable
internal fun NameGroup(
    state: AccountFormState,
    nameError: Int?,
    onName: (String) -> Unit,
    onCurrencyClick: () -> Unit,
    onIcon: (String) -> Unit = {},
    onColor: (Long) -> Unit = {},
) {
    // A debt is kept on an account of its own, but what it is called is a person.
    val ofPerson = state.type == AccountType.DEBT
    val namePlaceholder = stringResource(if (ofPerson) R.string.account_form_person_name_placeholder else R.string.account_form_name_placeholder)
    val currency = state.currency
    val currencyLabel = rememberCurrencyLabel()
    val currencyText = currency?.let(currencyLabel) ?: stringResource(R.string.account_form_currency_choose)
    val currencyRow = @Composable {
        ShelfRow(
            icon = { ShelfIcon(if (state.isEdit) AppIcons.Lock else AppIcons.Currency) },
            label = stringResource(R.string.account_form_currency),
            onClick = if (state.isEdit) null else onCurrencyClick,
            supporting = if (state.isEdit) stringResource(R.string.account_form_currency_locked) else null,
            trailing = {
                ShelfValue(currencyText, muted = currency == null || state.isEdit)
                if (!state.isEdit) {
                    Icon(AppIcons.Dropdown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
    if (hasDots()) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterHorizontally) {
            IconColorEmblem(IconKeys.accountGroups, state.icon, state.color, ColorPalette.ACCOUNT_DEFAULT, onIcon, onColor)
            HeadlineField(state.name, onName, namePlaceholder)
            if (nameError != null) FieldNote(stringResource(nameError), isError = true)
            // A stored colour that has just been read is there at once, without scrolling to it.
            key(state.loaded) {
                PickerStrip(
                    ColorPalette.colors,
                    ColorPalette.resolve(state.color, ColorPalette.ACCOUNT_DEFAULT),
                    { it },
                    Modifier.bleed(pageMargin),
                    inset = pageMargin,
                    gap = 0.dp,
                ) { argb, chosen -> ColorSwatch(argb, chosen, onColor, small = true) }
            }
        }
        GroupedCard(Modifier.fillMaxWidth()) { currencyRow() }
        return
    }
    GroupedCard(Modifier.fillMaxWidth().errorOutline(nameError != null)) {
        FormTextRow(
            icon = { IconBadge(state.icon, state.color, ColorPalette.ACCOUNT_DEFAULT) },
            label = stringResource(if (ofPerson) R.string.account_form_person_name else R.string.account_form_name),
            value = state.name,
            onValueChange = onName,
            hint = namePlaceholder,
            textStyle = MaterialTheme.typography.titleMedium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            notes = { if (nameError != null) FieldNote(stringResource(nameError), isError = true) },
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        currencyRow()
    }
}

/** Every account type at once, 3 x 2 on a phone; fewer columns when a name does not fit at a large font scale. */
@Composable
internal fun AccountTypeGrid(selected: AccountType, onSelect: (AccountType) -> Unit, modifier: Modifier = Modifier) {
    EqualColumns(FinoraSpacing.sm, modifier.fillMaxWidth().selectableGroup()) {
        AccountType.entries.forEach { type ->
            ActionTile(
                icon = IconCatalog.get(type.iconKey),
                label = stringResource(type.labelRes()),
                onClick = { onSelect(type) },
                selected = type == selected,
            )
        }
    }
}

@Composable
internal fun OpeningGroup(
    state: AccountFormState,
    enabled: Boolean,
    errors: Set<AccountDraftError>,
    dateTooLate: Boolean,
    onAmount: (String) -> Unit,
    onDateClick: () -> Unit,
) {
    if (!enabled) {
        GroupedCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(ListRowInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) {
                ShelfIcon(AppIcons.Income)
                Text(
                    stringResource(R.string.account_form_unarchive_to_add),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    // A new account's opening balance is always dated today; the date is editable only later.
    val showDate = state.isEdit
    val amountError = errors.firstOrNull { it in AMOUNT_ERROR_SET }
    val dateError = dateTooLate || state.dateOrderRejected
    val earliest = state.earliestOtherEntryAt
    GroupedCard(Modifier.fillMaxWidth().errorOutline(amountError != null || (showDate && dateError))) {
        val negative = state.amountText.trim().startsWith("-")
        val signToggleLabel = stringResource(R.string.account_form_sign_toggle)
        FormTextRow(
            icon = { ShelfIcon(AppIcons.Income) },
            label = null,
            value = state.amountText,
            onValueChange = onAmount,
            hint = "0",
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            inputTransformation = MinusFlipsSign,
            trailing = {
                Text(state.currency?.symbol.orEmpty(), style = MaterialTheme.typography.titleMedium)
                SmallPill(
                    onClick = { onAmount(AccountFormLogic.toggleSign(state.amountText)) },
                    modifier = Modifier.semantics { contentDescription = signToggleLabel },
                    label = if (negative) "−" else "+",
                )
            },
            notes = {
                amountError?.let {
                    FieldNote(
                        stringResource(
                            when (it) {
                                AccountDraftError.AMOUNT_TOO_PRECISE -> R.string.account_form_error_amount_precise
                                AccountDraftError.AMOUNT_OUT_OF_RANGE -> R.string.account_form_error_amount_range
                                else -> R.string.account_form_error_amount_invalid
                            },
                        ),
                        isError = true,
                    )
                }
                AccountFormLogic.balanceDelta(state)?.let { delta ->
                    Text(
                        stringResource(R.string.account_form_delta_warning, delta.format()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            },
        )
        if (showDate) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ShelfRow(
                icon = { ShelfIcon(AppIcons.Calendar) },
                label = stringResource(R.string.transaction_form_date),
                onClick = onDateClick,
                supporting = when {
                    dateError -> stringResource(R.string.account_form_error_date_order)
                    earliest != null -> stringResource(R.string.account_form_earliest_helper, formatDate(earliest))
                    else -> null
                },
                supportingIsError = dateError,
                trailing = {
                    ShelfValue(formatDate(state.dateMillis), color = if (dateError) MaterialTheme.colorScheme.error else null)
                    Icon(
                        AppIcons.Next,
                        contentDescription = stringResource(R.string.account_form_pick_date),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

private val AMOUNT_ERROR_SET = setOf(
    AccountDraftError.AMOUNT_INVALID,
    AccountDraftError.AMOUNT_TOO_PRECISE,
    AccountDraftError.AMOUNT_OUT_OF_RANGE,
)

@Composable
private fun DescriptionCard(value: String, isError: Boolean, onValueChange: (String) -> Unit) {
    GroupedCard(Modifier.fillMaxWidth().errorOutline(isError)) {
        FormTextRow(
            icon = { ShelfIcon(AppIcons.Edit) },
            label = null,
            value = value,
            onValueChange = onValueChange,
            hint = stringResource(R.string.account_form_description),
            singleLine = false,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            notes = { if (isError) FieldNote(stringResource(R.string.account_form_error_description_long), isError = true) },
        )
    }
}

/** The date sheet works in local dates, the policy in UTC-midnight picker millis; [OpeningDatePolicy] maps to and from local day starts. */
@Composable
private fun OpeningDateDialog(
    initialMillis: Long,
    policy: OpeningDatePolicy,
    latestAllowed: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    DateSheet(
        title = stringResource(R.string.account_form_initial_date),
        date = utcDate(policy.toPickerUtcMidnight(initialMillis)),
        maxDate = utcDate(policy.toPickerUtcMidnight(latestAllowed)),
        onConfirm = { onSelect(policy.fromPickerUtcMidnight(utcMillis(it))) },
        onDismiss = onDismiss,
    )
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

private const val PREVIEW_DAY = 24L * 60 * 60 * 1000

@Preview(showBackground = true, heightDp = 900, name = "New account light")
@Composable
internal fun AccountEditNewLightPreview() = AccountEditPreview(dark = false, edit = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 900, name = "New account dark")
@Composable
private fun AccountEditNewDarkPreview() = AccountEditPreview(dark = true, edit = false)

@Preview(showBackground = true, heightDp = 1000, name = "Edit account light")
@Composable
internal fun AccountEditEditLightPreview() = AccountEditPreview(dark = false, edit = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 1000, name = "Edit account dark")
@Composable
private fun AccountEditEditDarkPreview() = AccountEditPreview(dark = true, edit = true)

@Preview(widthDp = 640, heightDp = 360, name = "Edit account, a phone on its side")
@Composable
private fun AccountEditSidewaysPreview() = AccountEditPreview(dark = false, edit = true, color = ColorPalette.colors[26])

@Composable
private fun AccountEditPreview(dark: Boolean, edit: Boolean, color: Long = ColorPalette.ACCOUNT_DEFAULT) {
    val usd = remember { CurrencyRegistry.get("USD") }
    val state = if (edit) {
        AccountFormState(
            isEdit = true, loaded = true, name = "Main card", type = AccountType.BANK, currency = usd,
            icon = "account_balance", color = color, description = "Salary goes here",
            amountText = "-1200.50", dateMillis = 100 * PREVIEW_DAY, originalOpeningMinor = 100_000,
            earliestOtherEntryAt = 120 * PREVIEW_DAY, saveFailed = true,
        )
    } else {
        AccountFormState(loaded = true, name = "", amountText = "")
    }
    PreviewTheme(dark) {
        AccountEditContent(
            state = state,
            policy = OpeningDatePolicy(ZoneOffset.UTC),
            now = 130 * PREVIEW_DAY,
            onBack = {}, onName = {}, onType = {}, onCurrency = {}, onIcon = {}, onColor = {},
            onDescription = {}, onAmount = {}, onDate = {}, onSave = {},
        )
    }
}
