package com.yehor.finora.ui.events

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.ui.common.CategoryPickerSheet
import com.yehor.finora.ui.common.DateTimePickerFlow
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.rememberCloseGuard
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.AddAnotherRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.DateShelfRow
import com.yehor.finora.ui.operations.FormAmountSection
import com.yehor.finora.ui.operations.NoteShelfRow
import com.yehor.finora.ui.operations.amountErrorText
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
    /** An [EventCandidate] id, or [EventParty.ME]. */
    val onToggleParty: (Long) -> Unit = {},
    val onAddAnother: (Boolean) -> Unit = {},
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
    LaunchedEffect(state.savedCount) { if (state.savedCount > 0) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    val guard = rememberCloseGuard()
    val requestClose = { if (guard.request(state.hasUnsavedChanges)) onBack() }
    BackHandler { requestClose() }
    var picker by rememberSaveable { mutableStateOf<PurchasePicker?>(null) }

    // The next purchase starts at the top again, where its amount is.
    key(state.savedCount) {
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
                onToggleParty = viewModel::onToggleParty,
                onAddAnother = viewModel::onAddAnother,
                onSave = viewModel::save,
                onDelete = viewModel::onDeleteRequest,
            ),
        )
    }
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
        PurchasePicker.CATEGORY -> CategoryPickerSheet(
            tree = remember(state.categories) { CategoryTree(state.categories) },
            type = CategoryType.EXPENSE,
            selectedId = input.categoryId,
            onSelect = { viewModel.onCategory(it); onClose() },
            onDismiss = onClose,
        )
        PurchasePicker.DATE, null -> Unit
    }
}

@Composable
internal fun EventPurchaseContent(state: EventPurchaseUiState, actions: EventPurchaseActions) {
    val input = state.input
    val calculator = rememberAmountCalculator()
    val symbols = remember { DecimalFormatSymbols.getInstance() }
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
            // Said where the next amount is about to be typed.
            note = stringResource(if (state.savedCount > 0 && input.amountText.isEmpty()) R.string.transaction_form_saved_another else R.string.event_purchase_draft_note),
            errorText = amountErrorText(state.errors),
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
        PurchaseFields(state, actions, Modifier.padding(top = FinoraSpacing.sm))
    }
}

/** What was bought, when and for whom: the form under its keypad. */
@Composable
internal fun PurchaseFields(state: EventPurchaseUiState, actions: EventPurchaseActions, modifier: Modifier = Modifier) {
    val input = state.input
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        GroupedCard(Modifier.fillMaxWidth()) {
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
        if (state.people.isNotEmpty()) PartiesCard(state, actions)
        if (!state.isEdit) AddAnotherRow(state.addAnother, actions.onAddAnother)
    }
}

/** For whom it was bought. Exact shares are set later, on the split page: here only who had it is likely to be known. */
@Composable
private fun PartiesCard(state: EventPurchaseUiState, actions: EventPurchaseActions) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(ListRowInset), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Overline(stringResource(R.string.event_for_whom), heading = true)
            val me = PartyPill(myAvatar(), stringResource(R.string.split_me), state.takesPart(EventParty.ME), onClick = { actions.onToggleParty(EventParty.ME) })
            PartyPills(
                listOf(me) + state.people.map { person ->
                    PartyPill(avatarOf(person.account), person.name, state.takesPart(person.id), onClick = { actions.onToggleParty(person.id) })
                },
                note = partiesNote(state),
            )
        }
    }
}

@Composable
private fun partiesNote(state: EventPurchaseUiState): String {
    val parties = state.input.parties ?: return stringResource(R.string.event_for_everybody)
    val alone = parties.singleOrNull()
    val each = state.total?.let { Money(it.amountMinor / parties.size, it.currency) }
    return when {
        alone == EventParty.ME -> stringResource(R.string.event_only_mine)
        alone != null -> stringResource(R.string.event_only_person, state.people.find { it.id == alone }?.name.orEmpty())
        each != null -> stringResource(R.string.event_each, each.format())
        else -> stringResource(R.string.event_planned_count, parties.size, state.people.size + 1)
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
