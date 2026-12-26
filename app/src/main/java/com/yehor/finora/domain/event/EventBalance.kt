package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** What [person] (null is me) paid for the split purchases, and what of them they had. */
data class EventBalance(val person: EventPerson?, val currency: Currency, val paid: Money, val had: Money) {
    /** Positive for what they are to get, negative for what they are to pay. */
    val difference: Money get() = paid - had
}

/**
 * Everybody's part in what is split so far, me first; a line per currency. It is about the purchases alone, so it explains
 * who owes whom and doesn't change when the money comes back.
 */
fun Event.balances(): List<EventBalance> {
    data class Key(val person: Long, val currency: Currency)

    val paid = LinkedHashMap<Key, Money>()
    val had = LinkedHashMap<Key, Money>()
    val seen = LinkedHashMap<Long, EventPerson?>(mapOf(0L to null) + people.associateBy { it.id })
    fun HashMap<Key, Money>.add(person: EventPerson?, amount: Money) {
        seen.putIfAbsent(person?.id ?: 0, person)
        val key = Key(person?.id ?: 0, amount.currency)
        this[key] = this[key]?.plus(amount) ?: amount
    }
    purchases.filter { it.isSplit }.forEach { purchase ->
        paid.add(purchase.payer, purchase.total)
        when (purchase) {
            is MyPurchase -> {
                had.add(null, purchase.expense.split?.mine ?: purchase.total)
                purchase.expense.split?.shares.orEmpty().forEach { share ->
                    had.add(people.find { it.account?.id == share.account.id } ?: EventPerson.outside(share.account), share.share)
                }
            }
            is TheirPurchase -> purchase.split?.let { split ->
                had.add(null, split.mine)
                split.shares.forEach { had.add(it.person, it.share) }
            }
        }
    }
    return seen.values.flatMap { person ->
        (paid.keys + had.keys).filter { it.person == (person?.id ?: 0) }.map { it.currency }.distinct().map { currency ->
            val key = Key(person?.id ?: 0, currency)
            EventBalance(person, currency, paid[key] ?: Money.zero(currency), had[key] ?: Money.zero(currency))
        }
    }.filter { it.paid.amountMinor != 0L || it.had.amountMinor != 0L }
}
