package com.yehor.finora.ui.payment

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
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.split.BillFooter
import com.yehor.finora.ui.split.BillMode
import com.yehor.finora.ui.split.BillPartsContent
import com.yehor.finora.ui.split.BillPartsText
import com.yehor.finora.ui.split.SplitSheetState
import com.yehor.finora.ui.split.rememberSplitSheetState

/** Never "me", "share" or "split": those are about people who owe a part, here money only leaves accounts. */
internal val PaymentText = BillPartsText(
    title = R.string.payment_title,
    searchHint = R.string.action_search,
    change = R.string.editor_edit_amount,
    partOf = R.string.payment_part_of,
    recorded = R.string.payment_recorded,
    willBe = R.string.payment_will_take,
    willBeAtRate = R.string.payment_will_take_at_rate,
    missing = R.string.payment_missing,
    tooMuch = R.string.payment_too_much,
    rest = R.string.payment_rest,
)

/**
 * Chooses the accounts that pay a bill of [total] and how much each. [main] has the first row and the bill's currency;
 * [others] are the money accounts that may join in, in the order to show them. "Done" reports the payment: with a single
 * account when that one pays everything, and with another main account when [main] was unticked. The bill keeps its currency
 * then; only a single account in another one pays it all in its own, as the sheet showed it. Each account in [balances] says
 * what its part leaves on it.
 */
@Composable
fun PaymentSheet(
    total: Money,
    main: Account,
    initial: SplitDraft?,
    others: List<PickableAccount>,
    data: AccountPickerData,
    rates: RateTable,
    balances: Map<Long, Money>,
    onDone: (PaymentDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    // Outside of the sheet's window, so it is kept with the screen that opened it.
    val state = rememberSplitSheetState(total, initial, others, data, mode = BillMode.PAID)
    FinoraSheet(onDismiss = onDismiss) {
        PaymentSheetContent(state, main, data, rates, balances, onDone)
    }
}

/** The sheet's content without its window, for previews. */
@Composable
private fun PaymentSheetContent(
    state: SplitSheetState,
    main: Account,
    data: AccountPickerData,
    rates: RateTable,
    balances: Map<Long, Money>,
    onDone: (PaymentDraft) -> Unit,
    modifier: Modifier = Modifier,
) = BillPartsContent(
    state = state,
    text = PaymentText,
    footer = { split -> BillFooter(stringResource(R.string.payment_footer), split.excess?.let { split.total + it } ?: split.total) },
    data = data,
    rates = rates,
    onDone = {
        val draft = PaymentDraft(main.id, state.result(rates) ?: SplitDraft(ShareRule.Equal, emptyList()))
        val inBillCurrency = state.rows.filter { it.currency == state.total.currency }.map { it.id }.toSet() + main.id
        val foreign = state.resolve(rates).people.singleOrNull()
        onDone(draft.normalized(inBillCurrency) ?: PaymentDraft(requireNotNull(foreign).accountId, SplitDraft(ShareRule.Equal, emptyList()), foreign.recorded))
    },
    modifier = modifier,
    first = main,
    balances = balances,
)

// ---- Previews ----

@Composable
private fun PaymentPreview(dark: Boolean, editing: Long? = null) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    val accounts = listOf("Parents" to 0xFF7C3AED, "My card" to 0xFF2563EB, "Cash" to 0xFF16A34A).mapIndexed { i, (name, color) ->
        Account(i + 1L, name, pln, AccountType.BANK, "bank", color, null, AccountStatus.ACTIVE, 0)
    }
    val state = remember {
        SplitSheetState(Money(400_000, pln), SplitDraft(ShareRule.Equal, listOf(SplitPerson(2, ShareRule.Fraction(4)))), accounts.drop(1), BillMode.PAID)
            .apply { if (editing != null) open(editing) }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        val balances = mapOf(1L to Money(850_000, pln), 2L to Money(80_000, pln))
        PaymentSheetContent(state, accounts.first(), AccountPickerData(), RateTable.EMPTY, balances, onDone = {}, modifier = Modifier.padding(FinoraSpacing.xl))
    }
}

@Preview(name = "Payment · light", widthDp = 380, heightDp = 760)
@Composable
private fun PaymentLightPreview() = PaymentPreview(dark = false)

@Preview(name = "Payment, keypad · dark", widthDp = 380, heightDp = 760)
@Composable
private fun PaymentKeypadDarkPreview() = PaymentPreview(dark = true, editing = 2)
