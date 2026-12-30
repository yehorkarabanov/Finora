package com.yehor.finora.ui.recurring

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.StepMark
import com.yehor.finora.designsystem.chart.StepsLine
import com.yehor.finora.designsystem.chart.TimeStep
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.input.FieldHead
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.receipt.DetailsAmount
import com.yehor.finora.designsystem.component.receipt.DetailsField
import com.yehor.finora.designsystem.component.receipt.DetailsForm
import com.yehor.finora.designsystem.component.receipt.DetailsKind
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.ScheduleDraftError
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.operations.AccountPillRow
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.AmountBlock
import com.yehor.finora.ui.operations.AmountEntryPad
import com.yehor.finora.ui.operations.AmountKeypad
import com.yehor.finora.ui.operations.CategoryBadge
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorScaffold
import com.yehor.finora.ui.operations.EditorStage
import com.yehor.finora.ui.operations.FORM_MINUS
import com.yehor.finora.ui.operations.RecentCategoriesRow
import com.yehor.finora.ui.operations.TagsShelfRow
import com.yehor.finora.ui.operations.calculatorErrorText
import com.yehor.finora.ui.operations.initialStage
import com.yehor.finora.ui.operations.rememberAmountCalculator
import com.yehor.finora.ui.operations.rememberAmountCaret
import com.yehor.finora.ui.operations.tagsField
import java.time.LocalDate

// The schedule form where the details of an operation are a receipt.

/**
 * The amount on the keypad, then everything else on a receipt, as for an ordinary entry. A schedule that exists opens on its
 * receipt; there Back and ✕ on the keypad put the amount back as it was.
 */
@Composable
internal fun RecurringReceiptEditor(
    state: RecurringEditUiState,
    callbacks: RecurringEditCallbacks,
    details: DetailsState,
    onPickAccount: () -> Unit,
    onPickCategory: () -> Unit,
) {
    // Which of the two comes first is known with the schedule.
    if (state.loading) {
        Page(Modifier.fillMaxSize()) {}
        return
    }
    val form = state.form
    var stage by rememberSaveable { mutableStateOf(initialStage(state.isEdit)) }
    var amountBefore by rememberSaveable { mutableStateOf(form.amountText) }
    val calculator = rememberAmountCalculator()
    val caret = rememberAmountCaret(form.amountText)
    val symbols = remember { amountSymbols() }
    val today = remember { LocalDate.now() }
    val cta = RecurringCtaLogic.cta(state)
    val editAmount = {
        amountBefore = form.amountText
        stage = EditorStage.AMOUNT
    }
    val cancelAmount = {
        calculator.close()
        callbacks.onAmountChange(amountBefore)
        stage = EditorStage.DETAILS
    }
    val editsAmount = state.isEdit && stage == EditorStage.AMOUNT
    // Before the scaffold: an open calculator takes Back first.
    BackHandler(enabled = editsAmount, onBack = cancelAmount)

    EditorScaffold(
        stage = stage,
        onStageChange = { if (it == EditorStage.AMOUNT) editAmount() else stage = it },
        topBar = { RecurringTopBar(state, callbacks, onClose = if (editsAmount) cancelAmount else callbacks.onBack) },
        amount = { layout ->
            AmountBlock(
                sign = if (form.kind == TransactionKind.INCOME) "+" else FORM_MINUS,
                amountText = form.amountText,
                currencySymbol = state.currency.symbol,
                symbols = symbols,
                error = calculatorErrorText(calculator) ?: recurringAmountError(state),
                maxFontSize = layout.amountMaxFontSize,
                caret = caret,
                calculator = calculator,
                spacing = layout.amountSpacing,
            ) {
                AccountPillRow(!layout.showQuickAmounts, calculator, form.amountText, callbacks.onAmountChange) { modifier ->
                    AccountSelectorPill(state.selectedAccount, balance = null, symbols = symbols, onClick = onPickAccount, modifier = modifier)
                }
            }
        },
        keypad = { layout ->
            AmountEntryPad(
                amountText = form.amountText,
                scale = state.currency.scale,
                currencySymbol = state.currency.symbol,
                caret = caret,
                calculator = calculator,
                onAmountChange = callbacks.onAmountChange,
                showQuickAmounts = layout.showQuickAmounts,
                keyHeight = layout.keyHeight,
            )
        },
        ctaEnabled = !calculator.hasError,
        onBeforeNext = { calculator.close() },
        shelfScroll = rememberScrollState(),
        shelfContent = { RecurringReceipt(state, callbacks, today, editAmount, onPickAccount, onPickCategory) },
        shelfFooter = { PrimaryButton(recurringCtaLabel(cta, amountSuffix = null), callbacks.onSave, enabled = cta is RecurringCta.Ready) },
        details = details,
        detailsFirst = state.isEdit,
        // The caller asks about unsaved changes and closes the form itself.
        confirmDetailsClose = {
            if (state.isEdit) callbacks.onBack()
            !state.isEdit
        },
    )
}

