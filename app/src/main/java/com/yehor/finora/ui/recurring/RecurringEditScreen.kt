package com.yehor.finora.ui.recurring

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.DayToCome
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.input.FieldHead
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.InlineTextField
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.input.digitsOnly
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.ShelfAside
import com.yehor.finora.designsystem.component.list.ShelfContentInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfSign
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.component.receipt.rememberDetailsState
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.hasReceipt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.ScheduleDraftError
import com.yehor.finora.domain.recurring.ScheduleDraftValidator
import com.yehor.finora.ui.common.AccountPickerContent
import com.yehor.finora.ui.common.CategoryPickerSheet
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.errorOutline
import com.yehor.finora.ui.common.rememberCloseGuard
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.AmountKeypad
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorHeaderRow
import com.yehor.finora.ui.operations.EditorMoreMenu
import com.yehor.finora.ui.operations.FORM_MINUS
import com.yehor.finora.ui.operations.FormAmountSection
import com.yehor.finora.ui.operations.RecentCategoriesRow
import com.yehor.finora.ui.operations.TagsShelfRow
import com.yehor.finora.ui.operations.rememberAmountCalculator
import java.time.LocalDate

/** Everything the stateless form content can ask for; defaults make previews trivial. */
class RecurringEditCallbacks(
    val onBack: () -> Unit = {},
    val onKindChange: (TransactionKind) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onAccountChange: (Long) -> Unit = {},
    val onCategoryChange: (Long?) -> Unit = {},
    val onToggleTag: (Long) -> Unit = {},
    val onAddPendingTag: (String) -> Unit = {},
    val onRemovePendingTag: (String) -> Unit = {},
    val onPresetChange: (FrequencyPreset) -> Unit = {},
    val onCustomUnitChange: (RecurrenceUnit) -> Unit = {},
    val onCustomIntervalChange: (String) -> Unit = {},
    val onFirstDateChange: (LocalDate) -> Unit = {},
    val onEndDateChange: (LocalDate?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onNavigateCreateCategory: ((String) -> Unit)? = null,
)

@Composable
fun RecurringEditScreen(
    onBack: () -> Unit,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    viewModel: RecurringEditViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val details = rememberDetailsState()
    LaunchedEffect(state.saved) {
        if (state.saved) {
            if (!state.deleted) details.tearOff()
            onBack()
        }
    }

    // User close paths (✕, Back) ask first; the saved effect above calls onBack directly.
    val guard = rememberCloseGuard()
    val hasUnsavedChanges by rememberUpdatedState(state.hasUnsavedChanges)
    val requestClose = { if (guard.request(hasUnsavedChanges)) onBack() }
    val latestRequestClose by rememberUpdatedState(requestClose)
    BackHandler(enabled = true) { latestRequestClose() }

    val callbacks = remember(viewModel, onBack, onNavigateCreateCategory) {
        RecurringEditCallbacks(
            onBack = { latestRequestClose() },
            onKindChange = viewModel::onKindChange,
            onNameChange = viewModel::onNameChange,
            onAmountChange = viewModel::onAmountChange,
            onAccountChange = viewModel::onAccountChange,
            onCategoryChange = viewModel::onCategoryChange,
            onToggleTag = viewModel::onToggleTag,
            onAddPendingTag = viewModel::onAddPendingTag,
            onRemovePendingTag = viewModel::onRemovePendingTag,
            onPresetChange = viewModel::onPresetChange,
            onCustomUnitChange = viewModel::onCustomUnitChange,
            onCustomIntervalChange = viewModel::onCustomIntervalChange,
            onFirstDateChange = viewModel::onFirstDateChange,
            onEndDateChange = viewModel::onEndDateChange,
            onSave = viewModel::save,
            onDelete = viewModel::onDeleteRequest,
            onNavigateCreateCategory = onNavigateCreateCategory,
        )
    }

    RecurringEditContent(state, callbacks, details)
    SaveDialogs(state, viewModel)
    DiscardChangesAlert(guard, onDiscard = onBack)
    state.deleteCount?.let { count ->
        RecurringDeleteAlert(
            generatedCount = count,
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onDismissDelete,
        )
    }
}

/** The form with its pickers: one page, or the keypad and then a receipt ([RecurringReceiptEditor]). */
@Composable
fun RecurringEditContent(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, details: DetailsState = rememberDetailsState()) {
    var pickAccount by rememberSaveable { mutableStateOf(false) }
    var pickCategory by rememberSaveable { mutableStateOf(false) }
    if (hasReceipt()) {
        RecurringReceiptEditor(state, callbacks, details, onPickAccount = { pickAccount = true }, onPickCategory = { pickCategory = true })
    } else {
        RecurringPageForm(state, callbacks, onPickAccount = { pickAccount = true }, onPickCategory = { pickCategory = true })
    }

    if (pickAccount) {
        FinoraSheet(onDismiss = { pickAccount = false }) {
            AccountPickerContent(
                accounts = state.accounts,
                // No new person here: a schedule can only use an account that exists.
                data = state.pickerData,
                selectedAccountId = state.form.accountId,
                onSelect = {
                    callbacks.onAccountChange(it)
                    pickAccount = false
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }

    if (pickCategory) {
        CategoryPickerSheet(
            tree = remember(state.categories) { CategoryTree(state.categories) },
            type = state.form.categoryType,
            selectedId = state.form.categoryId,
            onSelect = {
                callbacks.onCategoryChange(it)
                pickCategory = false
            },
            onDismiss = { pickCategory = false },
        )
    }
}

/** Everything on one page: the amount with its keypad, the name and the category, the schedule. */
@Composable
private fun RecurringPageForm(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, onPickAccount: () -> Unit, onPickCategory: () -> Unit) {
    var editingTags by rememberSaveable { mutableStateOf(false) }
    val calculator = rememberAmountCalculator()

    val form = state.form
    val isIncome = form.kind == TransactionKind.INCOME
    val categoryType = form.categoryType
    val tree = remember(state.categories) { CategoryTree(state.categories) }

    val currency = state.currency
    val selectedAccount = state.selectedAccount
    val symbols = remember { amountSymbols() }
    val formattedAmount = AmountKeypad.format(form.amountText, symbols.groupingSeparator, symbols.decimalSeparator)

    val archivedNote = if (selectedAccount?.status == AccountStatus.ARCHIVED) {
        stringResource(R.string.account_detail_archived_banner)
    } else {
        null
    }
    val cta = RecurringCtaLogic.cta(state)

    FormScreen(
        topBar = {
            RecurringTopBar(state, callbacks)
        },
        bottomBar = {
            FormCtaBar(
                label = recurringCtaLabel(
                    cta = cta,
                    amountSuffix = form.amountText.takeIf { it.isNotEmpty() }?.let { "$formattedAmount ${currency.symbol}" },
                ),
                enabled = cta is RecurringCta.Ready && !calculator.hasError,
                onClick = {
                    calculator.close()
                    callbacks.onSave()
                },
            )
        },
    ) {
        FormAmountSection(
            amountText = form.amountText,
            sign = if (isIncome) "+" else FORM_MINUS,
            currency = currency,
            note = archivedNote,
            errorText = recurringAmountError(state),
            symbols = symbols,
            onAmountChange = callbacks.onAmountChange,
            calculator = calculator,
        ) {
            AccountSelectorPill(selectedAccount, balance = null, symbols = symbols, onClick = onPickAccount)
        }

        // Name → category → tags: one card.
        val nameTooLong = ScheduleDraftError.NAME_TOO_LONG in state.errors
        val nameEmpty = ScheduleDraftError.NAME_EMPTY in state.errors && form.amountText.isNotBlank()
        val categoryMissing = ScheduleDraftError.CATEGORY_MISSING in state.errors && form.amountText.isNotBlank()
        GroupedCard(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).errorOutline(nameTooLong || nameEmpty || categoryMissing)) {
            NameRow(state, callbacks.onNameChange)
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            CategoryShelfRow(
                tree = tree,
                categoryType = categoryType,
                selectedCategoryId = form.categoryId,
                showUncategorized = form.isEdit && !form.hadCategoryBefore,
                showError = categoryMissing,
                onClick = onPickCategory,
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            TagsShelfRow(
                allTags = state.allTags,
                selectedTagIds = form.selectedTagIds,
                pendingTagNames = form.pendingTagNames,
                onToggleTag = callbacks.onToggleTag,
                onAddPendingTag = callbacks.onAddPendingTag,
                onRemovePendingTag = callbacks.onRemovePendingTag,
                editing = editingTags,
                onEditingChange = { editingTags = it },
            )
        }
        RecentCategoriesRow(
            tree = tree,
            categoryType = categoryType,
            selectedCategoryId = form.categoryId,
            recentCategoryIds = state.recentCategoryIds,
            onSelectRecent = callbacks.onCategoryChange,
            onCreateCategory = callbacks.onNavigateCreateCategory?.let { nav -> { nav(categoryType.name) } },
            modifier = Modifier.padding(top = FinoraSpacing.sm),
        )

        TitledSection(stringResource(R.string.recurring_form_schedule_section), Modifier.padding(top = FinoraSpacing.sm)) {
            val rangeError = ScheduleDraftError.DATE_OUT_OF_RANGE in state.errors
            val tooMany = ScheduleDraftError.TOO_MANY_PAST_OCCURRENCES in state.errors
            val endBeforeStart = ScheduleDraftError.END_BEFORE_START in state.errors
            val intervalError = ScheduleDraftError.INTERVAL_OUT_OF_RANGE in state.errors
            ScheduleCard(
                state,
                callbacks,
                Modifier.errorOutline(intervalError || rangeError || tooMany || endBeforeStart || state.handledConflict != null),
            )
        }
        PreviewRow(state)
    }
}

internal val RecurringFormState.categoryType: CategoryType
    get() = if (kind == TransactionKind.INCOME) CategoryType.INCOME else CategoryType.EXPENSE

@Composable
internal fun RecurringTopBar(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, onClose: () -> Unit = callbacks.onBack) {
    EditorHeaderRow(
        tabs = listOf(
            stringResource(R.string.transaction_kind_expense),
            stringResource(R.string.transaction_kind_income),
        ),
        selected = if (state.form.kind == TransactionKind.INCOME) 1 else 0,
        locked = state.form.typeLocked,
        onSelect = { callbacks.onKindChange(if (it == 1) TransactionKind.INCOME else TransactionKind.EXPENSE) },
        onClose = onClose,
        menu = if (state.isEdit) {
            { EditorMoreMenu(onDuplicate = null, onDelete = callbacks.onDelete) }
        } else {
            null
        },
    )
}

/** The amount's validation message, or null. */
@Composable
internal fun recurringAmountError(state: RecurringEditUiState): String? = when {
    state.isOverflow -> stringResource(R.string.recurring_form_error_overflow)
    ScheduleDraftError.AMOUNT_OUT_OF_RANGE in state.errors -> stringResource(R.string.transaction_form_error_amount_range)
    ScheduleDraftError.AMOUNT_INVALID in state.errors -> stringResource(R.string.transaction_form_error_amount_invalid)
    ScheduleDraftError.AMOUNT_TOO_PRECISE in state.errors -> stringResource(R.string.transaction_form_error_amount_precise)
    ScheduleDraftError.AMOUNT_NOT_POSITIVE in state.errors -> stringResource(R.string.transaction_form_error_amount_positive)
    else -> null
}

// ---------------------------------------------------------------------------
// Group 1: name
// ---------------------------------------------------------------------------

@Composable
internal fun NameRow(state: RecurringEditUiState, onNameChange: (String) -> Unit, head: FieldHead? = null) {
    val form = state.form
    val tooLong = ScheduleDraftError.NAME_TOO_LONG in state.errors
    // With the amount already typed before, only the button says that the name is missing.
    val showEmpty = head == null && ScheduleDraftError.NAME_EMPTY in state.errors && form.amountText.isNotBlank()
    FormTextRow(
        head = head,
        icon = { ShelfIcon(AppIcons.Edit) },
        label = stringResource(R.string.recurring_form_name),
        value = form.name,
        onValueChange = onNameChange,
        hint = stringResource(R.string.recurring_form_name_hint),
        notes = {
            when {
                tooLong -> FieldNote(stringResource(R.string.recurring_form_error_name_long), isError = true)
                showEmpty -> FieldNote(stringResource(R.string.recurring_form_error_name_empty), isError = true)
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Group 2: schedule
// ---------------------------------------------------------------------------

/** How often it repeats, from when and until when. */
@Composable
internal fun ScheduleCard(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, modifier: Modifier = Modifier) {
    GroupedCard(Modifier.fillMaxWidth().then(modifier)) {
        RepeatsRow(state, callbacks)
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        StartDateRow(state, callbacks)
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        EndDateRow(state, callbacks)
    }
}

@Composable
private fun RepeatsRow(state: RecurringEditUiState, callbacks: RecurringEditCallbacks) {
    val frequency = state.form.frequency
    val intervalError = ScheduleDraftError.INTERVAL_OUT_OF_RANGE in state.errors
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Recurring) },
        label = stringResource(R.string.recurring_form_repeats),
        onClick = null,
        supporting = if (intervalError) stringResource(R.string.recurring_form_error_interval) else null,
        supportingIsError = intervalError,
        trailing = { if (!intervalError) ShelfValue(ruleText(frequency.rule())) },
        below = {
            Column(Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.sm), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                PillFlow {
                    FrequencyPreset.entries.forEach { preset ->
                        FilterPill(
                            label = presetLabel(preset),
                            active = frequency.preset == preset,
                            onClick = { callbacks.onPresetChange(preset) },
                        )
                    }
                }
                if (frequency.preset == FrequencyPreset.CUSTOM) {
                    IntervalStepper(
                        text = frequency.customIntervalText,
                        onChange = callbacks.onCustomIntervalChange,
                    )
                    PillFlow {
                        RecurrenceUnit.entries.forEach { unit ->
                            FilterPill(
                                label = unitLabel(unit),
                                active = frequency.customUnit == unit,
                                onClick = { callbacks.onCustomUnitChange(unit) },
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Digits of the longest interval, 365. */
private const val INTERVAL_DIGITS = 3

/** "Every  [-]  N  [+]": the number can also be typed; all changes go through [onChange] as text. */
@Composable
internal fun IntervalStepper(text: String, onChange: (String) -> Unit) {
    val current = text.trim().toIntOrNull()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        Text(
            stringResource(R.string.recurring_form_every),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = FinoraSpacing.xs),
        )
        FormStepButton(
            icon = AppIcons.Remove,
            description = stringResource(R.string.recurring_form_interval_decrease),
            enabled = (current ?: 2) > 1,
            onClick = { onChange(((current ?: 2) - 1).coerceAtLeast(1).toString()) },
        )
        InlineTextField(
            value = text,
            onValueChange = onChange,
            hint = "",
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            inputTransformation = digitsOnly(INTERVAL_DIGITS),
            modifier = Modifier.width(Dimens.Recurring.IntervalFieldWidth),
        )
        FormStepButton(
            icon = AppIcons.Add,
            description = stringResource(R.string.recurring_form_interval_increase),
            enabled = (current ?: 0) < 365,
            onClick = { onChange(((current ?: 0) + 1).coerceAtMost(365).toString()) },
        )
    }
}

/** [note] is what comes of the date, and [tint] a dot of attention; both only on a receipt. */
@Composable
internal fun StartDateRow(
    state: RecurringEditUiState,
    callbacks: RecurringEditCallbacks,
    value: String = formatScheduleDate(state.form.firstDate),
    note: String? = null,
    tint: Color? = null,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    val rangeError = ScheduleDraftError.DATE_OUT_OF_RANGE in state.errors
    val tooMany = ScheduleDraftError.TOO_MANY_PAST_OCCURRENCES in state.errors
    val conflict = state.handledConflict
    val errors = listOfNotNull(
        if (rangeError) stringResource(R.string.recurring_form_error_date_range) else null,
        conflict?.let { stringResource(R.string.recurring_form_error_not_after_handled, formatScheduleDate(it)) },
        if (tooMany) stringResource(R.string.recurring_form_error_too_many) else null,
    )
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Calendar) },
        label = stringResource(if (form.isEdit) R.string.recurring_form_next_occurrence else R.string.recurring_form_starts_on),
        onClick = { picking = true },
        supporting = errors.joinToString("\n").ifEmpty { null },
        supportingIsError = errors.isNotEmpty(),
        tint = tint,
        trailing = {
            ShelfValue(value)
            if (note != null) ShelfAside(note)
            ShelfSign()
        },
    )
    if (picking) {
        FormDateSheet(
            title = stringResource(if (form.isEdit) R.string.recurring_form_next_occurrence else R.string.recurring_form_starts_on),
            initial = form.firstDate,
            maxDate = ScheduleDraftValidator.MAX_DATE,
            onDismiss = { picking = false },
            onPicked = callbacks.onFirstDateChange,
        )
    }
}

/** With [brief] the label and the button that clears the date are short. */
@Composable
internal fun EndDateRow(
    state: RecurringEditUiState,
    callbacks: RecurringEditCallbacks,
    brief: Boolean = false,
    format: @Composable (LocalDate) -> String = { formatScheduleDate(it) },
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    val endBeforeStart = ScheduleDraftError.END_BEFORE_START in state.errors
    ShelfRow(
        icon = { ShelfIcon(AppIcons.Calendar) },
        label = stringResource(if (brief) R.string.recurring_label_ends else R.string.recurring_form_ends_on),
        onClick = { picking = true },
        supporting = if (endBeforeStart) stringResource(R.string.recurring_form_error_end_before_start) else null,
        supportingIsError = endBeforeStart,
        trailing = {
            val end = form.endDate
            ShelfValue(
                end?.let { format(it) } ?: stringResource(R.string.recurring_form_end_never),
                muted = end == null,
            )
            if (end != null && brief) {
                RoundIconButton(AppIcons.Close, stringResource(R.string.recurring_form_clear_end), { callbacks.onEndDateChange(null) })
            } else if (end != null) {
                SmallPill(
                    label = stringResource(R.string.recurring_form_clear_end),
                    onClick = { callbacks.onEndDateChange(null) },
                )
            } else {
                ShelfSign()
            }
        },
    )
    if (picking) {
        FormDateSheet(
            title = stringResource(R.string.recurring_form_ends_on),
            initial = form.endDate ?: form.firstDate,
            maxDate = ScheduleDraftValidator.MAX_DATE,
            onDismiss = { picking = false },
            onPicked = { callbacks.onEndDateChange(it) },
        )
    }
}

@Composable
internal fun PreviewRow(state: RecurringEditUiState) {
    val next = state.preview as? FormPreview.Next
    if (next == null) {
        PreviewText(state)
        return
    }
    val today = remember { LocalDate.now() }
    val title = stringResource(R.string.recurring_form_preview_next, formatScheduleDate(next.date))
    DayToCome(title, dueText(next.date, today), next.date, today) { PreviewText(state) }
}

@Composable
private fun PreviewText(state: RecurringEditUiState) {
    val (icon, text) = when (val preview = state.preview) {
        FormPreview.None -> return
        is FormPreview.Next ->
            AppIcons.Calendar to stringResource(R.string.recurring_form_preview_next, formatScheduleDate(preview.date))
        is FormPreview.Due -> AppIcons.Recurring to pluralStringResource(
            R.plurals.recurring_form_preview_due,
            preview.count,
            preview.count,
            rangeText(preview.first, preview.last),
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(IconSize.Small),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------

@Composable
private fun SaveDialogs(state: RecurringEditUiState, viewModel: RecurringEditViewModel) {
    when (val gate = state.gate) {
        null -> Unit
        is SaveGate.CurrencyChange -> FinoraAlert(
            title = stringResource(R.string.recurring_currency_title),
            text = stringResource(R.string.recurring_currency_body, gate.info.newFormatted, gate.info.oldFormatted),
            confirmLabel = stringResource(R.string.recurring_currency_confirm),
            onConfirm = viewModel::onConfirmGate,
            onDismiss = viewModel::onDismissGate,
        )
        is SaveGate.PastOccurrences -> FinoraAlert(
            title = pluralStringResource(R.plurals.recurring_past_title, gate.count, gate.count),
            text = stringResource(R.string.recurring_past_body, rangeText(gate.first, gate.last)),
            confirmLabel = stringResource(R.string.recurring_past_confirm),
            onConfirm = viewModel::onConfirmGate,
            onDismiss = viewModel::onDismissGate,
        )
    }

    if (state.showOpeningOrderDialog) {
        FinoraAlert(
            title = stringResource(R.string.account_form_initial_date),
            text = stringResource(R.string.recurring_opening_order_body),
            confirmLabel = stringResource(R.string.action_confirm),
            onConfirm = viewModel::onConfirmOpeningOrder,
            onDismiss = viewModel::onDismissOpeningOrder,
        )
    }

    if (state.showArchivedError) {
        FinoraAlert(
            title = stringResource(R.string.recurring_error_title),
            text = stringResource(R.string.recurring_error_archived),
            confirmLabel = stringResource(R.string.recurring_error_ok),
            onConfirm = viewModel::onDismissArchivedError,
            onDismiss = viewModel::onDismissArchivedError,
            dismissLabel = null,
        )
    }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

private fun receiptState(form: (RecurringFormState) -> RecurringFormState = { it }): RecurringEditUiState {
    val sample = previewSchedule()
    val filled = form(
        RecurringFormState(name = "Rent", amountText = "1850", accountId = sample.account.id, categoryId = sample.category?.id, firstDate = LocalDate.now().plusDays(2)),
    )
    return RecurringEditUiState(
        form = filled,
        loading = false,
        accounts = listOf(PickableAccount(sample.account, isArchivedOriginal = false)),
        categories = listOfNotNull(sample.category),
        recentCategoryIds = listOfNotNull(sample.category?.id),
        errors = if (filled.name.isEmpty()) setOf(ScheduleDraftError.NAME_EMPTY) else emptySet(),
        preview = RecurringFormLogic.preview(filled, LocalDate.now()),
    )
}

/** The receipt of the form as it is filled in, new, and with an interval of its own that began in the past. */
@Composable
private fun ReceiptPreviews(dark: Boolean) = PreviewTheme(dark) {
    Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        listOf(
            receiptState(),
            receiptState { it.copy(name = "", categoryId = null) },
            receiptState { it.copy(frequency = FrequencyInput(FrequencyPreset.CUSTOM, RecurrenceUnit.WEEK, "2"), firstDate = LocalDate.now().minusWeeks(5), endDate = LocalDate.now().plusMonths(8)) },
        ).forEach { state ->
            Column(Modifier.weight(1f)) { RecurringReceipt(state, RecurringEditCallbacks(), LocalDate.now(), {}, {}, {}) }
        }
    }
}

@Preview(name = "Receipt of a schedule · light", widthDp = 1080, heightDp = 760)
@Composable
internal fun RecurringReceiptLightPreview() = ReceiptPreviews(dark = false)

@Preview(name = "Receipt of a schedule · dark", widthDp = 1080, heightDp = 760)
@Composable
internal fun RecurringReceiptDarkPreview() = ReceiptPreviews(dark = true)

private fun previewState() = RecurringEditUiState(
    form = RecurringFormState(
        name = "Rent",
        amountText = "1250.5",
        frequency = FrequencyInput(FrequencyPreset.CUSTOM, RecurrenceUnit.WEEK, "2"),
        firstDate = LocalDate.of(2026, 12, 1),
    ),
    loading = false,
    preview = FormPreview.Next(LocalDate.of(2026, 12, 1)),
)

@Preview(name = "Recurring form light", showBackground = true, heightDp = 1500)
@Composable
internal fun RecurringEditLightPreview() {
    PreviewTheme(dark = false) { RecurringEditContent(previewState(), RecurringEditCallbacks()) }
}

@Preview(name = "Recurring form dark", showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 1500)
@Composable
private fun RecurringEditDarkPreview() {
    PreviewTheme(dark = true) { RecurringEditContent(previewState(), RecurringEditCallbacks()) }
}
