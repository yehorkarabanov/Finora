package com.yehor.finora.domain.account

import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

data class Account(
    val id: Long,
    val name: String,
    val currency: Currency,
    val type: AccountType,
    val icon: String?,
    val color: Long?,
    val description: String?,
    val status: AccountStatus,
    val createdAt: Long,
)

sealed interface Balance {
    data class Value(val money: Money) : Balance
    data object Overflow : Balance
}

/** [hasEntries]: the account has at least one ledger entry, its opening balance included. */
data class AccountWithBalance(val account: Account, val balance: Balance, val hasEntries: Boolean = false) {
    /** A debt back at exactly 0. One without entries is not settled, so a debt created by hand doesn't vanish at once. */
    val settled: Boolean
        get() = account.type == AccountType.DEBT && hasEntries && (balance as? Balance.Value)?.money?.amountMinor == 0L
}

/** How often a debt was used: operations of the last 30 days, all of them, and the latest one. */
data class AccountUsage(val recentCount: Int, val totalCount: Int, val lastUsedAt: Long)

data class OpeningBalance(val operationId: Long, val money: Money, val occurredAt: Long)

/** Account, balance and the data the form needs to bound the opening date. */
data class AccountDetail(
    val account: Account,
    val balance: Balance,
    val openingBalance: OpeningBalance?,
    val earliestOtherEntryAt: Long?,
)

/** An account offered by a picker. [isArchivedOriginal] is true only for the edited operation's own archived account. */
data class PickableAccount(val account: Account, val isArchivedOriginal: Boolean)

/** The current balance per account id; absent when it overflows. */
fun List<AccountWithBalance>.balances(): Map<Long, Money> =
    mapNotNull { row -> (row.balance as? Balance.Value)?.let { row.account.id to it.money } }.toMap()
