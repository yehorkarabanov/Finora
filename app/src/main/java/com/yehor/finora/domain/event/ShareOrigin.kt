package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import java.math.BigDecimal
import java.math.MathContext

/** How a [share] of a purchase of [total] came to its amount. */
data class ShareOrigin(
    val total: Money,
    /** In the currency of the purchase. */
    val share: Money,
    val rule: ShareRule,
    /** What was divided equally, the [total] or what the set shares left of it, and into how many parts. */
    val equalOf: Money,
    val equalParts: Int,
    /** The rate the share was put on a debt in another currency at; null when that amount was typed. */
    val rate: Recorded.AtRate? = null,
)

/** The shares of one purchase as they were set, the payer's own included: enough to say how each was worked out. */
internal class ShareOrigins(private val total: Money, private val parts: List<Pair<Money, ShareRule>>) {
    private val equal = parts.filter { it.second == ShareRule.Equal }

    /** Null when the amounts are in several currencies and can't be compared. */
    fun of(share: Money, rule: ShareRule, recorded: Money = share, rate: Recorded.AtRate? = null): ShareOrigin? {
        if ((parts.map { it.first } + share).any { it.currency != total.currency }) return null
        val equalOf = equal.fold(Money.zero(total.currency)) { sum, (part, _) -> sum + part }
        return ShareOrigin(
            total = total,
            share = share,
            // A saved share may have lost the rule it was made with: then it is an amount and nothing more.
            rule = rule.takeIf { it.gives(share, equalOf) } ?: ShareRule.exact(share, total),
            equalOf = equalOf,
            equalParts = equal.size,
            rate = rate?.takeIf { SplitCalculator.convert(share, recorded.currency, it, RateTable.EMPTY)?.first == recorded },
        )
    }

    /** Up to the minor units that rounding leaves over, at most one for each part. */
    private fun ShareRule.gives(share: Money, equalOf: Money): Boolean {
        val whole = total.amountMinor.toBigDecimal()
        val expected = when (this) {
            ShareRule.Equal -> if (equal.isEmpty()) return false else equalOf.amountMinor.toBigDecimal().divide(equal.size.toBigDecimal(), MathContext.DECIMAL64)
            is ShareRule.Fraction -> whole.divide(parts.toBigDecimal(), MathContext.DECIMAL64)
            is ShareRule.Percent -> whole * value.movePointLeft(2)
            is ShareRule.Exact -> return true
        }
        return (share.amountMinor.toBigDecimal() - expected).abs() <= BigDecimal(this@ShareOrigins.parts.size)
    }
}

internal fun ResolvedSplit.origins() = ShareOrigins(total, listOfNotNull(myRule?.let { mine to it }) + people.map { it.share to it.rule })

internal fun ExpenseSplit.origins() = ShareOrigins(total, listOfNotNull(myRule?.let { mine to it }) + shares.map { it.share to it.rule })

internal fun PurchaseSplit.origins(total: Money) = ShareOrigins(total, listOfNotNull(myRule?.let { mine to it }) + shares.map { it.share to it.rule })
