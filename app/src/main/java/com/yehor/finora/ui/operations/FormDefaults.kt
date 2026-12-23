package com.yehor.finora.ui.operations

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.account.AccountType

/**
 * The currency a new editor form starts in: the account's currency, else the display currency,
 * else the first registry currency (only while the settings flow has not emitted yet).
 */
fun formCurrency(accountCurrency: Currency?, displayCurrency: Currency?): Currency =
    accountCurrency ?: displayCurrency ?: CurrencyRegistry.all.first()

/**
 * The account a new transaction defaults to: [latestUsed] when known, else the id of the only
 * active account, else null. Archived accounts and debts never count toward the single-account fallback.
 */
fun defaultNewAccountId(latestUsed: Long?, accounts: List<Account>): Long? {
    if (latestUsed != null) return latestUsed
    val active = accounts.filter { it.status == AccountStatus.ACTIVE && it.type != AccountType.DEBT }
    return active.singleOrNull()?.id
}
