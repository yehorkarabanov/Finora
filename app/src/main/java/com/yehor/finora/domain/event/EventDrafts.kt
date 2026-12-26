package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Money

/** Someone chosen or typed in a form. [id] is null while they are not in the event; [accountId] is their debt, if any. */
data class EventPersonDraft(val id: Long?, val name: String, val color: Long, val accountId: Long?)

/** Someone else's purchase as a form saves it. */
data class TheirPurchaseDraft(
    val payer: EventPersonDraft,
    val total: Money,
    val occurredAt: Long,
    val note: String?,
    val categoryId: Long?,
)

object EventRules {
    const val NAME_MAX = 60
}