/** What is printed on the receipt: headed with the name and how often, then the amount, what it is for, the schedule and the tags. */
@Composable
internal fun ColumnScope.RecurringReceipt(
    state: RecurringEditUiState,
    callbacks: RecurringEditCallbacks,
    today: LocalDate,
    onEditAmount: () -> Unit,
    onPickAccount: () -> Unit,
    onPickCategory: () -> Unit,
) {
    var choosingTags by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    val type = form.categoryType
    val tree = remember(state.categories) { CategoryTree(state.categories) }
    val symbols = remember { amountSymbols() }
    val rule = form.frequency.rule()
    val head = FieldHead(if (rule.interval > 0) ruleText(rule) else presetLabel(form.frequency.preset)) {
        CategoryBadge(form.categoryId?.let(tree::category), type)
    }
    val amountError = recurringAmountError(state)
    val amount = DetailsAmount(
        sign = if (form.kind == TransactionKind.INCOME) "+" else FORM_MINUS,
        number = AmountKeypad.format(form.amountText, symbols.groupingSeparator, symbols.decimalSeparator),
        symbol = state.currency.symbol,
        isError = amountError != null,
        editLabel = stringResource(R.string.editor_edit_amount),
        onEdit = onEditAmount,
    )
    val fields = listOf(
        DetailsField(DetailsKind.NOTE) {
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                NameRow(state, callbacks.onNameChange, head)
                // Right over the number it is about.
                if (amountError != null) FieldNote(amountError, isError = true)
            }
        },
        DetailsField(DetailsKind.CATEGORY) {
            CategoryShelfRow(
                tree = tree,
                categoryType = type,
                selectedCategoryId = form.categoryId,
                showUncategorized = form.isEdit && !form.hadCategoryBefore,
                showError = ScheduleDraftError.CATEGORY_MISSING in state.errors && form.amountText.isNotBlank(),
                onClick = onPickCategory,
            )
        },
        DetailsField(DetailsKind.SHORTCUTS) {
            RecentCategoriesRow(
                tree = tree,
                categoryType = type,
                selectedCategoryId = form.categoryId,
                recentCategoryIds = state.recentCategoryIds,
                onSelectRecent = callbacks.onCategoryChange,
                onCreateCategory = callbacks.onNavigateCreateCategory?.let { create -> { create(type.name) } },
            )
        },
        DetailsField(DetailsKind.ACCOUNT) {
            // Nothing leaves the account now, so there is no balance to show.
            AccountShelfRow(stringResource(R.string.recurring_label_account), state.selectedAccount, balance = null, symbols = symbols, balanceAfter = null, onClick = onPickAccount)
        },
        DetailsField(DetailsKind.SCHEDULE) { PrintedSchedule(state, callbacks, today) },
        tagsField(form.selectedTagIds.isNotEmpty() || form.pendingTagNames.isNotEmpty(), choosingTags, { choosingTags = it }) {
            TagsShelfRow(
                allTags = state.allTags,
                selectedTagIds = form.selectedTagIds,
                pendingTagNames = form.pendingTagNames,
                onToggleTag = callbacks.onToggleTag,
                onAddPendingTag = callbacks.onAddPendingTag,
                onRemovePendingTag = callbacks.onRemovePendingTag,
                editing = choosingTags,
                onEditingChange = { choosingTags = it },
            )
        },
    )
    DetailsForm(amount, fields)
}

/** How often, the times it comes to as circles, from when and until when. */
@Composable
private fun PrintedSchedule(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, today: LocalDate) {
    val form = state.form
    val intervalError = ScheduleDraftError.INTERVAL_OUT_OF_RANGE in state.errors
    Column {
        ShelfRow(
            icon = {},
            label = stringResource(R.string.recurring_form_repeats),
            onClick = null,
            supporting = if (intervalError) stringResource(R.string.recurring_form_error_interval) else null,
            supportingIsError = intervalError,
            headed = true,
            below = {
                Column(Modifier.padding(top = FinoraSpacing.sm), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    FrequencyPicker(form.frequency, callbacks)
                    FormSteps(state, today)
                }
            },
        )
        val preview = state.preview
        val due = (preview as? FormPreview.Due)?.count
        StartDateRow(
            state,
            callbacks,
            value = shortDay(form.firstDate, today),
            note = when {
                due != null -> pluralStringResource(R.plurals.recurring_form_due_now, due, due)
                preview is FormPreview.Next && preview.date == form.firstDate && preview.date >= today -> dueText(preview.date, today)
                else -> null
            },
            tint = MaterialTheme.mark.takeIf { due != null },
        )
        EndDateRow(state, callbacks, brief = true) { shortDay(it, today) }
    }
}

/** One of the usual rhythms, or a number of days, weeks, months or years. */
@Composable
private fun FrequencyPicker(frequency: FrequencyInput, callbacks: RecurringEditCallbacks) {
    val short = listOf(R.string.recurring_freq_day_short, R.string.period_week, R.string.period_month, R.string.period_year, R.string.recurring_freq_custom_short)
    SegmentedPill(
        options = short.map { stringResource(it) },
        selected = frequency.preset.ordinal,
        onSelect = { callbacks.onPresetChange(FrequencyPreset.entries[it]) },
        descriptions = FrequencyPreset.entries.map { presetLabel(it) },
    )
    if (frequency.preset == FrequencyPreset.CUSTOM) {
        IntervalStepper(text = frequency.customIntervalText, onChange = callbacks.onCustomIntervalChange)
        SegmentedPill(
            options = RecurrenceUnit.entries.map { unitLabel(it) },
            selected = frequency.customUnit.ordinal,
            onSelect = { callbacks.onCustomUnitChange(RecurrenceUnit.entries[it]) },
        )
    }
}

/** The times this form comes to: full circles for what saving creates at once. */
@Composable
private fun FormSteps(state: RecurringEditUiState, today: LocalDate) {
    val form = state.form
    val steps = remember(form, today) { RecurringFormLogic.steps(form, today) }
    if (steps.isEmpty()) return
    val locale = LocalConfiguration.current.locales[0]
    val ahead = steps.filter { it.second != StepMark.Done }.map { shortDay(it.first, today) }
    StepsLine(
        steps.map { (date, mark) -> TimeStep(stepLabel(date, form.frequency.rule(), locale), mark) },
        description = if (ahead.isEmpty()) "" else (listOf(stringResource(R.string.recurring_detail_upcoming)) + ahead).joinToString(),
    )
}
