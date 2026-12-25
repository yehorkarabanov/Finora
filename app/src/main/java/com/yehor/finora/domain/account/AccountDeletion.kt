package com.yehor.finora.domain.account

import com.yehor.finora.domain.money.Money

/** A change of [account]'s balance. */
data class BalanceChange(val account: Account, val money: Money)

/** What deleting an account does to everything else. Its opening balance is not mentioned. */
data class AccountDeletion(
    /** Expenses that stay, because the account only has a share in them; the shares become mine. */
    val keptExpenses: Int = 0,
    /** Those shares, one sum per currency of the expenses. */
    val sharesToMe: List<Money> = emptyList(),
    val deletedTransfers: Int = 0,
    /** Incomes and expenses of the account itself. */
    val deletedOther: Int = 0,
    /** How many of [deletedOther] and [deletedParts] were shared with other people. */
    val deletedSplits: Int = 0,
    /** On the other accounts; those that keep their balance are left out. */
    val balanceChanges: List<BalanceChange> = emptyList(),
    /** Its parts of expenses that several accounts paid: they go, and the other accounts' parts stay. Not in [deletedOther]. */
    val deletedParts: Int = 0,
) {
    val deletedTransactions: Int get() = deletedTransfers + deletedOther
}
