package com.yehor.finora.domain.payment

import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft

/**
 * Who pays a bill, as it is being edited. In [parts] `me` is the rule of the main account [mainId], whose currency the bill
 * has, and `people` are the other accounts; the amounts follow from the bill as those of a shared one do.
 */
data class PaymentDraft(val mainId: Long, val parts: SplitDraft) {

    /** False when one account pays everything: then it is an ordinary expense. */
    val isSeveral: Boolean get() = parts.people.isNotEmpty()

    /** [parts] when there are several accounts, null when the main one pays alone. */
    val others: SplitDraft? get() = parts.takeIf { isSeveral }

    /** The next account takes the place of a main one that was unticked. */
    fun normalized(): PaymentDraft {
        if (parts.me != null) return this
        val next = parts.people.firstOrNull() ?: return copy(parts = SplitDraft(ShareRule.Equal, emptyList()))
        return PaymentDraft(next.accountId, SplitDraft(next.rule, parts.people.drop(1)))
    }
}
