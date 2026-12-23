package com.yehor.finora.ui.accounts

import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateConverter
import com.yehor.finora.domain.rate.RateTable

/** The active accounts of one type together, in the display currency; debts are one net number. */
data class TypeTotal(
    val type: AccountType,
    /** The part that could be converted; null when none could. */
    val total: Estimate?,
    /** Currencies missing from [total] (no direct rate, or a balance out of range). */
    val excluded: List<Currency>,
    /** Some account of the type is not at 0, even if they cancel out. */
    val hasBalance: Boolean,
    /** Whether the type counts in the total. */
    val counted: Boolean,
) {
    /** [total] when nothing is missing from it. A part must not be shown as if it were the whole. */
    val whole: Estimate? get() = total.takeIf { excluded.isEmpty() }
}

/** What the total valuation card on the Accounts tab shows. */
data class ValuationCardState(
    /** Null when nothing could be converted, or on overflow: the card says "Unavailable". */
    val total: Estimate?,
    /** Currencies left out of the total (no direct rate, or a balance out of range). */
    val excluded: List<Currency>,
    /** Oldest `fetched_at` among the rates used, shown when [outdated]. */
    val oldestFetchedAt: Long?,
    /** Every type that has an active account, for the "What counts" sheet. */
    val types: List<TypeTotal> = emptyList(),
    /** Accounts in the total and all of them; settled debts are in neither. */
    val countedAccounts: Int = 0,
    val allAccounts: Int = 0,
    /** The choice of types is only for now ("Show now"). */
    val temporary: Boolean = false,
) {
    val outdated: Boolean get() = total?.basis?.hasOutdatedRate == true
    val estimated: Boolean get() = total?.basis?.usesConversion == true

    /** Types named under the total, so their money doesn't seem to vanish. */
    val leftOut: List<TypeTotal> get() = types.filter { !it.counted && it.hasBalance }
}

object ValuationCardLogic {

    /** Only active accounts of the [counted] types are in the total (PRD 11.5). Null when there is no active account. */
    fun build(
        active: List<AccountWithBalance>,
        display: Currency,
        table: RateTable,
        now: Long,
        counted: Set<AccountType>,
        temporary: Boolean = false,
    ): ValuationCardState? {
        if (active.isEmpty()) return null
        val converter = RateConverter(table, now)
        val sum = sum(active.filter { it.account.type in counted }, display, converter)
        val shown = active.filterNot { it.settled }
        val byType = active.groupBy { it.account.type }
        return ValuationCardState(
            total = sum.total,
            excluded = sum.excluded,
            oldestFetchedAt = sum.oldestFetchedAt,
            types = byType.toSortedMap().map { (type, accounts) ->
                val typeSum = sum(accounts, display, converter)
                TypeTotal(
                    type = type,
                    total = typeSum.total,
                    excluded = typeSum.excluded,
                    hasBalance = accounts.any { (it.balance as? Balance.Value)?.money?.amountMinor != 0L },
                    counted = type in counted,
                )
            },
            countedAccounts = shown.count { it.account.type in counted },
            allAccounts = shown.size,
            temporary = temporary,
        )
    }

    private class Sum(val total: Estimate?, val excluded: List<Currency>, val oldestFetchedAt: Long?)

    private fun sum(accounts: List<AccountWithBalance>, display: Currency, converter: RateConverter): Sum {
        val amounts = mutableListOf<Money>()
        val overflowCurrencies = mutableSetOf<Currency>()
        accounts.forEach { item ->
            when (val balance = item.balance) {
                // A debt at 0 (settled, mostly) adds nothing, so a missing rate for it must not make the sum partial.
                is Balance.Value -> if (item.account.type != AccountType.DEBT || balance.money.amountMinor != 0L) amounts += balance.money
                Balance.Overflow -> overflowCurrencies += item.account.currency
            }
        }
        val valuation = converter.value(amounts, display)
        return Sum(valuation.total, (valuation.excluded + overflowCurrencies).sortedBy { it.code }, valuation.oldestFetchedAt)
    }
}
