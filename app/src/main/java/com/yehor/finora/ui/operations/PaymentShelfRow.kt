package com.yehor.finora.ui.operations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentPlan
import com.yehor.finora.domain.payment.leaves
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.ui.payment.BalanceLeft

/**
 * The account row of an expense that several accounts pay: how many, what each pays, and what needs a look or stops the
 * save. [paid] is null while there is no amount to divide; then the row can't be opened. With [balances] each account has
 * a line of its own that says what is left on it.
 */
@Composable
internal fun PaymentShelfRow(
    payment: SplitDraft,
    paid: ResolvedSplit?,
    plan: PaymentPlan?,
    main: Account?,
    accounts: List<PickableAccount>,
    balances: Map<Long, Money>,
    onOpen: () -> Unit,
) {
    val names = (accounts.map { it.account } + listOfNotNull(main)).associate { it.id to it.name }
    val mainName = main?.name.orEmpty()
    val blocked = when (plan) {
        PaymentPlan.DebtsDontFit -> stringResource(R.string.payment_debts_dont_fit)
        PaymentPlan.MainPaysNothing -> stringResource(R.string.payment_main_pays_nothing, mainName)
        is PaymentPlan.Ready, null -> null
    }
    // What is left on each account, while a new payment is entered; the main one has no id among the parts.
    val left: (Long?) -> Money? = if (paid == null || plan !is PaymentPlan.Ready || balances.isEmpty()) {
        { null }
    } else {
        { id -> paid.leaves(id, balances[id ?: main?.id]) }
    }
    BillShelfRow(
        icon = AppIcons.Linked,
        label = stringResource(R.string.account_group_accounts),
        value = severalAccounts(payment),
        parts = if (paid == null) {
            stringResource(R.string.split_needs_amount)
        } else {
            partsText(listOf(NamedPart(mainName, paid.mine)) + paid.people.map { it.named(names) })
        },
        errors = paid?.let { billErrors(it, names, R.string.payment_too_much, R.string.payment_missing_for) }.orEmpty() + listOfNotNull(blocked),
        warnings = paid?.let { billWarnings(it, mainName, names) }.orEmpty(),
        onOpen = onOpen.takeIf { paid != null },
        heading = stringResource(R.string.details_paid_from),
        group = paid?.let { bill ->
            (listOf(null to NamedPart(mainName, bill.mine)) + bill.sharing.map { it.accountId to it.named(names) })
                .filter { (_, part) -> part.share.amountMinor > 0 }
                .map { (id, part) -> groupPart(part, left(id)?.let { money -> { BalanceLeft(money) } }) }
        }.orEmpty(),
        lines = if (paid == null || plan !is PaymentPlan.Ready || balances.isEmpty()) {
            null
        } else {
            {
                if (paid.mine.amountMinor > 0) BalanceLeft(paid.leaves(null, balances[main?.id]), partText(NamedPart(mainName, paid.mine)))
                paid.sharing.forEach { BalanceLeft(paid.leaves(it.accountId, balances[it.accountId]), partText(it.named(names))) }
            }
        },
    )
}

/** "2 accounts": the main one and those in [payment]. */
@Composable
internal fun severalAccounts(payment: SplitDraft): String = (payment.people.size + 1).let { pluralStringResource(R.plurals.accounts_count, it, it) }
