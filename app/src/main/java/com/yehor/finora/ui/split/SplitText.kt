package com.yehor.finora.ui.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.math.BigDecimal
import java.time.LocalDate

// A split as plain text, to keep what was set and typed over a rotation and a restart of the app.

/** One line for the payer's rule, then one per person. */
internal fun SplitDraft.save(): String =
    (listOf(me?.save().orEmpty()) + people.map { "${it.accountId}\t${it.rule.save()}\t${it.recorded?.save().orEmpty()}" }).joinToString("\n")

internal fun splitDraftFrom(text: String): SplitDraft {
    val lines = text.split('\n')
    return SplitDraft(
        me = lines.first().ifEmpty { null }?.let(::ruleFrom),
        people = lines.drop(1).map { line ->
            val (id, rule, recorded) = line.split('\t')
            SplitPerson(id.toLong(), ruleFrom(rule), recorded.ifEmpty { null }?.let(::recordedFrom))
        },
    )
}

private fun Money.save() = "$amountMinor ${currency.code}"
private fun moneyFrom(minor: String, code: String) = Money(minor.toLong(), CurrencyRegistry.get(code))

internal fun ShareRule.save(): String = when (this) {
    ShareRule.Equal -> "EQUAL"
    is ShareRule.Fraction -> "PART $parts"
    is ShareRule.Percent -> "PERCENT ${value.toPlainString()}"
    is ShareRule.Exact -> "EXACT ${amount.toPlainString()} ${total.save()}"
}

internal fun ruleFrom(text: String): ShareRule {
    val parts = text.split(' ')
    return when (parts[0]) {
        "PART" -> ShareRule.Fraction(parts[1].toInt())
        "PERCENT" -> ShareRule.percent(parts[1])
        "EXACT" -> ShareRule.exact(parts[1], moneyFrom(parts[2], parts[3]))
        else -> ShareRule.Equal
    }
}

internal fun Recorded.save(): String = when (this) {
    is Recorded.AtRate -> "RATE ${from.code} ${rate.toPlainString()} $date"
    is Recorded.Typed -> "TYPED ${money.save()} ${share.save()}" + rate?.let { " " + it.save() }.orEmpty()
}

internal fun recordedFrom(text: String): Recorded {
    val parts = text.split(' ')
    fun rate(at: Int) = Recorded.AtRate(currency(parts[at]), BigDecimal(parts[at + 1]), LocalDate.parse(parts[at + 2]))
    return if (parts[0] == "RATE") {
        rate(1)
    } else {
        Recorded.Typed(moneyFrom(parts[1], parts[2]), moneyFrom(parts[3], parts[4]), if (parts.size > 5) rate(6) else null)
    }
}

private fun currency(code: String): Currency = CurrencyRegistry.get(code)
