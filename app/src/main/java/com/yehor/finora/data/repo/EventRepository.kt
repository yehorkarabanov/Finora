package com.yehor.finora.data.repo

import androidx.room.withTransaction
import com.yehor.finora.data.db.EventEntity
import com.yehor.finora.data.db.EventPersonEntity
import com.yehor.finora.data.db.EventPurchaseEntity
import com.yehor.finora.data.db.EventPurchaseWithDetails
import com.yehor.finora.data.db.EventShareEntity
import com.yehor.finora.data.db.EventWithDetails
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.MyPurchaseWrite
import com.yehor.finora.domain.event.PersonShare
import com.yehor.finora.domain.event.PurchaseSplit
import com.yehor.finora.domain.event.PurchaseWrite
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.TheirPurchaseWrite
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.shareRuleOf
import com.yehor.finora.domain.split.store
import java.security.SecureRandom
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/**
 * Events: purchases that are split later. Drafts of other people's purchases are kept here and nowhere else, so nothing
 * that reads the ledger can see them. A split writes ordinary shares and expenses through [OperationRepository].
 */
@Singleton
class EventRepository @Inject constructor(
    private val db: FinoraDatabase,
    private val operations: OperationRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    @ApplicationScope appScope: CoroutineScope,
) {
    private val dao = db.eventDao()

    private val all: Flow<List<Event>> = combine(
        dao.observeAll(),
        accounts.observeAll().map { list -> list.map { it.account } }.distinctUntilChanged(),
        categories.observeAll(),
    ) { events, accounts, categories ->
        val items = TransactionItems(accounts, categories)
        val byId = accounts.associateBy { it.id }
        events.map { it.toDomain(byId, items) }
    }.distinctUntilChanged().shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    /** Every event, the newest first. */
    fun observeAll(): Flow<List<Event>> = all

    /** One event; null once it is deleted. The replayed list may be older than the event, so a miss is looked up. */
    fun observe(id: Long): Flow<Event?> = all.map { events -> events.find { it.id == id } ?: get(id) }.distinctUntilChanged()

    /** One-shot read past the shared replay, so it is never stale right after a write. */
    suspend fun get(id: Long): Event? {
        val event = dao.observeAll().first().find { it.event.id == id } ?: return null
        val accounts = accounts.getAccounts()
        return event.toDomain(accounts.associateBy { it.id }, TransactionItems(accounts, categories.observeAll().first()))
    }

    // ---- The event and its people ----

    suspend fun create(name: String, people: List<EventPersonDraft>, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        val id = dao.insert(EventEntity(name = name.trim(), code = newCode(), createdAt = now))
        savePeople(id, people)
        id
    }

    /** Renames the event and makes [people] its people, in that order. Someone a purchase needs can't be left out. */
    suspend fun update(id: Long, name: String, people: List<EventPersonDraft>) = db.withTransaction {
        dao.rename(id, name.trim())
        val kept = people.mapNotNull { it.id }.toSet()
        // A split whose expense was deleted no longer counts, so it must not hold on to anybody either.
        dao.purchasesOf(id).filter { it.myShareMinor != null && !it.isSplit }.forEach { clearSplit(it) }
        // A foreign key refuses to delete someone who paid for a purchase or has a share in one.
        dao.peopleOf(id).filter { it.id !in kept }.forEach { dao.deletePerson(it.id) }
        savePeople(id, people)
    }

    /** Adds [people] who are not in the event yet and returns everybody's id in it, in the order of [people]. */
    suspend fun addPeople(eventId: Long, people: List<EventPersonDraft>): List<Long> = db.withTransaction {
        people.map { personId(eventId, it) }
    }

    /** Deletes the event with its drafts. My expenses and everything a split wrote to accounts stay. */
    suspend fun delete(id: Long) = dao.deleteById(id)

    // ---- Purchases ----

    /** Puts my saved expense into [eventId], or out of its event when that is null. An expense has one event at most. */
    suspend fun setEvent(operationId: Long, eventId: Long?) = db.withTransaction {
        val current = dao.purchaseOfMine(operationId)
        if (current?.eventId == eventId) return@withTransaction
        if (eventId == null) {
            current?.let { dao.deletePurchase(it.id) }
            return@withTransaction
        }
        if (dao.eventOfOperation(operationId) != null && current == null) throw InvariantViolationException("A split wrote expense $operationId")
        val operation = db.operationDao().getById(operationId) ?: throw InvariantViolationException("Unknown operation $operationId")
        if (operation.type != OperationType.EXPENSE) throw InvariantViolationException("Only an expense can be in an event")
        val payer = db.ledgerEntryDao().entriesOf(operationId).single { it.amountMinor < 0 }.accountId
        if (db.accountDao().getById(payer)?.type == AccountType.DEBT.name) {
            throw InvariantViolationException("An expense paid from a debt is not my purchase")
        }
        if (current == null) dao.insertPurchase(EventPurchaseEntity(eventId = eventId, operationId = operationId)) else dao.updatePurchase(current.copy(eventId = eventId, onlyMine = false))
    }

    /** The event an expense is in: as my purchase, or as my share of someone else's. */
    suspend fun eventOf(operationId: Long): Long? = dao.eventOfOperation(operationId)

    /** Saves someone else's purchase, a new one when [id] is null. It touches no account. A split one can't be changed. */
    suspend fun savePurchase(eventId: Long, id: Long?, draft: TheirPurchaseDraft, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        if (draft.total.amountMinor <= 0) throw InvariantViolationException("Amount must be positive")
        if (draft.occurredAt > now) throw FutureDateException(draft.occurredAt, now)
        draft.categoryId?.let { requireExpenseCategory(it) }
        val row = EventPurchaseEntity(
            id = id ?: 0,
            eventId = eventId,
            payerId = personId(eventId, draft.payer),
            amountMinor = draft.total.amountMinor,
            currencyCode = draft.total.currency.code,
            occurredAt = draft.occurredAt,
            note = draft.note?.trim()?.takeIf { it.isNotEmpty() },
            categoryId = draft.categoryId,
        )
        if (id == null) return@withTransaction dao.insertPurchase(row)
        val old = purchase(id)
        if (old.payerId == null || old.isSplit) throw InvariantViolationException("Purchase $id can't be changed")
        // What an earlier split left behind goes: its expense was deleted, so it doesn't count.
        dao.deleteShares(id)
        dao.updatePurchase(row)
        id
    }

    /** Deletes someone else's purchase. A split one has to be taken back first, so nothing it wrote is left behind. */
    suspend fun deletePurchase(id: Long) = db.withTransaction {
        val row = purchase(id)
        if (row.payerId == null || row.isSplit) throw InvariantViolationException("Purchase $id can't be deleted")
        dao.deletePurchase(id)
    }

    // ---- Splitting ----

    /**
     * Writes a split: shares into my expenses, and my shares of other people's purchases as expenses from their debts.
     * All of it or nothing. People in [newDebts] get a debt in that currency when they need one. A purchase that is
     * already split is split anew.
     */
    suspend fun split(
        eventId: Long,
        writes: List<PurchaseWrite>,
        newDebts: Map<Long, Currency>,
        moveOpeningBalanceBack: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val people = dao.peopleOf(eventId).associateBy { it.id }
        val debts = people.values.mapNotNull { person -> person.accountId?.let { person.id to it } }.toMap(HashMap())
        suspend fun debtOf(personId: Long): Long = debts[personId] ?: run {
            val person = people[personId] ?: throw InvariantViolationException("Person $personId is not in event $eventId")
            val currency = newDebts[personId] ?: throw InvariantViolationException("Person $personId has no debt")
            accounts.createDebt(person.name, currency, person.color, now).also {
                dao.setPersonAccount(personId, it)
                debts[personId] = it
            }
        }
        writes.forEach { write ->
            val row = purchase(write.purchaseId)
            if (row.eventId != eventId) throw InvariantViolationException("Purchase ${row.id} is not in event $eventId")
            when (write) {
                is MyPurchaseWrite -> {
                    val split = write.split?.let { split ->
                        split.copy(shares = split.shares.map { it.copy(accountId = debtOf(requireNotNull(EventParty.personId(it.accountId)))) })
                    }
                    operations.setSplit(requireNotNull(row.operationId), split, moveOpeningBalanceBack, now)
                    dao.updatePurchase(row.copy(onlyMine = split == null))
                }
                is TheirPurchaseWrite -> splitTheirs(row, write, moveOpeningBalanceBack, now, ::debtOf)
            }
        }
    }

    /** Returns a split purchase to "not split": its shares go, and so does the expense a draft became. */
    suspend fun takeBack(purchaseId: Long, now: Long = System.currentTimeMillis()) = db.withTransaction {
        val row = purchase(purchaseId)
        if (row.operationId != null) {
            operations.setSplit(row.operationId, null, now = now)
            dao.updatePurchase(row.copy(onlyMine = false))
        } else {
            clearSplit(row)
        }
    }

    private suspend fun splitTheirs(
        row: EventPurchaseEntity,
        write: TheirPurchaseWrite,
        moveOpeningBalanceBack: Boolean,
        now: Long,
        debtOf: suspend (personId: Long) -> Long,
    ) {
        val payerId = row.payerId ?: throw InvariantViolationException("Purchase ${row.id} is mine")
        val total = write.total
        if (row.amountMinor != total.amountMinor || row.currencyCode != total.currency.code) {
            throw InvariantViolationException("Purchase ${row.id} was changed meanwhile")
        }
        if (write.myShareMinor < 0 || write.shares.any { it.shareMinor <= 0 } || write.myShareMinor + write.shares.sumOf { it.shareMinor } != total.amountMinor) {
            throw InvariantViolationException("The shares must add up to the purchase")
        }
        if ((write.myShareMinor > 0) != (write.recordedMinor > 0)) throw InvariantViolationException("My share must be recorded")
        // What I changed in the expense since the last split outlives a new one: its note, date, tags and account.
        val old = row.expenseId?.let { db.operationDao().getById(it) }
        val tags = old?.let { db.operationTagDao().tagIdsOf(it.id).toSet() }.orEmpty()
        val oldAccount = old?.let { db.ledgerEntryDao().entriesOf(it.id).first().accountId }
        clearSplit(row)
        val expenseId = if (write.myShareMinor == 0L) {
            null
        } else {
            requireExpenseCategory(write.categoryId ?: throw InvariantViolationException("Category is required"))
            val debt = debtOf(payerId)
            val account = oldAccount?.takeIf { db.accountDao().currencyCodeOf(it) == db.accountDao().currencyCodeOf(debt) } ?: debt
            operations.insertOperation(
                type = OperationType.EXPENSE,
                occurredAt = old?.occurredAt ?: requireNotNull(row.occurredAt),
                entries = listOf(EntryDraft(account, -write.recordedMinor)),
                categoryId = write.categoryId,
                description = if (old == null) row.note else old.description,
                tagIds = tags,
                moveOpeningBalanceBack = moveOpeningBalanceBack,
                now = now,
            )
        }
        dao.updatePurchase(
            row.copy(
                categoryId = write.categoryId ?: row.categoryId,
                myShareMinor = write.myShareMinor,
                myRule = write.myRule?.store(),
                myRate = write.rate?.rate?.toPlainString(),
                myRateDate = write.rate?.date?.toString(),
                expenseId = expenseId,
            ),
        )
        dao.insertShares(write.shares.mapIndexed { i, share -> EventShareEntity(row.id, share.personId, share.shareMinor, share.rule.store(), i) })
    }

    private suspend fun clearSplit(row: EventPurchaseEntity) {
        row.expenseId?.let { operations.deleteOperation(it) }
        dao.deleteShares(row.id)
        dao.updatePurchase(row.copy(myShareMinor = null, myRule = null, myRate = null, myRateDate = null, expenseId = null))
    }

    private val EventPurchaseEntity.isSplit: Boolean get() = myShareMinor != null && (myShareMinor == 0L || expenseId != null)

    private suspend fun purchase(id: Long): EventPurchaseEntity =
        dao.purchase(id) ?: throw InvariantViolationException("Unknown purchase $id")

    private suspend fun requireExpenseCategory(id: Long) {
        if (db.categoryDao().getById(id)?.type != CategoryType.EXPENSE) throw InvariantViolationException("Category $id is not for expenses")
    }

    private suspend fun savePeople(eventId: Long, people: List<EventPersonDraft>) =
        people.map { personId(eventId, it) }.distinct().forEachIndexed { i, id -> dao.setPersonPosition(id, i) }

    /** The id of [person] in the event; someone new to it is added, unless their debt is already there. */
    private suspend fun personId(eventId: Long, person: EventPersonDraft): Long {
        val known = dao.peopleOf(eventId)
        if (person.id != null) return known.first { it.id == person.id }.id
        known.find { it.accountId != null && it.accountId == person.accountId }?.let { return it.id }
        return dao.insertPerson(EventPersonEntity(eventId = eventId, name = person.name.trim(), color = person.color, accountId = person.accountId, position = known.size))
    }

    // ---- Mapping ----

    private fun EventWithDetails.toDomain(accounts: Map<Long, Account>, items: TransactionItems): Event {
        val people = people.sortedWith(compareBy({ it.position }, { it.id })).map { person ->
            val account = person.accountId?.let(accounts::get)
            EventPerson(person.id, account?.name ?: person.name, account?.color ?: person.color, account)
        }
        val byId = people.associateBy { it.id }
        return Event(
            id = event.id,
            name = event.name,
            code = event.code,
            createdAt = event.createdAt,
            people = people,
            purchases = purchases.mapNotNull { it.toDomain(byId, items) }.sortedWith(compareByDescending<EventPurchase> { it.occurredAt }.thenByDescending { it.id }),
        )
    }

    private fun EventPurchaseWithDetails.toDomain(people: Map<Long, EventPerson>, items: TransactionItems): EventPurchase? {
        operation?.let { return MyPurchase(purchase.id, items.of(it), purchase.onlyMine) }
        val total = Money(purchase.amountMinor ?: return null, CurrencyRegistry.get(purchase.currencyCode ?: return null))
        val mine = purchase.myShareMinor?.let { Money(it, total.currency) }
        return TheirPurchase(
            id = purchase.id,
            payer = people[purchase.payerId] ?: return null,
            total = total,
            occurredAt = purchase.occurredAt ?: return null,
            note = purchase.note,
            category = purchase.categoryId?.let(items.tree::category),
            split = mine?.let {
                PurchaseSplit(
                    mine = mine,
                    myRule = purchase.myRule?.let { shareRuleOf(it, mine, total) },
                    shares = shares.sortedBy { it.position }.mapNotNull { row ->
                        val share = Money(row.shareMinor, total.currency)
                        people[row.personId]?.let { PersonShare(it, share, shareRuleOf(row.rule, share, total)) }
                    },
                    myRate = purchase.myRate?.toBigDecimalOrNull()?.let { rate ->
                        runCatching { LocalDate.parse(purchase.myRateDate) }.getOrNull()?.let { Recorded.AtRate(total.currency, rate, it) }
                    },
                )
            },
            expense = expense?.let(items::of),
        )
    }

    private companion object {
        const val CODE_LENGTH = 4

        /** Without letters and digits that look alike: an AI repeats the code, and a person may have to compare it. */
        const val CODE_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

        fun newCode(random: SecureRandom = SecureRandom()): String =
            String(CharArray(CODE_LENGTH) { CODE_CHARS[random.nextInt(CODE_CHARS.length)] })
    }
}
