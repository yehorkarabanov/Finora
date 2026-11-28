package com.yehor.finora.domain.money

/**
 * The latest moment a currency was used. One entry per currency code.
 *
 * Per the suggestions spec §1, [lastUsed] is the latest ledger entry `occurred_at` of any account
 * in that currency. An account with no entries counts from its `created_at`. Callers collapse
 * multiple accounts in the same currency into one entry, keeping the latest timestamp.
 */
data class CurrencyUsage(val code: String, val lastUsed: Long)

/**
 * Orders currencies for pickers and picks the prefill for a new account.
 */
object RecentCurrencies {

    /**
     * Currencies for a picker, most recently used first. Ties on [CurrencyUsage.lastUsed] break
     * by code ascending. Codes not in [CurrencyRegistry] are dropped and duplicates removed.
     *
     * [nowUsedCode] is the current display currency. It counts as used "now" and is placed first.
     * It is used by the Settings picker only, where the display currency is always the newest.
     * When [usage] is empty, the [regionCode] currency is appended after [nowUsedCode], so that a
     * user with no history still sees their home currency. With history, the region is ignored.
     *
     * No limit is applied here. The sheet decides how many to show.
     */
    fun ordered(
        usage: List<CurrencyUsage>,
        regionCode: String?,
        nowUsedCode: String? = null,
    ): List<Currency> {
        val result = mutableListOf<Currency>()
        nowUsedCode?.let { CurrencyRegistry.findOrNull(it) }?.let { result += it }
        usage.sortedWith(NEWEST_FIRST)
            .mapNotNull { CurrencyRegistry.findOrNull(it.code) }
            .forEach { if (it !in result) result += it }
        if (usage.isEmpty()) {
            regionCode?.let { CurrencyRegistry.findOrNull(it) }
                ?.let { if (it !in result) result += it }
        }
        return result
    }

    /**
     * The currency a new account should start with: the newest used currency in
     * [CurrencyRegistry], else the [regionCode] currency, else null.
     */
    fun prefill(usage: List<CurrencyUsage>, regionCode: String?): Currency? =
        usage.sortedWith(NEWEST_FIRST).firstNotNullOfOrNull { CurrencyRegistry.findOrNull(it.code) }
            ?: regionCode?.let { CurrencyRegistry.findOrNull(it) }

    private val NEWEST_FIRST = compareByDescending<CurrencyUsage> { it.lastUsed }.thenBy { it.code }
}
