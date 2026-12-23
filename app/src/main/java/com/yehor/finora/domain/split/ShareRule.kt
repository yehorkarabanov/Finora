package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Money
import java.math.BigDecimal

/** How a share of a bill was set. Decimals carry no trailing zeros, so 80 and 80.00 are the same rule. */
sealed interface ShareRule {
    /** An equal part of what the set shares leave. */
    data object Equal : ShareRule

    /** One of [parts] equal parts of the whole bill. */
    data class Fraction(val parts: Int) : ShareRule

    /** [value] percent of the whole bill. */
    data class Percent(val value: BigDecimal) : ShareRule

    /** An [amount] typed in major units for a bill of [total]; it stays when the bill changes. */
    data class Exact(val amount: BigDecimal, val total: Money) : ShareRule

    companion object {
        fun percent(text: String) = Percent(text.toBigDecimal().stripTrailingZeros())
        fun exact(text: String, total: Money) = Exact(text.toBigDecimal().stripTrailingZeros(), total)
        fun exact(share: Money, total: Money) = exact(share.toPlainString(), total)
    }
}

private const val EQUAL = "EQUAL"
private const val EXACT = "EXACT"
private val PERCENT = Regex("""\d{1,9}(\.\d{1,4})?%""")

/** The text kept in the database; the amount of an exact share is the saved share itself. */
fun ShareRule.store(): String = when (this) {
    ShareRule.Equal -> EQUAL
    is ShareRule.Fraction -> "1/$parts"
    is ShareRule.Percent -> value.toPlainString() + "%"
    is ShareRule.Exact -> EXACT
}

/** The rule [stored] stands for. Text this version does not know means the saved [share] itself. */
fun shareRuleOf(stored: String, share: Money, total: Money): ShareRule = when {
    stored == EQUAL -> ShareRule.Equal
    stored == "1/2" -> ShareRule.Fraction(2)
    stored == "1/3" -> ShareRule.Fraction(3)
    stored == "1/4" -> ShareRule.Fraction(4)
    PERCENT.matches(stored) -> ShareRule.percent(stored.dropLast(1))
    else -> ShareRule.exact(share, total)
}
