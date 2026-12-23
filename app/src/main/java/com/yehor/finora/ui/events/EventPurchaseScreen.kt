package com.yehor.finora.ui.events

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.ui.common.CategoryTreePickerContent
import com.yehor.finora.ui.common.DateTimePickerFlow
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.common.rememberCloseGuard
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.DateShelfRow
import com.yehor.finora.ui.operations.FormAmountSection
import com.yehor.finora.ui.operations.NoteShelfRow
import com.yehor.finora.ui.operations.rememberAmountCalculator
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime

/** What the form's content can ask for. */
internal class EventPurchaseActions(
    val onClose: () -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onPickPayer: () -> Unit = {},
    val onPickCurrency: () -> Unit = {},
    val onPickCategory: () -> Unit = {},
    val onPickDate: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onTime: (LocalTime) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/** Which picker of the form is open. */
private enum class PurchasePicker { PAYER, CURRENCY, CATEGORY, DATE }

/** A purchase that someone else paid for: who, how much, when and what. */
@Composable
fun EventPurchaseScreen(onBack: () -> Unit, viewModel: EventPurchaseViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(state.done) {
        if (!state.done) return@LaunchedEffect
        if (!deleting) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onBack()
    }
    val guard = rememberCloseGuard()
    val requestClose = { if (guard.request(state.hasUnsavedChanges)) onBack() }
    BackHandler { requestClose() }
    var picker by rememberSaveable { mutableStateOf<PurchasePicker?>(null) }

    EventPurchaseContent(
        state,
        EventPurchaseActions(
            onClose = requestClose,
            onAmount = viewModel::onAmount,
            onPickPayer = { picker = PurchasePicker.PAYER },
            onPickCurrency = { picker = PurchasePicker.CURRENCY },
            onPickCategory = { picker = PurchasePicker.CATEGORY },
            onPickDate = { picker = PurchasePicker.DATE },
            onDate = viewModel::onDate,
            onTime = viewModel::onTime,
            onNote = viewModel::onNote,
            onSave = viewModel::save,
            onDelete = viewModel::onDeleteRequest,
        ),
    )
    PurchasePickers(state, picker, viewModel) { picker = null }
    if (state.confirmDelete) {
        FinoraAlert(
            title = stringResource(R.string.event_purchase_delete_title),
            text = stringResource(R.string.event_purchase_delete_body),
            onConfirm = {
                deleting = true
                viewModel.onConfirmDelete()
            },
            onDismiss = viewModel::onDismissDelete,
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
        )
    }
    DiscardChangesAlert(guard, onDiscard = onBack)
}

@Composable
private fun PurchasePickers(state: EventPurchaseUiState, picker: PurchasePicker?, viewModel: EventPurchaseViewModel, onClose: () -> Unit) {
    val input = state.input
    DateTimePickerFlow(
        open = picker == PurchasePicker.DATE,
        date = input.date,
        time = input.time,
        maxDate = LocalDate.now(),
        onDismiss = onClose,
        onPicked = { date, time ->
            viewModel.onDate(date)
            viewModel.onTime(time)
            onClose()
        },
    )
    when (picker) {
        PurchasePicker.PAYER -> EventPersonSheet(
            title = stringResource(R.string.event_who_paid),
            candidates = state.candidates,
            selectedId = input.payerId,
            data = state.pickerData,
            currency = input.currency,
            onSelect = { viewModel.onPayer(it); onClose() },
            onAdd = { viewModel.onNewPayer(it); onClose() },
            onDismiss = onClose,
        )
        PurchasePicker.CURRENCY -> CurrencyPickerSheet(
            selected = input.currency,
            recent = state.pickerData.recentCurrencies,
            onSelect = { viewModel.onCurrency(it); onClose() },
            onDismiss = onClose,
        )
        PurchasePicker.CATEGORY -> FinoraSheet(onDismiss = onClose) {
            CategoryTreePickerContent(
                tree = remember(state.categories) { CategoryTree(state.categories) },
                type = CategoryType.EXPENSE,
                mode = PickerMode.Assign(),
                selectedId = input.categoryId,
                onSelect = { viewModel.onCategory(it); onClose() },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
        PurchasePicker.DATE, null -> Unit
    }
}

@Composable
internal fun EventPurchaseContent(state: EventPurchaseUiState, actions: EventPurchaseActions) {
    val input = state.input
    val calculator = rememberAmountCalculator()
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val amountError = when {
        TransactionDraftError.AMOUNT_OUT_OF_RANGE in state.errors -> R.string.transaction_form_error_amount_range
        TransactionDraftError.AMOUNT_INVALID in state.errors -> R.string.transaction_form_error_amount_invalid
        TransactionDraftError.AMOUNT_TOO_PRECISE in state.errors -> R.string.transaction_form_error_amount_precise
        TransactionDraftError.AMOUNT_NOT_POSITIVE in state.errors -> R.string.transaction_form_error_amount_positive
        else -> null
    }
    val blocker = when {
        TransactionDraftError.AMOUNT_EMPTY in state.errors -> R.string.transaction_form_error_amount_empty
        state.payer == null -> R.string.event_cta_who_paid
        else -> null
    }
    FormScreen(
        title = stringResource(if (state.isEdit) R.string.event_purchase_edit else R.string.event_purchase_new),
        onBack = actions.onClose,
        bottomBar = {
            FormCtaBar(
                label = stringResource(blocker ?: if (state.isEdit) R.string.transaction_form_cta_save else R.string.event_cta_add_purchase),
                enabled = state.canSave && !calculator.hasError,
                onClick = {
                    calculator.close()
                    actions.onSave()
                },
            )
        },
        actions = {
            if (state.isEdit) RoundIconButton(AppIcons.Delete, stringResource(R.string.action_delete), actions.onDelete)
        },
    ) {
        FormAmountSection(
            amountText = input.amountText,
            sign = "",
            currency = input.currency,
            note = stringResource(R.string.event_purchase_draft_note),
            errorText = amountError?.let { stringResource(it) },
            symbols = symbols,
            onAmountChange = actions.onAmount,
            calculator = calculator,
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                AccountSelectorPill(
                    state.payer?.account,
                    balance = null,
                    symbols = symbols,
                    onClick = actions.onPickPayer,
                    placeholder = stringResource(R.string.event_who_paid),
                    onClickLabel = stringResource(R.string.event_change_payer),
                )
                FilterPill(
                    label = input.currency.code,
                    active = false,
                    onClick = actions.onPickCurrency,
                    trailingIcon = AppIcons.Dropdown,
                    onClickLabel = stringResource(R.string.account_form_currency_choose),
                )
            }
        }
        GroupedCard(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm)) {
            NoteShelfRow(
                label = stringResource(R.string.event_purchase_what),
                hint = stringResource(R.string.event_purchase_what_hint),
                description = input.note,
                isTooLong = TransactionDraftError.DESCRIPTION_TOO_LONG in state.errors,
                onChange = actions.onNote,
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            DateShelfRow(
                date = input.date,
                time = input.time,
                isFuture = TransactionDraftError.DATE_IN_FUTURE in state.errors,
                onOpenPicker = actions.onPickDate,
                onDateChange = actions.onDate,
                onTimeChange = actions.onTime,
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            CategoryShelfRow(
                tree = remember(state.categories) { CategoryTree(state.categories) },
                categoryType = CategoryType.EXPENSE,
                selectedCategoryId = input.categoryId,
                showUncategorized = false,
                showError = false,
                onClick = actions.onPickCategory,
            )
        }
    }
}

// ---- Previews ----

@Composable
private fun EventPurchasePreview(dark: Boolean) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    EventPurchaseContent(
        EventPurchaseUiState(
            loading = false,
            eventName = "New Year",
            input = EventPurchaseInput("120", pln, EventParty.idOf(previewPeople.first()), note = "Pizza"),
            candidates = eventCandidates(previewPeople, emptyList(), emptyList(), pln),
        ),
        EventPurchaseActions(),
    )
}

@Preview(name = "Someone else's purchase · light", heightDp = 1100)
@Composable
private fun EventPurchaseLightPreview() = EventPurchasePreview(false)

@Preview(name = "Someone else's purchase · dark", heightDp = 1100)
@Composable
private fun EventPurchaseDarkPreview() = EventPurchasePreview(true)
