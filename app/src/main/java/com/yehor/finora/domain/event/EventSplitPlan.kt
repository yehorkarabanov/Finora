package com.yehor.finora.domain.event

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.SplitWrite
import com.yehor.finora.domain.split.toWrite

/**
 * The people of an event as the split sheet and [SplitCalculator] know them: by an account id. Most of them have no
 * account yet and I never have one, so everybody gets a stand-in whose id no real account or new debt can have.
 *
 * In someone else's purchase the payer takes the place "me" has in my own expense: the first row, what nobody took, and
 * the rounding. I am one of the people then, as [ME].
 */
object EventParty {
    private const val BASE = 1L shl 40

    /** Me in someone else's purchase. */
    const val ME = BASE

    /** Stored ids start at 1. */
    fun idOf(person: EventPerson): Long = idOf(person.id)

    fun idOf(personId: Long): Long = BASE + personId

    fun personId(partyId: Long): Long? = (partyId - BASE).takeIf { it > 0 }

    /** The account the split sheet shows for [person]; [currency] is what their share would be recorded in. */
    fun standIn(person: EventPerson, currency: Currency): Account = standIn(idOf(person), person.name, currency, person.color)

    fun standInForMe(name: String, currency: Currency): Account = standIn(ME, name, currency, null)

    private fun standIn(id: Long, name: String, currency: Currency, color: Long?) =
        Account(id, name, currency, AccountType.DEBT, DEBT_ICON, color, null, AccountStatus.ACTIVE, 0)
}

/** Everybody, me included, in equal parts. */
fun equalSplit(purchase: EventPurchase, people: List<EventPerson>): SplitDraft = SplitDraft(
    me = ShareRule.Equal,
    people = if (purchase.payer == null) {
        people.map { SplitPerson(EventParty.idOf(it)) }
    } else {
        listOf(SplitPerson(EventParty.ME)) + people.filter { it.id != purchase.payer?.id }.map { SplitPerson(EventParty.idOf(it)) }
    },
)

/** This split of someone else's purchase from my side: my share first, the [payer] among the others. */
fun ResolvedSplit.seenByMe(payer: EventPerson): ResolvedSplit {
    val me = people.find { it.accountId == EventParty.ME }
    val theirs = ResolvedShare(EventParty.idOf(payer), myRule ?: ShareRule.Equal, mine, mine, null, mineStale, recordedStale = false)
    return copy(
        myRule = me?.rule,
        mine = me?.share ?: Money.zero(total.currency),
        mineStale = me?.shareStale ?: false,
        people = listOf(theirs) + people.filter { it.accountId != EventParty.ME },
    )
}

/** What stops a purchase from being split. */
sealed interface PlanProblem {
    /** The shares are more than the purchase. */
    data class TooMuch(val excess: Money) : PlanProblem

    /** There is no rate for the debt's currency, so the amount has to be typed; [person] is null for my own share. */
    data class AmountMissing(val person: EventPerson?) : PlanProblem

    /** My share of someone else's purchase becomes an expense, and that needs a category. */
    data object CategoryMissing : PlanProblem

    /** Their debt is archived or no longer a debt. */
    data class DebtUnusable(val person: EventPerson) : PlanProblem

    /** The account my expense was paid from has become a debt, and such an expense can't be shared. */
    data object PaidFromDebt : PlanProblem
}

/** One purchase as it will be written. */
data class PlannedPurchase(
    val purchase: EventPurchase,
    /** Null when nobody shares it with its payer. */
    val split: ResolvedSplit?,
    /** My part, in the purchase's currency. */
    val mine: Money,
    /** For someone else's purchase, what my part takes from the payer's debt, in the debt's currency; null for 0. */
    val myExpense: ResolvedShare?,
    val category: Category?,
    val problems: List<PlanProblem>,
) {
    /**
     * My share is already paid from this account and not from the payer's debt; splitting again keeps it there, as long
     * as the two have one currency.
     */
    val paidFrom: Account? get() = (purchase as? TheirPurchase)?.paidFrom?.takeIf { it.currency == myExpense?.recorded?.currency }

    /** My part becomes an expense of its own, so it has to be put into a category. */
    val needsCategory: Boolean get() = purchase is TheirPurchase && mine.amountMinor > 0
}

