package com.yehor.finora.data.repo

import androidx.room.withTransaction
import com.yehor.finora.data.db.EventEntity
import com.yehor.finora.data.db.EventPersonEntity
import com.yehor.finora.data.db.EventPurchaseEntity
import com.yehor.finora.data.db.EventPurchaseWithDetails
import com.yehor.finora.data.db.EventRouteEntity
import com.yehor.finora.data.db.EventShareEntity
import com.yehor.finora.data.db.EventTransferEntity
import com.yehor.finora.data.db.EventTransferWithDetails
import com.yehor.finora.data.db.EventWithDetails
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.LedgerEntryEntity
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.MyPurchaseWrite
import com.yehor.finora.domain.event.PersonShare
import com.yehor.finora.domain.event.PurchasePlan
import com.yehor.finora.domain.event.PurchaseSplit
import com.yehor.finora.domain.event.PurchaseWrite
import com.yehor.finora.domain.event.SettleRoutes
import com.yehor.finora.domain.event.SharedBy
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.event.TheirPurchaseWrite
import com.yehor.finora.domain.event.asPlan
import com.yehor.finora.domain.event.debtMoves
import com.yehor.finora.domain.event.equalAmong
import com.yehor.finora.domain.event.savedDraft
import com.yehor.finora.domain.event.undone
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.save
import com.yehor.finora.domain.split.shareRuleOf
import com.yehor.finora.domain.split.splitDraftFrom
import com.yehor.finora.domain.split.store
import java.security.SecureRandom
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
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
    suspend fun get(id: Long): Event? = load(id, categories.observeAll().first())

    private suspend fun load(id: Long, categories: List<Category>): Event? {
        val event = dao.event(id) ?: return null
        val accounts = accounts.getAccounts()
        return event.toDomain(accounts.associateBy { it.id }, TransactionItems(accounts, categories))
    }

    // ---- The event and its people ----

    suspend fun create(name: String, people: List<EventPersonDraft>, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        val id = dao.insert(EventEntity(name = name.trim(), code = newCode(), createdAt = now))
        savePeople(id, people)
        id
    }

    /** Renames the event and makes [people] its people, in that order. Someone a purchase needs can't be left out. */
    suspend fun update(id: Long, name: String, people: List<EventPersonDraft>, now: Long = System.currentTimeMillis()) = db.withTransaction {
        dao.rename(id, name.trim())
        val kept = people.mapNotNull { it.id }.toSet()
        // A split whose expense was deleted no longer counts, so it must not hold on to anybody either.
        dao.purchasesOf(id).filter { it.myShareMinor != null && !it.isSplit }.forEach { backToPlan(it) }
        // A foreign key refuses to delete someone who paid for a purchase or has a share in one.
        val removed = dao.peopleOf(id).filter { it.id !in kept }.onEach { dao.deletePerson(it.id) }
        savePeople(id, people)
        // Whoever settled up through them does it directly from now on.
        if (removed.isNotEmpty()) moveDebts(id, now)
    }

    /** Adds [people] who are not in the event yet and returns everybody's id in it, in the order of [people]. */
    suspend fun addPeople(eventId: Long, people: List<EventPersonDraft>): List<Long> = db.withTransaction {
        people.map { personId(eventId, it) }
    }

    /** Deletes the event with its drafts. My expenses and everything a split wrote to accounts stay. */
    suspend fun delete(id: Long) = dao.deleteById(id)

    // ---- Purchases ----

    /** Puts my saved expense into [eventId], or out of its event when that is null. An expense has one event at most. */
    suspend fun setEvent(operationId: Long, eventId: Long?, now: Long = System.currentTimeMillis()) = db.withTransaction {
        val current = dao.purchaseOfMine(operationId)
        if (current?.eventId == eventId) return@withTransaction
        if (eventId == null) {
            current?.let {
                dao.deletePurchase(it.id)
                moveDebts(it.eventId, now)
            }
            return@withTransaction
        }
        if (dao.eventOfOperation(operationId) != null && current == null) throw InvariantViolationException("A split wrote expense $operationId")
        val operation = db.operationDao().getById(operationId) ?: throw InvariantViolationException("Unknown operation $operationId")
        if (operation.type != OperationType.EXPENSE) throw InvariantViolationException("Only an expense can be in an event")
        val payer = db.ledgerEntryDao().entriesOf(operationId).single { it.amountMinor < 0 }.accountId
        if (db.accountDao().getById(payer)?.type == AccountType.DEBT.name) {
            throw InvariantViolationException("An expense paid from a debt is not my purchase")
        }
        // Who had it was said about the people of the other event.
        if (current == null) dao.insertPurchase(EventPurchaseEntity(eventId = eventId, operationId = operationId))
        else dao.updatePurchase(current.copy(eventId = eventId, onlyMine = false, plan = null))
        setOfNotNull(current?.eventId, eventId).forEach { moveDebts(it, now) }
    }

    /** The event an expense is in: as my purchase, or as my share of someone else's. */
    suspend fun eventOf(operationId: Long): Long? = dao.eventOfOperation(operationId)

    /** Changes or deletes the expense [operationId] by [write]; its event follows, in the same transaction. */
    suspend fun <T> following(operationId: Long, now: Long = System.currentTimeMillis(), write: suspend () -> T): T = db.withTransaction {
        val eventId = dao.eventOfOperation(operationId)
        write().also {
            if (eventId == null) return@also
            // What was planned ends with a split, also with one that was made in the expense's own form.
            dao.purchasesOf(eventId).filter { it.plan != null && isSplitExpense(it) }.forEach { dao.updatePurchase(it.copy(plan = null)) }
            moveDebts(eventId, now)
        }
    }

    /** Saves someone else's purchase, a new one when [id] is null. It touches no account. A split one can't be changed. */
    suspend fun savePurchase(eventId: Long, id: Long?, draft: TheirPurchaseDraft, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        if (draft.total.amountMinor <= 0) throw InvariantViolationException("Amount must be positive")
        if (draft.occurredAt > now) throw FutureDateException(draft.occurredAt, now)
        draft.categoryId?.let { requireExpenseCategory(it) }
        val payerId = personId(eventId, draft.payer)
        val row = EventPurchaseEntity(
            id = id ?: 0,
            eventId = eventId,
            payerId = payerId,
            amountMinor = draft.total.amountMinor,
            currencyCode = draft.total.currency.code,
            occurredAt = draft.occurredAt,
            note = draft.note?.trim()?.takeIf { it.isNotEmpty() },
            categoryId = draft.categoryId,
            plan = when (val by = draft.sharedBy) {
                is SharedBy.Only -> by.people.map { person ->
                    when (person) {
                        null -> EventParty.ME
                        // Someone new has just joined as the payer and must not join twice.
                        draft.payer -> EventParty.idOf(payerId)
                        else -> EventParty.idOf(personId(eventId, person))
                    }
                }.let { equalAmong(EventParty.idOf(payerId), it) }.store()
                SharedBy.Everybody, SharedBy.AsBefore -> null
            },
        )
        if (id == null) return@withTransaction dao.insertPurchase(row)
        val old = purchase(id)
        if (old.payerId == null || old.isSplit) throw InvariantViolationException("Purchase $id can't be changed")
        val kept = if (draft.sharedBy == SharedBy.AsBefore && old.payerId == payerId) planOf(eventId, id) else row.plan
        // What an earlier split left behind goes: its expense was deleted, so it doesn't count.
        dao.deleteShares(id)
        dao.updatePurchase(row.copy(plan = kept))
        id
    }

    /** Remembers who shares a purchase that isn't split; null is everybody. It touches no account. */
    suspend fun savePlan(purchaseId: Long, plan: PurchasePlan?) = savePlans(mapOf(purchaseId to plan))

    /** [savePlan] for several purchases at once, by their ids. One that was split meanwhile stays as it is. */
    suspend fun savePlans(plans: Map<Long, PurchasePlan?>) = db.withTransaction {
        plans.forEach { (id, plan) ->
            val row = dao.purchase(id) ?: return@forEach
            if (row.isSplit || isSplitExpense(row)) return@forEach
            dao.deleteShares(id)
            dao.updatePurchase(row.withoutSplit().copy(plan = plan?.draft.store().takeIf { plan != null }))
        }
    }

    /** The category my share of someone else's purchase will get. */
    suspend fun setCategory(purchaseId: Long, categoryId: Long?) = db.withTransaction {
        val row = purchase(purchaseId)
        if (row.payerId == null || row.isSplit) throw InvariantViolationException("Purchase $purchaseId can't be changed")
        categoryId?.let { requireExpenseCategory(it) }
        dao.updatePurchase(row.copy(categoryId = categoryId))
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
        val debts = Debts(eventId, now)
        suspend fun debtOf(personId: Long): Long = debts.of(personId, newDebts[personId])
        writes.forEach { write ->
            val row = purchase(write.purchaseId)
            if (row.eventId != eventId) throw InvariantViolationException("Purchase ${row.id} is not in event $eventId")
            when (write) {
                is MyPurchaseWrite -> {
                    val split = write.split?.let { split ->
                        split.copy(shares = split.shares.map { it.copy(accountId = debtOf(requireNotNull(EventParty.personId(it.accountId)))) })
                    }
                    operations.setSplit(requireNotNull(row.operationId), split, moveOpeningBalanceBack, now)
                    dao.updatePurchase(row.copy(onlyMine = split == null, plan = null))
                }
                is TheirPurchaseWrite -> splitTheirs(row, write, moveOpeningBalanceBack, now, ::debtOf)
            }
        }
        moveDebts(eventId, now)
    }

    /**
     * Returns a split purchase to "not split": its shares go, and so does the expense a draft became. Who had what is
     * remembered as the plan.
     */
    suspend fun takeBack(purchaseId: Long, now: Long = System.currentTimeMillis()) = db.withTransaction {
        val row = purchase(purchaseId)
        if (row.operationId != null) {
            val plan = planOf(row.eventId, purchaseId)
            operations.setSplit(row.operationId, null, now = now)
            dao.updatePurchase(row.copy(onlyMine = false, plan = plan))
        } else {
            backToPlan(row)
        }
        moveDebts(row.eventId, now)
    }

    // ---- Settling up ----

    /** Says that a transfer between my account and a person's debt is about this event. */
    suspend fun addTransfer(eventId: Long, operationId: Long) = db.withTransaction {
        if (db.operationDao().getById(operationId)?.type != OperationType.TRANSFER) throw InvariantViolationException("Operation $operationId is not a transfer")
        dao.putTransfer(EventTransferEntity(operationId, eventId))
    }

    /** Folds the debts of an event so that fewer payments are left, and keeps them so; or undoes it. */
    suspend fun setFewestTransfers(eventId: Long, on: Boolean, now: Long = System.currentTimeMillis()) = db.withTransaction {
        dao.setFewestTransfers(eventId, on)
        moveDebts(eventId, now)
    }

    /** Says who of an event settles up through whom, and moves the debts so; without any routes it undoes that. */
    suspend fun setRoutes(eventId: Long, routes: SettleRoutes, now: Long = System.currentTimeMillis()) = db.withTransaction {
        dao.deleteRoutes(eventId)
        fun idOf(who: Long) = who.takeIf { it != SettleRoutes.ME }
        dao.insertRoutes(routes.through.map { (who, through) -> EventRouteEntity(eventId = eventId, personId = idOf(who), throughId = idOf(through)) })
        moveDebts(eventId, now)
    }

    /** Works the moves between debts out anew after what they follow from has changed: those of before go first. */
    private suspend fun moveDebts(eventId: Long, now: Long) {
        val before = load(eventId, categories = emptyList()) ?: return
        before.transfers.filter { it.canUndo }.forEach { operations.deleteOperation(it.operationId) }
        if (!before.fewestTransfers && before.routes.isEmpty) return
        val event = before.undone()
        val balances = event.people.mapNotNull { it.account }.associate { it.id to Money(operations.balanceMinor(it.id), it.currency) }
        val debts = Debts(eventId, now)
        event.debtMoves(balances::get).forEach { (from, to, amount) ->
            val draft = TransferDraft(
                sourceAccountId = debts.of(from.id, amount.currency),
                destAccountId = debts.of(to.id, amount.currency),
                sentAmountMinor = amount.amountMinor,
                receivedAmountMinor = amount.amountMinor,
                categoryId = null,
                occurredAt = now,
                description = event.name,
            )
            dao.putTransfer(EventTransferEntity(operations.insertTransfer(draft, now = now), eventId, isMove = true))
        }
    }

    /** The debts of an event's people while something is written; whoever is only a name gets one when it is needed. */
    private inner class Debts(private val eventId: Long, private val now: Long) {
        private val people = HashMap<Long, EventPersonEntity>()

        suspend fun of(personId: Long, currency: Currency?): Long {
            if (people.isEmpty()) dao.peopleOf(eventId).associateByTo(people) { it.id }
            val person = people[personId] ?: throw InvariantViolationException("Person $personId is not in event $eventId")
            person.accountId?.let { id ->
                if (currency != null && db.accountDao().currencyCodeOf(id) != currency.code) throw InvariantViolationException("Person $personId has a debt in another currency")
                return id
            }
            val id = accounts.createDebt(person.name, currency ?: throw InvariantViolationException("Person $personId has no debt"), person.color, now)
            dao.setPersonAccount(personId, id)
            people[personId] = person.copy(accountId = id)
            return id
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
                plan = null,
            ),
        )
        dao.insertShares(write.shares.mapIndexed { i, share -> EventShareEntity(row.id, share.personId, share.shareMinor, share.rule.store(), i) })
    }

    private suspend fun clearSplit(row: EventPurchaseEntity) {
        row.expenseId?.let { operations.deleteOperation(it) }
        dao.deleteShares(row.id)
        dao.updatePurchase(row.withoutSplit())
    }

    /** Someone else's purchase without its split, which stays as the plan. */
    private suspend fun backToPlan(row: EventPurchaseEntity) {
        val plan = planOf(row.eventId, row.id)
        clearSplit(row)
        dao.updatePurchase(row.withoutSplit().copy(plan = plan))
    }

    private fun EventPurchaseEntity.withoutSplit() = copy(myShareMinor = null, myRule = null, myRate = null, myRateDate = null, expenseId = null)

    /** My expense that was split in its own form has nobody waiting for a plan. */
    private suspend fun isSplitExpense(row: EventPurchaseEntity): Boolean =
        row.onlyMine || row.operationId?.let { id -> (db.paymentDao().partsOf(id).map { it.operationId } + id).any { db.splitDao().splitOf(it) != null } } == true

    /** Who shares a purchase now, split or not, in the form of a plan. */
    private suspend fun planOf(eventId: Long, purchaseId: Long): String? {
        val event = load(eventId, categories = emptyList()) ?: return null
        val purchase = event.purchases.find { it.id == purchaseId } ?: return null
        val plan = if (purchase.isSplit) purchase.savedDraft(event.people).asPlan(purchase, event.people) else purchase.plan
        return plan?.draft.store().takeIf { plan != null }
    }

    /** Empty for "nobody but the payer". */
    private fun SplitDraft?.store(): String = this?.save().orEmpty()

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
            transfers = transfers.mapNotNull { it.toDomain(people, accounts) }.sortedWith(compareBy({ it.occurredAt }, { it.operationId })),
            fewestTransfers = event.fewestTransfers,
            routes = routes.toDomain(people.map { it.id }),
        )
    }

    /** A row that would close a circle is left out: a file from elsewhere must not make the event unreadable. */
    private fun List<EventRouteEntity>.toDomain(people: List<Long>): SettleRoutes = sortedBy { it.id }.fold(SettleRoutes()) { routes, row ->
        val who = row.personId ?: SettleRoutes.ME
        val through = row.throughId ?: SettleRoutes.ME
        if (through in routes.choices(who, people + SettleRoutes.ME)) routes.with(who, through) else routes
    }

    private fun EventTransferWithDetails.toDomain(people: List<EventPerson>, accounts: Map<Long, Account>): EventTransfer? {
        val (sent, received) = entries.partition { it.amountMinor < 0 }
        // Somebody may have a share in my expense without being in the event: they pay it back like the others.
        fun personOf(entry: LedgerEntryEntity) = people.find { it.account?.id == entry.accountId }
            ?: accounts[entry.accountId]?.takeIf { it.type == AccountType.DEBT }?.let(EventPerson::outside)
        fun moneyOf(entry: LedgerEntryEntity) = Money(abs(entry.amountMinor), CurrencyRegistry.get(entry.currencyCode))
        val source = sent.singleOrNull() ?: return null
        val dest = received.singleOrNull() ?: return null
        return EventTransfer(operation.id, personOf(source), personOf(dest), moneyOf(source), moneyOf(dest), operation.occurredAt, transfer.isMove)
    }

    private fun EventPurchaseWithDetails.toDomain(people: Map<Long, EventPerson>, items: TransactionItems): EventPurchase? {
        val plan = purchase.plan?.let { text -> PurchasePlan(text.ifEmpty { null }?.let(::splitDraftFrom)) }
        operation?.let { return MyPurchase(purchase.id, items.of(it), purchase.onlyMine, plan) }
        val total = Money(purchase.amountMinor ?: return null, CurrencyRegistry.get(purchase.currencyCode ?: return null))
        val mine = purchase.myShareMinor?.let { Money(it, total.currency) }
        val theirs = TheirPurchase(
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
            plan = plan,
        )
        // Its expense was deleted: it is a draft again, for the same people.
        return if (plan == null && theirs.split != null && !theirs.isSplit) theirs.copy(plan = theirs.toDraft().asPlan(theirs, people.values.toList())) else theirs
    }

    private companion object {
        const val CODE_LENGTH = 4

        /** Without letters and digits that look alike: an AI repeats the code, and a person may have to compare it. */
        const val CODE_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

        fun newCode(random: SecureRandom = SecureRandom()): String =
            String(CharArray(CODE_LENGTH) { CODE_CHARS[random.nextInt(CODE_CHARS.length)] })
    }
}
