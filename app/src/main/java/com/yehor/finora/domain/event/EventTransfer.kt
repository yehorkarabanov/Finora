package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Money

/**
 * A transfer that belongs to an event: a person paid me back, I paid them, or a debt moved from one person to another.
 * [from] and [to] are the people whose debts it is between; null is any account of mine.
 */
data class EventTransfer(
    val operationId: Long,
    val from: EventPerson?,
    val to: EventPerson?,
    /** What it took from [from]'s debt, in the currency of that debt. */
    val sent: Money,
    /** What it put on [to]'s. */
    val received: Money,
    val occurredAt: Long,
    /** Written by the app because somebody settles through another, or to have fewer payments; it deletes it again itself. */
    val isMove: Boolean = false,
) {
    /** The app may take it back: it wrote it, and both debts can still be written to. One with an archived debt stays. */
    val canUndo: Boolean get() = isMove && listOfNotNull(from, to).all { it.canOwe }
}
