package com.yehor.finora.domain.event

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson

/** Someone of an event besides me; where a person may also be me, null stands for me. */
data class EventPerson(
    val id: Long,
    /** The debt's name once there is one, so renaming the debt renames them here too. */
    val name: String,
    val color: Long?,
    /** Their debt; null until a split gives them one. */
    val account: Account?,
) {
    /** Whether a split can write to their debt, or create one. */
    val canOwe: Boolean
        get() = account == null || (account.type == AccountType.DEBT && account.status == AccountStatus.ACTIVE)

    companion object {
        /** Someone who has a share in an expense of the event without being in the event itself. */
        fun outside(account: Account) = EventPerson(-account.id, account.name, account.color, account)
    }
}

/** One purchase of an event. */
sealed interface EventPurchase {
    val id: Long
    val total: Money
    val occurredAt: Long
    val note: String?
    val category: Category?

    /** Null is me. */
    val payer: EventPerson?

    /** My part; null while the purchase is not split. */
    val myShare: Money?
    val isSplit: Boolean get() = myShare != null
}

/** My own [expense]: it left my account at once and holds its split itself. */
data class MyPurchase(
    override val id: Long,
    val expense: TransactionItem,
    /** Nobody shares it, and it is not waiting for a split either. */
    val onlyMine: Boolean,
) : EventPurchase {
    override val total: Money get() = -expense.payer.money
    override val occurredAt: Long get() = expense.occurredAt
    override val note: String? get() = expense.description?.takeIf { it.isNotBlank() }
    override val category: Category? get() = expense.category
    override val payer: EventPerson? get() = null
    override val myShare: Money? get() = expense.split?.mine ?: total.takeIf { onlyMine }
}

/** Someone else's purchase: a draft that touches no account, except for [expense], my share of it once it is split. */
data class TheirPurchase(
    override val id: Long,
    override val payer: EventPerson,
    override val total: Money,
    override val occurredAt: Long,
    override val note: String?,
    override val category: Category?,
    /** How it was split; also kept after [expense] was deleted, but then it doesn't count. */
    val split: PurchaseSplit?,
    val expense: TransactionItem?,
) : EventPurchase {
    override val myShare: Money?
        get() {
            val mine = split?.mine ?: return null
            if (mine.amountMinor == 0L) return mine
            // The expense may have been changed on its own since; it is what I really spent.
            val spent = -(expense?.payer?.money ?: return null)
            return if (spent.currency == mine.currency) spent else mine
        }

    /** Where my share was paid from instead of the payer's debt: I settled it at once by changing the expense's account. */
    val paidFrom: Account? get() = expense?.payer?.account?.takeIf { it.id != payer.account?.id }

    /**
     * How it was split, for splitting it again: the payer comes first, as I do in my own expense (see [EventParty]).
     * What my expense took from a debt in another currency stays what it was while my share does.
     */
    fun toDraft(): SplitDraft? {
        val split = split ?: return null
        val spent = expense?.payer?.money?.let { -it }?.takeIf { it.currency != split.mine.currency && split.mine.amountMinor > 0 }
        val recorded = spent?.let {
            val atRate = split.myRate?.takeIf { rate -> SplitCalculator.convert(split.mine, spent.currency, rate, RateTable.EMPTY)?.first == spent }
            atRate ?: Recorded.Typed(spent, split.mine)
        }
        val others = listOfNotNull(split.myRule?.let { SplitPerson(EventParty.ME, it, recorded) }) +
            split.shares.filter { it.person.id != payer.id }.map { SplitPerson(EventParty.idOf(it.person), it.rule) }
        return if (others.isEmpty()) null else SplitDraft(split.shares.find { it.person.id == payer.id }?.rule, others)
    }
}

/** A share of someone else's purchase, in its currency. */
data class PersonShare(val person: EventPerson, val share: Money, val rule: ShareRule)

/** How someone else's purchase was shared; [shares] are the others', the payer's own included. */
data class PurchaseSplit(
    val mine: Money,
    val myRule: ShareRule?,
    val shares: List<PersonShare>,
    /** Set when my expense was converted to the payer's debt. */
    val myRate: Recorded.AtRate? = null,
)

enum class EventState { EMPTY, NOT_SPLIT, PARTLY_SPLIT, SPLIT }

data class Event(
    val id: Long,
    val name: String,
    val code: String,
    val createdAt: Long,
    val people: List<EventPerson>,
    /** Newest first. */
    val purchases: List<EventPurchase>,
) {
    val unsplit: List<EventPurchase> get() = purchases.filter { !it.isSplit }

    val state: EventState
        get() = when (unsplit.size) {
            0 -> if (purchases.isEmpty()) EventState.EMPTY else EventState.SPLIT
            purchases.size -> EventState.NOT_SPLIT
            else -> EventState.PARTLY_SPLIT
        }

    /** Something is still to be done: it stays in sight. */
    val isOpen: Boolean get() = state != EventState.SPLIT

    /** What was spent together, per currency, the largest number of purchases first. */
    val totals: List<Money> get() = purchases.map { it.total }.sumByCurrency()

    /** People who can't be removed: they paid for something or have a share in a split purchase. */
    val busyPeople: Set<Long>
        get() = purchases.flatMap { purchase ->
            when (purchase) {
                is MyPurchase -> purchase.expense.split?.shares.orEmpty().mapNotNull { share -> people.find { it.account?.id == share.account.id }?.id }
                is TheirPurchase -> listOf(purchase.payer.id) + purchase.split?.shares.orEmpty().filter { purchase.isSplit }.map { it.person.id }
            }
        }.toSet()

    /** Who owes whom after everything that is split so far, the oldest purchase first. Repayments are not a part of it. */
    fun owed(): List<Owed> = purchases.asReversed().filter { it.isSplit }.flatMap { purchase ->
        when (purchase) {
            is MyPurchase -> purchase.expense.split?.shares.orEmpty().map { share ->
                Owed(people.find { it.account?.id == share.account.id } ?: EventPerson.outside(share.account), null, share.recorded)
            }
            is TheirPurchase -> {
                val mine = purchase.expense?.payer?.takeIf { it.account.id == purchase.payer.account?.id }
                listOfNotNull(mine?.let { Owed(null, purchase.payer, -it.money) }) +
                    purchase.split?.shares.orEmpty()
                        .filter { it.person.id != purchase.payer.id }
                        .map { Owed(it.person, purchase.payer, it.share) }
            }
        }
    }.netted()
}

/** A sum per currency; the currency used most often comes first. */
fun List<Money>.sumByCurrency(): List<Money> =
    groupBy { it.currency }.entries.sortedByDescending { it.value.size }.map { (_, amounts) -> amounts.reduce(Money::plus) }
