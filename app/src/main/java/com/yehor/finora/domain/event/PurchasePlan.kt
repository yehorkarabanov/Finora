package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.atLatestRate

/**
 * Who shares a purchase that isn't split yet, as somebody chose it; [draft] is null when it is its payer's alone. A
 * purchase without a plan is everybody's, also of those who join the event later.
 */
data class PurchasePlan(val draft: SplitDraft?)

/** How the purchase would be split now: as planned, or equally among all [people]. */
fun EventPurchase.draft(people: List<EventPerson>): SplitDraft? = plan.let { if (it == null) equalSplit(this, people) else it.draft }

/** Somebody who may have a part in a purchase, null for me; [share] is null while they have none. */
data class PartyShare(val person: EventPerson?, val share: Money?) {
    val takesPart: Boolean get() = share != null
}

/** Me and [people], with what each gets of this purchase when it is shared as [draft] says. */
fun EventPurchase.parties(people: List<EventPerson>, draft: SplitDraft? = draft(people)): List<PartyShare> {
    val split = draft?.let { SplitCalculator.resolve(it.among(this, people), total, { total.currency }, RateTable.EMPTY) }
    return (listOf(null) + people).map { person ->
        PartyShare(
            person,
            share = when {
                person?.id != payer?.id -> split?.people?.find { it.accountId == partyOf(person) }?.share
                split == null -> total
                else -> split.mine.takeIf { split.myRule != null }
            },
        )
    }
}

/** Everybody with an equal part: said in words, not name by name. */
fun List<PartyShare>.isEverybody(): Boolean = all { it.takesPart }

/** Everybody who takes part gets the same: a tap can add or remove somebody without losing a share that was set. */
fun SplitDraft?.isSimple(): Boolean = this == null || (listOfNotNull(me) + people.map { it.rule }).all { it == ShareRule.Equal } && people.all { it.recorded == null }

/**
 * The plan after a tap on [person] (null is me) in a [isSimple] split: in with an equal part, or out. The last one to leave hands the purchase
 * back to its payer. Null when it comes to everybody equally again.
 */
fun EventPurchase.toggled(person: EventPerson?, people: List<EventPerson>, draft: SplitDraft? = draft(people)): PurchasePlan? {
    val now = draft?.among(this, people)
    val next = when {
        person?.id == payer?.id -> when {
            // Nobody but the payer has a part: somebody has to.
            now == null -> null
            now.me == null -> now.copy(me = ShareRule.Equal)
            else -> now.copy(me = null)
        }
        else -> {
            val id = partyOf(person)
            when {
                now == null -> SplitDraft(ShareRule.Equal, listOf(SplitPerson(id)))
                now.people.any { it.accountId == id } -> now.copy(people = now.people.filter { it.accountId != id })
                else -> now.copy(people = now.people + SplitPerson(id))
            }.takeIf { it.people.isNotEmpty() }
        }
    }
    return next.asPlan(this, people)
}

/** Equal parts for the [parties] of a purchase that [payer] paid for; null when it is the payer's alone. */
fun equalAmong(payer: Long, parties: Collection<Long>): SplitDraft? = (parties - payer).takeIf { it.isNotEmpty() }?.let { others ->
    SplitDraft(ShareRule.Equal.takeIf { payer in parties }, others.map { SplitPerson(it) })
}

/** This split as a plan of [purchase]: null when it is just everybody equally. */
fun SplitDraft?.asPlan(purchase: EventPurchase, people: List<EventPerson>): PurchasePlan? {
    val everybody = equalSplit(purchase, people)
    val same = this != null && me == everybody.me && this.people.toSet() == everybody.people.toSet()
    return if (same) null else PurchasePlan(this)
}

/** Without those who left the event since. */
private fun SplitDraft.among(purchase: EventPurchase, people: List<EventPerson>): SplitDraft {
    val known = people.map { EventParty.idOf(it) }.toSet() + setOfNotNull(EventParty.ME.takeIf { purchase.payer != null })
    return copy(people = this.people.filter { it.accountId in known })
}

private fun partyOf(person: EventPerson?): Long = if (person == null) EventParty.ME else EventParty.idOf(person)

/** How a split purchase was split, for the plan it goes back to; null when it was its payer's alone. */
fun EventPurchase.savedDraft(people: List<EventPerson>): SplitDraft? = when (this) {
    is TheirPurchase -> toDraft()
    is MyPurchase -> expense.split?.toDraft()?.let { draft ->
        val parties = people.mapNotNull { person -> person.account?.let { it.id to EventParty.idOf(person) } }.toMap()
        draft.copy(people = draft.people.mapNotNull { share -> parties[share.accountId]?.let { share.copy(accountId = it) } })
    }
}?.let { draft -> draft.copy(people = draft.people.map { it.atLatestRate() }).takeIf { it.people.isNotEmpty() } }
