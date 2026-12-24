package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft

/**
 * Who pays a bill, as it is being edited. In [parts] `me` is the rule of the main account [mainId], whose currency the bill
 * has, and `people` are the other accounts; the amounts follow from the bill as those of a shared one do.
 */
data class PaymentDraft(
    val mainId: Long,
    val parts: SplitDraft,
    /** The whole bill when it changed with the main account: one in another currency pays everything in its own. */
    val amount: Money? = null,
) {

    /** False when one account pays everything: then it is an ordinary expense. */
    val isSeveral: Boolean get() = parts.people.isNotEmpty()

    /** [parts] when there are several accounts, null when the main one pays alone. */
    val others: SplitDraft? get() = parts.takeIf { isSeveral }

    /**
     * The next of the accounts [inBillCurrency] takes the place of a main one that was unticked, so that the bill stays
     * what it is. Null when none of them has a part.
     */
    fun normalized(inBillCurrency: Set<Long>): PaymentDraft? {
        if (parts.me != null) return this
        if (!isSeveral) return copy(parts = SplitDraft(ShareRule.Equal, emptyList()))
        val next = parts.people.firstOrNull { it.accountId in inBillCurrency } ?: return null
        return PaymentDraft(next.accountId, SplitDraft(next.rule, parts.people - next))
    }
}
