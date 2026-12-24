package com.yehor.finora.ui.operations

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.payment.PaymentPlan
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.ui.accounts.shortAmount
import com.yehor.finora.ui.common.isLargeText

/**
 * The account row of an expense that several accounts pay: how many, what each pays, and what needs a look or stops the
 * save. [paid] is null while there is no amount to divide; then the row can't be opened.
 */
@Composable
internal fun PaymentShelfRow(payment: SplitDraft, paid: ResolvedSplit?, plan: PaymentPlan?, main: Account?, accounts: List<PickableAccount>, onOpen: () -> Unit) {
    val names = accounts.associate { it.account.id to it.account.name } + (main?.let { mapOf(it.id to it.name) }.orEmpty())
    val mainName = main?.name.orEmpty()
    val count = severalAccounts(payment)
    val parts = paid?.let { split ->
        (listOf(mainName to split.mine) + split.people.map { names[it.accountId].orEmpty() to it.share })
            .filter { (_, money) -> money.amountMinor > 0 }
            .joinToString(" · ") { (name, money) -> "$name ${shortAmount(money.amountMinor, money.currency, signed = false)}" }
    } ?: stringResource(R.string.split_needs_amount)
    // Beside a large label there is no room for the value.
    val largeText = isLargeText()
    ShelfRow(
        icon = { RoundIcon(AppIcons.Account, MaterialTheme.colorScheme.primary) },
        label = stringResource(R.string.account_group_accounts),
        onClick = onOpen.takeIf { paid != null },
        supporting = if (largeText) "$count\n$parts" else parts,
        trailing = { if (!largeText) ShelfValue(count) },
        below = paid?.let { split ->
            {
                val blocked = when (plan) {
                    PaymentPlan.DebtsDontFit -> stringResource(R.string.payment_debts_dont_fit, split.total.currency.code)
                    PaymentPlan.MainPaysNothing -> stringResource(R.string.payment_main_pays_nothing, mainName)
                    else -> null
                }
                BillProblems(
                    errors = billErrors(split, names, R.string.payment_too_much, R.string.payment_missing_for) + listOfNotNull(blocked),
                    warnings = billWarnings(split, mainName, names),
                )
            }
        },
    )
}

/** "2 accounts": the main one and those in [payment]. */
@Composable
internal fun severalAccounts(payment: SplitDraft): String = (payment.people.size + 1).let { pluralStringResource(R.plurals.accounts_count, it, it) }
