package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.common.AccountPickerContent
import com.yehor.finora.ui.common.CategoryTreePickerContent
import com.yehor.finora.ui.common.DateTimePickerFlow
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.events.EventPickerSheet
import com.yehor.finora.ui.split.SplitSheet
import java.time.LocalDate

/** Which Expense / Income picker is open; each flag survives rotation and process death. */
internal class ExpenseIncomePickerState(
    private val accountState: MutableState<Boolean>,
    private val categoryState: MutableState<Boolean>,
    private val dateTimeState: MutableState<Boolean>,
    private val splitState: MutableState<Boolean>,
    private val eventState: MutableState<Boolean>,
) {
    var account: Boolean
        get() = accountState.value
        set(value) { accountState.value = value }
    var category: Boolean
        get() = categoryState.value
        set(value) { categoryState.value = value }
    var dateTime: Boolean
        get() = dateTimeState.value
        set(value) { dateTimeState.value = value }
    var split: Boolean
        get() = splitState.value
        set(value) { splitState.value = value }
    var event: Boolean
        get() = eventState.value
        set(value) { eventState.value = value }
}

@Composable
internal fun rememberExpenseIncomePickerState(): ExpenseIncomePickerState {
    val account = rememberSaveable { mutableStateOf(false) }
    val category = rememberSaveable { mutableStateOf(false) }
    val dateTime = rememberSaveable { mutableStateOf(false) }
    val split = rememberSaveable { mutableStateOf(false) }
    val event = rememberSaveable { mutableStateOf(false) }
    return remember(account, category, dateTime, split, event) { ExpenseIncomePickerState(account, category, dateTime, split, event) }
}

/** The account sheet, category sheet, split sheet, event sheet and date/time flow of an Expense / Income. */
@Composable
internal fun ExpenseIncomePickers(
    state: TransactionEditUiState,
    actions: ExpenseIncomeActions,
    pickers: ExpenseIncomePickerState,
    onNavigateCreateCategory: ((String) -> Unit)?,
) {
    val categoryType = if (state.kind == TransactionKind.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    val tree = remember(state.categories) { CategoryTree(state.categories) }

    DateTimePickerFlow(
        open = pickers.dateTime,
        date = state.date,
        time = state.time,
        maxDate = LocalDate.now(),
        onDismiss = { pickers.dateTime = false },
        onPicked = { date, time ->
            actions.onDateChange(date)
            actions.onTimeChange(time)
            pickers.dateTime = false
        },
    )

    if (pickers.account) {
        FinoraSheet(onDismiss = { pickers.account = false }) {
            AccountPickerContent(
                accounts = state.accounts,
                data = state.pickerData,
                selectedAccountId = state.selectedAccountId,
                onSelect = {
                    actions.onAccountChange(it)
                    pickers.account = false
                },
                newDebt = NewDebtOption(state.currency) { name, currency ->
                    actions.onNewDebt(name, currency)
                    pickers.account = false
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }

    val total = state.total
    // A new form is empty after the process was killed; its split sheet must not come back with the first digit.
    LaunchedEffect(state.baseline != null) { if (state.baseline != null && state.total == null) pickers.split = false }
    if (pickers.split && total != null) {
        SplitSheet(
            total = total,
            initial = state.split,
            people = state.splitPeople,
            data = state.pickerData,
            rates = state.rates,
            onDone = { split, newDebts ->
                actions.onSplitChange(split, newDebts)
                pickers.split = false
            },
            onDismiss = { pickers.split = false },
        )
    }

    if (pickers.event) {
        EventPickerSheet(
            events = state.events,
            selectedId = state.eventId,
            onSelect = {
                actions.onEventChange(it)
                pickers.event = false
            },
            onDismiss = { pickers.event = false },
        )
    }

    if (pickers.category) {
        FinoraSheet(onDismiss = { pickers.category = false }) {
            CategoryTreePickerContent(
                tree = tree,
                type = categoryType,
                mode = PickerMode.Assign(),
                selectedId = state.selectedCategoryId,
                onCreate = onNavigateCreateCategory?.let { nav -> { pickers.category = false; nav(categoryType.name) } },
                onSelect = {
                    actions.onCategoryChange(it)
                    pickers.category = false
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }
}
