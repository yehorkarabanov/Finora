package com.yehor.finora.domain.operation

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.rate.RateTable

/**
 * Per-currency multipliers that bring a minor-unit amount to the display currency's minor units, so
 * mixed-currency transactions can be ordered by amount. Order-only: these doubles are never shown;
 * the conversion rule stays [RateTable.directQuote]. A currency with no direct rate is left out.
 */
object SortFactors {

    /** Map keys are currency codes. */
    fun build(currencies: Set<Currency>, display: Currency, table: RateTable): Map<String, Double> {
        val factors = LinkedHashMap<String, Double>()
        for (c in currencies) {
            val factor = if (c == display) {
                1.0
            } else {
                table.directQuote(c, display)?.rate
                    ?.movePointRight(display.scale - c.scale)
                    ?.toDouble()
            }
            if (factor != null) factors[c.code] = factor
        }
        return factors
    }

    /** Factors matter only when sorting by amount across every currency, not within one account's currency. */
    fun needed(sort: TransactionSort, scopeCurrency: Currency?): Boolean =
        sort.isAmount && scopeCurrency == null
}
