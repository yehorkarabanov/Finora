package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Money

/** Someone chosen or typed in a form. [id] is null while they are not in the event; [accountId] is their debt, if any. */
data class EventPersonDraft(val id: Long?, val name: String, val color: Long, val accountId: Long?)

/** Who shares a purchase, as a form says it. */
sealed interface SharedBy {
    /** Also those who join the event later. */
    data object Everybody : SharedBy

    /** These people in equal parts, null for me. */
    data class Only(val people: List<EventPersonDraft?>) : SharedBy

    /** Nothing was changed: exact shares stay what they are. */
    data object AsBefore : SharedBy
}

/** Someone else's purchase as a form saves it. */
data class TheirPurchaseDraft(
    val payer: EventPersonDraft,
    val total: Money,
    val occurredAt: Long,
    val note: String?,
    val categoryId: Long?,
    val sharedBy: SharedBy = SharedBy.AsBefore,
)

object EventRules {
    const val NAME_MAX = 60
}
