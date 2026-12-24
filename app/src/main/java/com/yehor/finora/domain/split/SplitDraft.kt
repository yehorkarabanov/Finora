package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate

/** What goes into a debt whose currency is not the bill's. Without one the share is converted at the latest rate. */
sealed interface Recorded {
    /** Converted at a rate that was saved with the share: 1 [from] = [rate] of the debt's currency. */
    data class AtRate(val from: Currency, val rate: BigDecimal, val date: LocalDate) : Recorded

    /** [money] typed by hand for [share]; it stays when the share changes. [rate] is the saved one to go back to. */
    data class Typed(val money: Money, val share: Money, val rate: AtRate? = null) : Recorded
}

/** One person a bill is shared with, by the id of their debt. */
data class SplitPerson(val accountId: Long, val rule: ShareRule = ShareRule.Equal, val recorded: Recorded? = null)

/** For a copy of the bill: an amount that was converted is converted again at the latest rate, a typed one stays. */
internal fun SplitPerson.atLatestRate(): SplitPerson = if (recorded is Recorded.AtRate) copy(recorded = null) else this

/**
 * A bill shared with [people], as it is being edited: only how each share was set, the amounts follow from the total
 * (see [SplitCalculator]). [me] is null when I am not in the split.
 */
data class SplitDraft(val me: ShareRule?, val people: List<SplitPerson>)

data class ResolvedShare(
    val accountId: Long,
    val rule: ShareRule,
    /** In the bill's currency. */
    val share: Money,
    /** In the debt's currency; null when it has to be typed. */
    val recorded: Money?,
    /** The rate [recorded] was converted at. */
    val rate: Recorded.AtRate?,
    /** The typed share was meant for another total. */
    val shareStale: Boolean,
    /** The typed [recorded] was meant for another share. */
    val recordedStale: Boolean,
)

/** The amounts of a [SplitDraft] for one [total]. Mine and the shares add up to it, unless there is an [excess]. */
data class ResolvedSplit(
    val total: Money,
    /** Not always the draft's: what nobody else took is mine. */
    val myRule: ShareRule?,
    val mine: Money,
    val mineStale: Boolean,
    val people: List<ResolvedShare>,
    /** By how much the shares exceed the total. */
    val excess: Money?,
) {
    /** The people who get something; the others are not recorded. */
    val sharing: List<ResolvedShare> get() = people.filter { it.share.amountMinor > 0 }

    /** The first person whose amount in their own currency has to be typed. */
    val missingAmount: ResolvedShare? get() = sharing.firstOrNull { it.recorded == null }
}
