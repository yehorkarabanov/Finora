package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ResolvedSplit

/**
 * What is left of [balance] on [accountId] (null for the main account) once it has paid its part, in its own currency.
 * Null when nothing is taken from it, or when the balance or the amount is not known.
 */
fun ResolvedSplit.leaves(accountId: Long?, balance: Money?): Money? {
    val taken = if (accountId == null) mine else sharing.find { it.accountId == accountId }?.recorded
    if (balance == null || taken == null || taken.amountMinor == 0L) return null
    return runCatching { balance - taken }.getOrNull()
}
