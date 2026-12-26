package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.money.Money

/** What saving an operation in another currency does, for the user to confirm. */
data class ReassignmentDialogInfo(
    val before: Money,
    val after: Money,
    /** What the balances get and lose, the accounts of the saved operation first; those that stay as they are left out. */
    val balanceChanges: List<BalanceChange>,
) {
    /** The same number in another currency. Otherwise it was converted or typed anew. */
    val sameNumber: Boolean get() = before.toPlainString().toBigDecimal().compareTo(after.toPlainString().toBigDecimal()) == 0
}

object CurrencyReassignment {

    /** [givenBack] is what the balances get when the saved operation is gone, [draft] what is saved instead. */
    fun balanceChanges(givenBack: List<BalanceChange>, draft: TransactionDraft, accountOf: (Long) -> Account?): List<BalanceChange> {
        val taken = draft.entries().mapNotNull { (id, minor) -> accountOf(id)?.let { BalanceChange(it, Money(minor, it.currency)) } }
        return (givenBack + taken).groupBy { it.account.id }.values
            .map { changes -> BalanceChange(changes.first().account, changes.map { it.money }.reduce(Money::plus)) }
            .filter { it.money.amountMinor != 0L }
    }

    /** Account and signed amount in its currency: who pays, then what the debts get. */
    private fun TransactionDraft.entries(): List<Pair<Long, Long>> {
        val paid = when {
            parts.isNotEmpty() -> parts.map { it.accountId to -it.paidMinor }
            kind == TransactionKind.INCOME -> listOf(accountId to amountMinor)
            else -> listOf(accountId to -amountMinor)
        }
        val splits = if (parts.isEmpty()) listOfNotNull(split) else parts.mapNotNull { it.split }
        return paid + splits.flatMap { it.shares }.map { it.accountId to it.recordedMinor }
    }
}
