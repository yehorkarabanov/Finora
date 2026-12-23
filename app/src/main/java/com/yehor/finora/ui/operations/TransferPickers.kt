package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.AccountPickerContent
import com.yehor.finora.ui.common.CategoryTreePickerContent
import com.yehor.finora.ui.common.DateTimePickerFlow
import com.yehor.finora.ui.common.PickerMode
import java.time.LocalDate
import com.yehor.finora.ui.common.NewDebtOption

internal enum class AccountSide { SOURCE, DEST }

/** Which Transfer picker is open; saved as plain values (the side by enum name) so it survives rotation. */
internal class TransferPickerState(
    private val sideState: MutableState<String?>,
    private val categoryState: MutableState<Boolean>,
    private val dateTimeState: MutableState<Boolean>,
) {
    var side: AccountSide?
        get() = sideState.value?.let { AccountSide.valueOf(it) }
        set(value) { sideState.value = value?.name }
    var category: Boolean
        get() = categoryState.value
        set(value) { categoryState.value = value }
    var dateTime: Boolean
        get() = dateTimeState.value
        set(value) { dateTimeState.value = value }
}

@Composable
internal fun rememberTransferPickerState(): TransferPickerState {
    val side = rememberSaveable { mutableStateOf<String?>(null) }
    val category = rememberSaveable { mutableStateOf(false) }
    val dateTime = rememberSaveable { mutableStateOf(false) }
    return remember(side, category, dateTime) { TransferPickerState(side, category, dateTime) }
}

/** The account sheet (for the chosen side), category sheet and date/time flow of a Transfer. */
@Composable
internal fun TransferPickers(
    state: TransferEditUiState,
    actions: TransferFormActions,
    pickers: TransferPickerState,
    onNavigateCreateCategory: ((String) -> Unit)?,
) {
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

    pickers.side?.let { side ->
        // A new person gets the other side's currency, or the one this side shows while there is no other.
        val newDebtCurrency = if (side == AccountSide.SOURCE) {
            state.destAccount?.currency ?: state.sentCurrency()
        } else {
            state.sourceAccount?.currency ?: state.receivedCurrency()
        }
        FinoraSheet(onDismiss = { pickers.side = null }) {
            AccountPickerContent(
                accounts = if (side == AccountSide.SOURCE) state.sourceChoices else state.destChoices,
                data = state.pickerData,
                selectedAccountId = if (side == AccountSide.SOURCE) state.sourceAccountId else state.destAccountId,
                onSelect = {
                    if (side == AccountSide.SOURCE) actions.onSourceChange(it) else actions.onDestChange(it)
                    pickers.side = null
                },
                newDebt = NewDebtOption(newDebtCurrency) { name, currency ->
                    actions.onNewDebt(side, name, currency)
                    pickers.side = null
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }

    if (pickers.category) {
        FinoraSheet(onDismiss = { pickers.category = false }) {
            CategoryTreePickerContent(
                tree = tree,
                type = CategoryType.TRANSFER,
                mode = PickerMode.Assign(),
                selectedId = state.selectedCategoryId,
                onCreate = onNavigateCreateCategory?.let { nav -> { pickers.category = false; nav(CategoryType.TRANSFER.name) } },
                onSelect = {
                    actions.onCategoryChange(it)
                    pickers.category = false
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.lg),
            )
        }
    }
}