/** What a split writes for one purchase. Accounts are the [EventParty] ids of the people. */
sealed interface PurchaseWrite {
    val purchaseId: Long
}

/** [split] is null when the expense is only mine. */
data class MyPurchaseWrite(override val purchaseId: Long, val split: SplitWrite?) : PurchaseWrite

data class TheirPurchaseWrite(
    override val purchaseId: Long,
    val total: Money,
    val myShareMinor: Long,
    val myRule: ShareRule?,
    /** What the expense takes from the payer's debt, in the debt's currency; 0 writes no expense. */
    val recordedMinor: Long,
    /** Set when [recordedMinor] was converted. */
    val rate: Recorded.AtRate?,
    val categoryId: Long?,
    val shares: List<PersonShareWrite>,
) : PurchaseWrite

data class PersonShareWrite(val personId: Long, val shareMinor: Long, val rule: ShareRule)

/** Everything one tap would record: the split page shows it and the save writes exactly [writes]. */
data class EventSplitPlan(
    val purchases: List<PlannedPurchase>,
    /** What of each purchase makes somebody owe somebody. */
    val reasons: List<OwedReason>,
    /** People who get a debt by this split, by id, with its currency. */
    val newDebts: Map<Long, Currency>,
) {
    /** Who owes whom from these purchases alone. */
    val owed: List<Owed> = reasons.map { it.owed }.netted()

    val isReady: Boolean get() = purchases.isNotEmpty() && purchases.all { it.problems.isEmpty() }

    fun writes(): List<PurchaseWrite> = purchases.map { planned ->
        val split = planned.split
        when (val purchase = planned.purchase) {
            is MyPurchase -> MyPurchaseWrite(purchase.id, split?.toWrite())
            is TheirPurchase -> {
                val me = split?.people?.find { it.accountId == EventParty.ME }
                val payer = if (split == null) PersonShareWrite(purchase.payer.id, purchase.total.amountMinor, ShareRule.Equal)
                else PersonShareWrite(purchase.payer.id, split.mine.amountMinor, split.myRule ?: ShareRule.Equal)
                val others = split?.sharing.orEmpty().filter { it.accountId != EventParty.ME }
                    .map { PersonShareWrite(requireNotNull(EventParty.personId(it.accountId)), it.share.amountMinor, it.rule) }
                TheirPurchaseWrite(
                    purchaseId = purchase.id,
                    total = purchase.total,
                    myShareMinor = planned.mine.amountMinor,
                    myRule = me?.rule?.takeIf { planned.mine.amountMinor > 0 },
                    recordedMinor = planned.myExpense?.recorded?.amountMinor ?: 0,
                    rate = planned.myExpense?.rate,
                    categoryId = planned.category?.id,
                    shares = (listOf(payer) + others).filter { it.shareMinor > 0 },
                )
            }
        }
    }
}

/** Works out what splitting [EventPurchase]s among [people] would write. */
class EventSplitPlanner(private val people: List<EventPerson>, private val rates: RateTable) {
    private val byParty = people.associateBy { EventParty.idOf(it) }

    /**
     * [drafts] holds how each purchase is shared, null when nobody shares it with its payer; a purchase without an entry
     * is split as it was planned, or equally among everybody. [categories] replaces the purchases' own categories.
     */
    fun plan(purchases: List<EventPurchase>, drafts: Map<Long, SplitDraft?> = emptyMap(), categories: Map<Long, Category> = emptyMap()): EventSplitPlan {
        val newDebts = LinkedHashMap<Long, Currency>()
        val planned = purchases.sortedWith(compareBy({ it.occurredAt }, { it.id })).map { purchase ->
            val draft = if (purchase.id in drafts) drafts[purchase.id] else purchase.draft(people)
            // Splitting again keeps the category the expense was given meanwhile.
            plan(purchase, draft, categories[purchase.id] ?: (purchase as? TheirPurchase)?.expense?.category ?: purchase.category, newDebts)
        }
        val order = purchases.map { it.id }
        return EventSplitPlan(planned.sortedBy { order.indexOf(it.purchase.id) }, planned.flatMap { it.reasons() }, newDebts)
    }

