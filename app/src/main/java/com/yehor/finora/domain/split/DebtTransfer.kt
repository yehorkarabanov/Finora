package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Somebody paid for me and for others, and I settle all of it with them: what I owe is my own part and, on top of it, the
 * parts of the others, who owe them to me. Nothing is divided here: every part is an amount of its own, and the total
 * follows. What is saved is a shared expense like any other.
 */
object DebtTransfer {
    /** A part of this [amount]. It is its own whole, so it is never meant for another total. */
    fun part(amount: Money): ShareRule.Exact = ShareRule.exact(amount, amount)

    /** [mine] with everybody's part on top of it; null when that is too much to count. */
    fun resolve(mine: Money, people: List<SplitPerson>, currencyOf: (Long) -> Currency, rates: RateTable): ResolvedSplit? {
        val scale = mine.currency.scale
        // The digits stay when a debt in another currency pays; what that currency can't hold is cut off, as in any share.
        val parts = people.map { it.rule.amount().movePointRight(scale).setScale(0, RoundingMode.DOWN) }
        val sum = parts.fold(mine.amountMinor.toBigDecimal(), BigDecimal::add)
        if (sum > LIMIT) return null
        val total = Money(sum.toLong(), mine.currency)
        val draft = SplitDraft(
            me = ShareRule.Equal.takeIf { mine.amountMinor > 0 || people.isEmpty() },
            people = people.map { it.copy(rule = ShareRule.exact(it.rule.amount().toPlainString(), total)) },
        )
        return SplitCalculator.resolve(draft, total, currencyOf, rates)
    }

    private fun ShareRule.amount(): BigDecimal = (this as? ShareRule.Exact)?.amount ?: BigDecimal.ZERO

    private val LIMIT = Long.MAX_VALUE.toBigDecimal()
}

/** [draft] with the amounts it comes to here as parts of a [DebtTransfer]. */
fun ResolvedSplit.toParts(draft: SplitDraft): SplitDraft = draft.withParts(people.associate { it.accountId to it.share })

/** The same for a saved split. */
fun ExpenseSplit.toParts(draft: SplitDraft): SplitDraft = draft.withParts(shares.associate { it.account.id to it.share })

/** Whoever has no amount there is left out. */
private fun SplitDraft.withParts(amounts: Map<Long, Money>) =
    SplitDraft(ShareRule.Equal, people.mapNotNull { person -> amounts[person.accountId]?.let { person.copy(rule = DebtTransfer.part(it)) } })
