package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import java.math.BigDecimal
import java.math.RoundingMode

/** The one place where shares are worked out: a share that was set stays set, the rest is divided equally. */
object SplitCalculator {

    fun resolve(draft: SplitDraft, total: Money, currencyOf: (Long) -> Currency, rates: RateTable): ResolvedSplit {
        // Slot 0 is me, the people follow in list order.
        val rules = listOf(draft.me) + draft.people.map { it.rule }
        val amounts = LongArray(rules.size)
        var set = BigDecimal.ZERO
        rules.forEachIndexed { i, rule ->
            // Bounded, so that a typed quadrillion is an excess and not an overflow.
            amounts[i] = (rule?.twelfthsOf(total) ?: BigDecimal.ZERO).divideToIntegralValue(TWELVE).min(LIMIT).toLong()
            set += amounts[i].toBigDecimal()
        }
        val rest = total.amountMinor.toBigDecimal() - set
        var myRule = draft.me
        if (rest.signum() >= 0) {
            var left = rest.toLong()
            val equal = rules.indices.filter { rules[it] == ShareRule.Equal }
            if (equal.isNotEmpty()) {
                equal.forEach { amounts[it] = left / equal.size }
                left %= equal.size
            } else if (rules.sumOf { it?.twelfthsOf(total) ?: BigDecimal.ZERO } < total.amountMinor.toBigDecimal() * TWELVE) {
                // Assigned to nobody, so it is mine.
                myRule = ShareRule.Equal
                amounts[0] += left
                left = 0
            }
            // Minor units lost to rounding: mine, or the first person's. Never added to a typed amount.
            if (left > 0) amounts[rules.indices.first { rules[it] != null && rules[it] !is ShareRule.Exact }] += left
        }
        return ResolvedSplit(
            total = total,
            myRule = myRule,
            mine = Money(amounts[0], total.currency),
            mineStale = myRule.isStale(total),
            people = draft.people.mapIndexed { i, person ->
                resolveShare(person, Money(amounts[i + 1], total.currency), total, currencyOf(person.accountId), rates)
            },
            excess = if (rest.signum() < 0) Money(rest.negate().min(LIMIT).toLong(), total.currency) else null,
        )
    }

    /** [share] in the currency [to], at the [saved] rate when it is for this pair, else at the latest one; null when it can't be worked out. */
    fun convert(share: Money, to: Currency, saved: Recorded.AtRate?, rates: RateTable): Pair<Money, Recorded.AtRate>? {
        val rate = saved?.takeIf { it.from == share.currency }
            ?: rates.directQuote(share.currency, to)?.let { Recorded.AtRate(share.currency, it.rate, it.quoteDate) }
            ?: return null
        val minor = (share.amountMinor.toBigDecimal() * rate.rate)
            .movePointRight(to.scale - share.currency.scale)
            .setScale(0, RoundingMode.HALF_UP)
        if (minor.signum() <= 0 || minor > LIMIT) return null
        return Money(minor.toLong(), to) to rate
    }

    private fun resolveShare(person: SplitPerson, share: Money, total: Money, currency: Currency, rates: RateTable): ResolvedShare {
        // Typed for a debt that had another currency then: it says nothing about this one.
        val typed = (person.recorded as? Recorded.Typed)?.takeIf { it.money.currency == currency }
        var recorded: Money? = share
        var rate: Recorded.AtRate? = null
        if (currency != share.currency) {
            if (typed != null) {
                recorded = typed.money.takeIf { it.amountMinor > 0 }
            } else {
                val converted = convert(share, currency, person.recorded as? Recorded.AtRate, rates)
                recorded = converted?.first
                rate = converted?.second
            }
        }
        return ResolvedShare(
            accountId = person.accountId,
            rule = person.rule,
            share = share,
            recorded = recorded,
            rate = rate,
            shareStale = person.rule.isStale(total),
            recordedStale = typed != null && currency != share.currency && typed.share != share,
        )
    }

    private fun ShareRule?.isStale(total: Money) = this is ShareRule.Exact && this.total != total

    /**
     * The unrounded part of [total] in twelfths of a minor unit, so that halves, thirds and quarters are exact and three
     * thirds are told apart from a real rest. An equal share has no part of its own.
     */
    private fun ShareRule.twelfthsOf(total: Money): BigDecimal {
        val minor = total.amountMinor.toBigDecimal()
        return when (this) {
            ShareRule.Equal -> BigDecimal.ZERO
            is ShareRule.Fraction -> minor * (TWELVE_PARTS / parts).toBigDecimal()
            is ShareRule.Percent -> minor * value.movePointLeft(2) * TWELVE
            // Decimals the bill's currency doesn't have are no share: what they leave is a rest, not rounding.
            is ShareRule.Exact -> amount.movePointRight(total.currency.scale).setScale(0, RoundingMode.DOWN) * TWELVE
        }
    }

    private const val TWELVE_PARTS = 12
    private val TWELVE = TWELVE_PARTS.toBigDecimal()
    private val LIMIT = Long.MAX_VALUE.toBigDecimal()
}
