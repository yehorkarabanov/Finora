package com.yehor.finora.ui.split

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerModel
import com.yehor.finora.ui.operations.newPerson
import java.time.LocalDate

/**
 * Someone else paid the bill: [account] takes the first row, gets what nobody took and the rounding, as I do in a bill
 * of mine. I am one of the people then, by [myId].
 */
data class SplitPayer(val account: Account, val myId: Long)

/**
 * Chooses who shares a bill of [total] and how. [people] are the debts that may be ticked, in any order; [findable] ones
 * only show up when their name is typed. "Done" reports the split, or null when nobody shares the bill with its payer,
 * with the people created here; closing the sheet reports nothing. It knows nothing about the bill itself, so any bill
 * can use it: [payer] is null for one I paid, and [onlyNames] adds people without choosing a currency for their debt.
 */
@Composable
fun SplitSheet(
    total: Money,
    initial: SplitDraft?,
    people: List<PickableAccount>,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    onDismiss: () -> Unit,
    payer: SplitPayer? = null,
    findable: List<PickableAccount> = emptyList(),
    onlyNames: Boolean = false,
) {
    // Outside of the sheet's window, so it is kept with the screen that opened it.
    val state = rememberSplitSheetState(total, initial, people, data, findable)
    FinoraSheet(onDismiss = onDismiss) {
        SplitSheetContent(state, data, rates, onDone, payer = payer, onlyNames = onlyNames)
    }
}

@Composable
internal fun rememberSplitSheetState(
    total: Money,
    initial: SplitDraft?,
    people: List<PickableAccount>,
    data: AccountPickerData,
    findable: List<PickableAccount> = emptyList(),
    mode: BillMode = BillMode.SHARED,
): SplitSheetState {
    // People by use, settled ones included; the data loads a moment after the sheet may open.
    val accounts = remember(people, data) {
        val debts = people.filter { it.account.type == AccountType.DEBT }
        val ordered = AccountPickerModel.matches(debts, data, "").map { it.account }
        ordered + people.map { it.account }.filter { it !in ordered }
    }
    val state = rememberSaveable(total, saver = SplitSheetState.saver(total, accounts, mode)) { SplitSheetState(total, initial, accounts, mode) }
    SideEffect {
        state.accounts = accounts
        state.findable = findable.map { it.account }
    }
    return state
}

internal val SplitText = BillPartsText(
    title = R.string.split_sheet_title,
    searchHint = R.string.account_picker_search,
    change = R.string.split_change_share,
    partOf = R.string.split_share_of,
    recorded = R.string.split_recorded_as_debt,
    willBe = R.string.split_will_record,
    willBeAtRate = R.string.split_will_record_at_rate,
    missing = R.string.split_enter_recorded_any,
    tooMuch = R.string.split_too_much,
)

/** The sheet's content without its window, for tests and previews. */
@Composable
internal fun SplitSheetContent(
    state: SplitSheetState,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    modifier: Modifier = Modifier,
    payer: SplitPayer? = null,
    onlyNames: Boolean = false,
) = BillPartsContent(
    state = state,
    text = SplitText,
    footer = { split ->
        val mine = if (payer == null) split.mine else split.people.find { it.accountId == payer.myId }?.share ?: Money.zero(split.total.currency)
        BillFooter(stringResource(R.string.split_my_share), mine)
    },
    data = data,
    rates = rates,
    onDone = { state.report(rates, onDone) },
    modifier = modifier,
    first = payer?.account,
    myId = payer?.myId,
    onlyNames = onlyNames,
    onAdd = { name, currency -> state.add(newPerson(name, currency, state.rows)) },
)

/** Gives back the split with the people created in the sheet who are in it. */
internal fun SplitSheetState.report(rates: RateTable, onDone: (SplitDraft?, List<NewDebt>) -> Unit) {
    val result = result(rates)
    onDone(result, newDebts.filter { new -> result?.people.orEmpty().any { it.accountId == new.id } })
}

// ---- Previews ----

@Composable
private fun SplitPreview(dark: Boolean, euro: Boolean = false, editing: Long? = null, draft: SplitDraft? = null) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    val eur = CurrencyRegistry.get("EUR")
    val people = listOf("Denys" to 0xFFEA6A0C, "Anna" to 0xFFDB2777, "Vadym" to 0xFF4F46E5).mapIndexed { i, (name, color) ->
        PickableAccount(Account(i + 1L, name, pln, AccountType.DEBT, DEBT_ICON, color, null, AccountStatus.ACTIVE, 0), false)
    }
    val total = if (euro) Money(6_000, eur) else Money(18_000, pln)
    val initial = draft ?: SplitDraft(ShareRule.Equal, listOf(SplitPerson(1), SplitPerson(2)))
    val state = remember { SplitSheetState(total, initial, people.map { it.account }).apply { if (editing != null) open(editing) } }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        SplitSheetContent(
            state = state,
            data = AccountPickerData(),
            rates = RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote("4.27".toBigDecimal(), LocalDate.of(2026, 12, 23), 0))),
            onDone = { _, _ -> },
            modifier = Modifier.padding(FinoraSpacing.xl),
        )
    }
}

@Preview(name = "Split · light", widthDp = 380, heightDp = 760)
@Composable
private fun SplitLightPreview() = SplitPreview(dark = false)

@Preview(name = "Split, keypad · dark", widthDp = 380, heightDp = 760)
@Composable
private fun SplitKeypadDarkPreview() = SplitPreview(dark = true, editing = 1)

@Preview(name = "Split, other currency · dark", widthDp = 380, heightDp = 760)
@Composable
private fun SplitEuroDarkPreview() = SplitPreview(dark = true, euro = true, editing = 1)

@Preview(name = "Split, other currency · light", widthDp = 380, heightDp = 760)
@Composable
private fun SplitEuroLightPreview() = SplitPreview(dark = false, euro = true)