    /** The currency the share of a party would be recorded in: what the split sheet shows beside it. */
    fun currencyOf(partyId: Long, purchase: EventPurchase, newDebts: Map<Long, Currency>): Currency {
        val payer = purchase.payer
        // Only what lands on a debt can be in another currency: the others' shares of my expense, or mine of theirs.
        val person = when {
            payer == null -> byParty[partyId]
            partyId == EventParty.ME -> payer
            else -> null
        } ?: return purchase.total.currency
        return person.account?.currency ?: newDebts[person.id] ?: purchase.total.currency
    }

    private fun plan(purchase: EventPurchase, draft: SplitDraft?, category: Category?, newDebts: MutableMap<Long, Currency>): PlannedPurchase {
        val payer = purchase.payer
        val known = draft?.let { d -> d.copy(people = d.people.filter { it.accountId in byParty || (payer != null && it.accountId == EventParty.ME) }) }
        val split = known?.takeIf { it.people.isNotEmpty() }?.let { d ->
            // Who gets something doesn't depend on currencies, and a new debt takes the currency of the first purchase that needs it.
            val first = SplitCalculator.resolve(d, purchase.total, { purchase.total.currency }, rates)
            owing(purchase, first).filter { it.account == null }.forEach { newDebts.getOrPut(it.id) { purchase.total.currency } }
            SplitCalculator.resolve(d, purchase.total, { currencyOf(it, purchase, newDebts) }, rates)
        }
        val mine = when {
            payer == null -> split?.mine ?: purchase.total
            else -> split?.people?.find { it.accountId == EventParty.ME }?.share ?: Money.zero(purchase.total.currency)
        }
        val myExpense = split?.people?.find { payer != null && it.accountId == EventParty.ME && it.share.amountMinor > 0 }
        val problems = buildList {
            if (split == null) return@buildList
            split.excess?.let { add(PlanProblem.TooMuch(it)) }
            val owing = owing(purchase, split)
            owing.filter { !it.canOwe }.forEach { add(PlanProblem.DebtUnusable(it)) }
            if (payer == null) {
                split.sharing.filter { it.recorded == null }.forEach { add(PlanProblem.AmountMissing(byParty[it.accountId])) }
                val paidFrom = (purchase as MyPurchase).expense.payer.account
                if (split.sharing.isNotEmpty() && paidFrom.type == AccountType.DEBT) add(PlanProblem.PaidFromDebt)
            } else if (myExpense != null) {
                if (myExpense.recorded == null) add(PlanProblem.AmountMissing(null))
                if (category == null) add(PlanProblem.CategoryMissing)
            }
        }
        return PlannedPurchase(purchase, split, mine, myExpense, category, problems)
    }

    /** Whose debts a split of [purchase] writes to. */
    private fun owing(purchase: EventPurchase, split: ResolvedSplit): List<EventPerson> {
        val payer = purchase.payer ?: return split.sharing.mapNotNull { byParty[it.accountId] }
        return listOfNotNull(payer.takeIf { split.sharing.any { it.accountId == EventParty.ME } })
    }

    private fun PlannedPurchase.reasons(): List<OwedReason> {
        val payer = purchase.payer
        val origins = split?.origins() ?: return emptyList()
        return split.sharing.mapNotNull { share ->
            val recorded = share.recorded ?: share.share
            val owed = when {
                payer == null -> Owed(byParty.getValue(share.accountId), null, recorded)
                share.accountId == EventParty.ME -> if (paidFrom != null) return@mapNotNull null else Owed(null, payer, recorded)
                else -> Owed(byParty.getValue(share.accountId), payer, share.share)
            }
            OwedReason(owed, OwedReason.Source.Purchase(purchase), origins.of(share.share, share.rule, owed.amount, share.rate))
        }
    }
}
