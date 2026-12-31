package com.yehor.finora.ui.split

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.operations.newPerson

internal val DebtTransferText = BillPartsText(
    title = R.string.debt_transfer,
    searchHint = R.string.account_picker_search,
    change = R.string.editor_edit_amount,
    partOf = R.string.debt_transfer_part_of,
    recorded = R.string.split_recorded_as_debt,
    willBe = R.string.split_will_record,
    willBeAtRate = R.string.split_will_record_at_rate,
    missing = R.string.split_enter_recorded_any,
    tooMuch = R.string.transaction_form_error_amount_range,
    note = R.string.debt_transfer_note,
    nobody = R.string.debt_transfer_nobody,
)

/**
 * Whose debts I take over from [payer], on top of [mine]. Nothing is divided: every amount is of its own and changes no
 * other. "Done" reports them as the shares of a split, or null when there is nobody, with the people created here.
 */
@Composable
fun DebtTransferSheet(
    mine: Money,
    payer: Account,
    initial: SplitDraft?,
    people: List<PickableAccount>,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    onDismiss: () -> Unit,
) {
    // Outside of the sheet's window, so it is kept with the screen that opened it.
    val state = rememberSplitSheetState(mine, initial, people, data, mode = BillMode.ADDED)
    FinoraSheet(onDismiss = onDismiss) {
        DebtTransferSheetContent(state, payer, data, rates, onDone)
    }
}

/** The sheet's content without its window, for tests and previews. */
@Composable
internal fun DebtTransferSheetContent(
    state: SplitSheetState,
    payer: Account,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    modifier: Modifier = Modifier,
) = BillPartsContent(
    state = state,
    text = DebtTransferText,
    footer = { split -> DebtTransferFooter(split.mine, split.total, payer) },
    data = data,
    rates = rates,
    onDone = { state.report(rates, onDone) },
    modifier = modifier,
    onAdd = { name, currency -> state.add(newPerson(name, currency, state.rows + payer)) },
)

/** My own debt, and what [payer] gets with everybody's on top of it. */
@Composable
internal fun DebtTransferFooter(mine: Money, total: Money, payer: Account) {
    Column {
        BillFooter(stringResource(R.string.debt_transfer_mine), mine, isLast = false)
        BillFooter(stringResource(R.string.debt_transfer_total, payer.name), total)
    }
}

// ---- Previews ----

@Composable
private fun DebtTransferPreview(dark: Boolean, mine: Long = 10_000, editing: Long? = null) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    val (vadym, igor, anna) = listOf("Vadym" to 0xFF4F46E5, "Igor" to 0xFFEA6A0C, "Anna" to 0xFFDB2777).mapIndexed { i, (name, color) ->
        Account(i + 1L, name, pln, AccountType.DEBT, DEBT_ICON, color, null, AccountStatus.ACTIVE, 0)
    }
    val state = remember {
        SplitSheetState(Money(mine, pln), null, listOf(igor, anna), BillMode.ADDED).apply {
            toggle(igor.id)
            if (editing != null) open(editing)
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        DebtTransferSheetContent(state, vadym, AccountPickerData(), RateTable.EMPTY, { _, _ -> }, Modifier.padding(FinoraSpacing.xl))
    }
}

@Preview(name = "Debt transfer · light", widthDp = 380, heightDp = 640)
@Composable
private fun DebtTransferLightPreview() = DebtTransferPreview(dark = false)

@Preview(name = "Debt transfer · dark", widthDp = 380, heightDp = 640)
@Composable
private fun DebtTransferDarkPreview() = DebtTransferPreview(dark = true)

@Preview(name = "Debt transfer, keypad · dark", widthDp = 380, heightDp = 760)
@Composable
private fun DebtTransferKeypadPreview() = DebtTransferPreview(dark = true, editing = 2)
