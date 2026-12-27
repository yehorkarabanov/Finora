package com.yehor.finora.data.repo

import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import com.yehor.finora.data.db.ExpenseShareEntity
import com.yehor.finora.data.db.ExpenseSplitEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.LedgerEntryEntity
import com.yehor.finora.data.db.OperationEntity
import com.yehor.finora.data.db.OperationTagEntity
import com.yehor.finora.data.db.PaymentPartEntity
import com.yehor.finora.data.db.TagEntity
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.OpeningDatePolicy
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.payment.PaymentPlanner
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitWrite
import com.yehor.finora.domain.split.store
import com.yehor.finora.domain.tag.TagNameRules
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** One signed ledger line of an operation to be written. */
data class EntryDraft(val accountId: Long, val amountMinor: Long)

/** What an income or expense says besides its amounts and accounts; every part of a payment says the same. */
data class OperationDetails(
    val occurredAt: Long,
    val categoryId: Long?,
    val description: String?,
    val tagIds: Set<Long> = emptySet(),
    val newTagNames: List<String> = emptyList(),
    /** Moves the opening balance of an account back when the date is before it; otherwise such a date is refused. */
    val moveOpeningBalanceBack: Boolean = false,
    val now: Long = System.currentTimeMillis(),
)

/** Accounts an expense already had, by their role in it: they may stay there although archived or of another type since. */
private class KeptAccounts(val payers: Set<Long> = emptySet(), val debts: Set<Long> = emptySet())

/** Raised when a write would violate an invariant that the schema cannot express. */
open class InvariantViolationException(message: String) : IllegalArgumentException(message)

/** Raised when what the accounts of a payment pay is too small to be divided among the debts. */
class DebtsDontFitException : InvariantViolationException("The debts don't fit on the accounts")

/**
 * The single write path for operations and their ledger entries. Invariants that Room cannot
 * express as constraints (section 6.4 of the design) are enforced here, inside one transaction.
 */
@Singleton
class OperationRepository @Inject constructor(private val db: FinoraDatabase) {

    suspend fun insertOperation(
        type: OperationType,
        occurredAt: Long,
        entries: List<EntryDraft>,
        categoryId: Long? = null,
        description: String? = null,
        openingAccountId: Long? = null,
        tagIds: Set<Long> = emptySet(),
        newTagNames: List<String> = emptyList(),
        moveOpeningBalanceBack: Boolean = false,
        now: Long = System.currentTimeMillis(),
        /** Other people's shares of an EXPENSE; [entries] has only the paying account's one. */
        split: SplitWrite? = null,
    ): Long = db.withTransaction {
        val details = OperationDetails(occurredAt, categoryId, description, tagIds, newTagNames, moveOpeningBalanceBack, now)
        write(type, entries, details, openingAccountId, split, KeptAccounts())
    }

    /** [insertOperation]; [kept] are the accounts of the payment it becomes a part of. */
    private suspend fun write(
        type: OperationType,
        entries: List<EntryDraft>,
        details: OperationDetails,
        openingAccountId: Long?,
        split: SplitWrite?,
        kept: KeptAccounts,
    ): Long {
        val (occurredAt, categoryId, description, tagIds, newTagNames, moveOpeningBalanceBack, now) = details
        if (type == OperationType.INCOME || type == OperationType.EXPENSE) {
            if (occurredAt > now) throw FutureDateException(occurredAt, now)
        }
        validate(type, entries, categoryId, openingAccountId)
        if (split != null) validateSplit(type, entries.single(), split, kept.payers, kept.debts)

        val written = entries + split.entries()

        // Reject if any of the entry accounts are archived (S4.7)
        written.forEach { e ->
            val account = db.accountDao().getById(e.accountId)
                ?: throw InvariantViolationException("Unknown account ${e.accountId}")
            if (account.status == AccountStatus.ARCHIVED && account.id !in (if (e.amountMinor < 0) kept.payers else kept.debts)) {
                throw InvariantViolationException("Account ${e.accountId} is archived")
            }
        }

        // Reject a non-opening entry dated before its account's opening date (S4.6)
        if (type != OperationType.OPENING_BALANCE) {
            written.forEach { e ->
                enforceOpeningOrder(e.accountId, occurredAt, moveOpeningBalanceBack, now)
            }
        }

        // Pre-check balance overflow for affected accounts
        written.forEach { e ->
            val currentBalance = balanceMinor(e.accountId)
            try {
                Math.addExact(currentBalance, e.amountMinor)
            } catch (_: ArithmeticException) {
                throw MoneyOverflowException("Balance overflow for account ${e.accountId}")
            }
        }

        val operationId = db.operationDao().insert(
            OperationEntity(
                type = type,
                occurredAt = occurredAt,
                categoryId = categoryId,
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                openingAccountId = openingAccountId,
                createdAt = now,
                updatedAt = now,
            ),
        )
        written.forEach { insertEntry(operationId, it, occurredAt) }
        if (split != null) insertSplit(operationId, split)

        if (tagIds.isNotEmpty() || newTagNames.isNotEmpty()) {
            if (type == OperationType.OPENING_BALANCE) {
                throw InvariantViolationException("Tags cannot be assigned to an opening balance")
            }
            resolveAndLinkTags(operationId, tagIds, newTagNames, now)
        }

        return operationId
    }

    /**
     * Rewrites an INCOME or EXPENSE operation. [amountMinor] is the positive magnitude in the
     * currency of the target account. A currency change needs [confirmCurrencyChange] (T12). The shares of an expense
     * become those of [split]; null makes it an ordinary one. A part of a payment is only changed with the others, see
     * [updatePayment].
     */
    suspend fun updateOperation(
        id: Long,
        accountId: Long,
        amountMinor: Long,
        categoryId: Long?,
        occurredAt: Long,
        description: String?,
        tagIds: Set<Long> = emptySet(),
        newTagNames: List<String> = emptyList(),
        moveOpeningBalanceBack: Boolean = false,
        confirmCurrencyChange: Boolean = false,
        now: Long = System.currentTimeMillis(),
        split: SplitWrite? = null,
    ) = db.withTransaction {
        if (isPart(id)) throw InvariantViolationException("Operation $id is a part of a payment")
        val details = OperationDetails(occurredAt, categoryId, description, tagIds, newTagNames, moveOpeningBalanceBack, now)
        rewrite(id, accountId, amountMinor, details, confirmCurrencyChange, split, KeptAccounts())
    }

    /** [updateOperation] of one operation; [kept] are the accounts of its payment. */
    private suspend fun rewrite(
        id: Long,
        accountId: Long,
        amountMinor: Long,
        details: OperationDetails,
        confirmCurrencyChange: Boolean,
        split: SplitWrite?,
        kept: KeptAccounts,
    ) {
        val (occurredAt, categoryId, description, tagIds, newTagNames, moveOpeningBalanceBack, now) = details
        val op = db.operationDao().getById(id)
            ?: throw InvariantViolationException("Unknown operation $id")
        if (op.type != OperationType.INCOME && op.type != OperationType.EXPENSE) {
            throw InvariantViolationException("Only INCOME and EXPENSE operations can be updated here")
        }
        if (occurredAt > now) throw FutureDateException(occurredAt, now)
        if (amountMinor <= 0) throw InvariantViolationException("Amount must be positive")

        val oldEntries = db.ledgerEntryDao().entriesOf(id)
        val oldEntry = oldEntries.single { op.type == OperationType.INCOME || it.amountMinor < 0 }
        val oldShares = oldEntries - oldEntry
        val targetAccount = db.accountDao().getById(accountId)
            ?: throw InvariantViolationException("Unknown account $accountId")

        // The target may be archived only when it is the operation's own original account.
        if (targetAccount.status == AccountStatus.ARCHIVED && targetAccount.id != oldEntry.accountId && targetAccount.id !in kept.payers) {
            throw InvariantViolationException("Cannot move operation to a different archived account")
        }

        // T12 cross-currency check
        val targetCurrency = targetAccount.currencyCode
        if (targetCurrency != oldEntry.currencyCode && !confirmCurrencyChange) {
            throw CurrencyChangeNotConfirmedException(oldEntry.currencyCode, targetCurrency)
        }

        val signedAmount = if (op.type == OperationType.INCOME) amountMinor else -amountMinor
        val payer = EntryDraft(accountId, signedAmount)
        if (split != null) {
            val oldPayers = if (oldShares.isEmpty()) kept.payers else kept.payers + oldEntry.accountId
            validateSplit(op.type, payer, split, oldPayers, kept.debts + oldShares.map { it.accountId })
        }
        val newEntries = split.entries() + payer
        newEntries.forEach { enforceOpeningOrder(it.accountId, occurredAt, moveOpeningBalanceBack, now) }
        requireBalancesFit(oldEntries.map { EntryDraft(it.accountId, it.amountMinor) }, newEntries)

        validateCategoryType(op.type, categoryId)

        db.operationDao().updateFields(
            id = id,
            occurredAt = occurredAt,
            categoryId = categoryId,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            updatedAt = now,
        )
        db.ledgerEntryDao().updateEntryById(
            entryId = oldEntry.id,
            accountId = accountId,
            currencyCode = targetCurrency,
            amountMinor = signedAmount,
            occurredAt = occurredAt,
        )
        replaceShares(id, oldShares, split, occurredAt)

        db.operationTagDao().deleteAllFor(id)
        if (tagIds.isNotEmpty() || newTagNames.isNotEmpty()) {
            resolveAndLinkTags(id, tagIds, newTagNames, now)
        }
    }

    /** Replaces only the shares of a saved expense; null makes it an ordinary one. Everything else stays as it is. */
    suspend fun setSplit(
        id: Long,
        split: SplitWrite?,
        moveOpeningBalanceBack: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val op = db.operationDao().getById(id) ?: throw InvariantViolationException("Unknown operation $id")
        if (op.type != OperationType.EXPENSE) throw InvariantViolationException("Only an expense can be shared")
        val parts = db.paymentDao().partsOf(id)
        val entries = parts.map { it.operationId }.ifEmpty { listOf(id) }.associateWith { db.ledgerEntryDao().entriesOf(it) }
        val payers = entries.mapValues { (_, list) -> list.single { it.amountMinor < 0 } }
        val oldShares = entries.mapValues { (part, list) -> list - payers.getValue(part) }
        val splits = if (parts.isEmpty()) mapOf(id to split) else dividePayment(parts, payers, split)
        val oldDebts = oldShares.values.flatten().map { it.accountId }.toSet()
        splits.forEach { (part, written) ->
            if (written == null) return@forEach
            val payer = payers.getValue(part)
            val oldPayer = payer.accountId.takeIf { oldShares.getValue(part).isNotEmpty() }
            validateSplit(op.type, EntryDraft(payer.accountId, payer.amountMinor), written, setOfNotNull(oldPayer), oldDebts)
        }
        val newEntries = splits.values.flatMap { it.entries() }
        newEntries.forEach { enforceOpeningOrder(it.accountId, op.occurredAt, moveOpeningBalanceBack, now) }
        requireBalancesFit(oldShares.values.flatten().map { EntryDraft(it.accountId, it.amountMinor) }, newEntries)
        splits.forEach { (part, written) ->
            replaceShares(part, oldShares.getValue(part), written, op.occurredAt)
            db.operationDao().updateFields(part, op.occurredAt, op.categoryId, op.description, now)
        }
    }

    /** [split] of the whole bill on the [parts] that pay it, as the form of an expense would write it. */
    private suspend fun dividePayment(parts: List<PaymentPartEntity>, payers: Map<Long, LedgerEntryEntity>, split: SplitWrite?): Map<Long, SplitWrite?> {
        val writes = parts.map { part ->
            val paid = payers.getValue(part.operationId)
            PartWrite(paid.accountId, part.shareMinor, -paid.amountMinor, ShareRule.Equal, rate = null, split = null)
        }
        val currencies = (writes.map { it.accountId } + split?.shares.orEmpty().map { it.accountId }).distinct().associateWith {
            CurrencyRegistry.get(db.accountDao().currencyCodeOf(it) ?: throw InvariantViolationException("Unknown account $it"))
        }
        val divided = PaymentPlanner.divide(writes, split, currencies::getValue) ?: throw DebtsDontFitException()
        return parts.map { it.operationId }.zip(divided.map { it.split }).toMap()
    }

    // ---- Payments from several accounts ----

    suspend fun isPart(id: Long): Boolean = db.paymentDao().partsOf(id).isNotEmpty()

    /**
     * Writes an expense per part and ties them together; one part is an ordinary expense. Returns the first part's id,
     * the one of the main account, whose currency the bill has.
     */
    suspend fun insertPayment(parts: List<PartWrite>, details: OperationDetails): Long = db.withTransaction {
        val kept = KeptAccounts()
        validateParts(parts, kept)
        val ids = parts.map { insertPart(it, details, kept) }
        tie(ids.first(), ids, parts)
        ids.first()
    }

    /**
     * Makes the expense [id], or the whole payment it is a part of, into [parts]. The first operation keeps its id, so
     * what refers to it stays. Only another currency of the bill needs [confirmCurrencyChange] (T12).
     */
    suspend fun updatePayment(id: Long, parts: List<PartWrite>, details: OperationDetails, confirmCurrencyChange: Boolean = false) = db.withTransaction {
        val old = db.paymentDao().partsOf(id)
        val ids = old.map { it.operationId }.ifEmpty { listOf(id) }
        val entries = ids.associateWith { db.ledgerEntryDao().entriesOf(it) }
        val payers = entries.mapValues { (_, list) -> list.firstOrNull { it.amountMinor < 0 }?.accountId }
        val kept = KeptAccounts(
            payers = payers.values.filterNotNull().toSet(),
            debts = entries.values.flatten().filter { it.amountMinor > 0 }.map { it.accountId }.toSet(),
        )
        validateParts(parts, kept)

        val free = ids.drop(1).toMutableList()
        val targets = arrayOfNulls<Long>(parts.size)
        targets[0] = ids.first()
        val others = parts.indices.drop(1)
        others.forEach { i -> targets[i] = free.find { payers[it] == parts[i].accountId }?.also(free::remove) }
        others.filter { targets[it] == null }.forEach { i -> targets[i] = free.removeFirstOrNull() }

        old.firstOrNull()?.let { db.paymentDao().untie(it.paymentId) }
        free.forEach { db.operationDao().deleteById(it) }
        val written = parts.mapIndexed { i, part ->
            val target = targets[i] ?: return@mapIndexed insertPart(part, details, kept)
            rewrite(target, part.accountId, part.paidMinor, details, confirmCurrencyChange || i > 0, part.split, kept)
            target
        }
        tie(old.firstOrNull()?.paymentId ?: ids.first(), written, parts)
    }

    private suspend fun insertPart(part: PartWrite, details: OperationDetails, kept: KeptAccounts): Long =
        write(OperationType.EXPENSE, listOf(EntryDraft(part.accountId, -part.paidMinor)), details, openingAccountId = null, part.split, kept)

    private suspend fun tie(paymentId: Long, operationIds: List<Long>, parts: List<PartWrite>) {
        if (parts.size < 2) return
        db.paymentDao().insert(
            parts.mapIndexed { i, part ->
                PaymentPartEntity(operationIds[i], paymentId, part.shareMinor, part.rule.store(), part.rate?.rate?.toPlainString(), part.rate?.date?.toString(), i)
            },
        )
    }

    /** One part is an ordinary expense and has only its rules. */
    private suspend fun validateParts(parts: List<PartWrite>, kept: KeptAccounts) {
        fun fail(message: String): Nothing = throw InvariantViolationException(message)
        if (parts.isEmpty()) fail("A payment needs an account")
        if (parts.any { it.shareMinor <= 0 || it.paidMinor <= 0 }) fail("Parts must be positive")
        if (parts.size == 1) {
            if (parts.single().split?.shares.orEmpty().any { it.billShareMinor != null }) fail("One account pays in the bill's currency")
            return
        }
        if (parts.distinctBy { it.accountId }.size != parts.size) fail("An account can have only one part")
        val accounts = parts.map { db.accountDao().getById(it.accountId) ?: fail("Unknown account ${it.accountId}") }
        accounts.forEach { if (it.type == AccountType.DEBT.name && it.id !in kept.payers) fail("A debt can't pay a part") }
        parts.zip(accounts).forEach { (part, account) ->
            if (account.currencyCode == accounts.first().currencyCode && (part.paidMinor != part.shareMinor || part.rate != null)) {
                fail("A part in the bill's currency is taken as it is")
            }
            val shares = part.split?.shares.orEmpty()
            if (account.currencyCode == accounts.first().currencyCode) {
                if (shares.any { it.billShareMinor != null }) fail("A share in the bill's currency has no other amount in it")
            } else if (shares.any { it.billShareMinor == null || it.billShareMinor <= 0 } || shares.sumOf { it.billShareMinor ?: 0 } > part.shareMinor) {
                fail("The shares of a part must fit in it")
            }
        }
    }

    /**
     * Before the expenses [accountId] paid are deleted: takes them out of their payments. The bill keeps its currency, so
     * when the main account goes, another one with that currency takes its place; without one, or with a single account
     * left, what stays are ordinary expenses. What a schedule created, or what is in an event, stays with one of them.
     */
    suspend fun leavePayments(accountId: Long) = db.withTransaction {
        val dao = db.paymentDao()
        dao.paidBy(accountId).forEach { part ->
            val all = dao.partsOf(part.operationId)
            val currencies = all.associate { it.operationId to db.ledgerEntryDao().entriesOf(it.operationId).first { e -> e.amountMinor < 0 }.currencyCode }
            val left = all.filter { it.operationId != part.operationId }
            val main = left.firstOrNull { currencies[it.operationId] == currencies[all.first().operationId] }
            val next = (main ?: left.first()).operationId
            db.recurringDao().moveOccurrence(part.operationId, next)
            db.eventDao().moveExpense(part.operationId, next)
            if (main == null || left.size == 1) dao.untie(part.paymentId) else dao.setPosition(main.operationId, all.first().position)
        }
    }

    /** Deletes an INCOME, EXPENSE or TRANSFER; of a payment from several accounts, every part. */
    suspend fun deleteOperation(id: Long) = db.withTransaction {
        val op = db.operationDao().getById(id)
            ?: throw InvariantViolationException("Unknown operation $id")
        if (op.type != OperationType.INCOME && op.type != OperationType.EXPENSE && op.type != OperationType.TRANSFER) {
            throw InvariantViolationException("Only INCOME, EXPENSE and TRANSFER operations can be deleted")
        }
        db.paymentDao().partsOf(id).map { it.operationId }.ifEmpty { listOf(id) }.forEach { db.operationDao().deleteById(it) }
    }

    /**
     * Writes a TRANSFER and both of its ledger entries in one transaction. The source entry is
     * `-sentAmountMinor` and the destination entry is `+receivedAmountMinor`, each in the currency
     * of its own account. The two amounts are independent and are never converted.
     */
    suspend fun insertTransfer(
        draft: TransferDraft,
        moveOpeningBalanceBack: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): Long = db.withTransaction {
        if (draft.occurredAt > now) throw FutureDateException(draft.occurredAt, now)
        if (draft.sentAmountMinor <= 0 || draft.receivedAmountMinor <= 0) {
            throw InvariantViolationException("Transfer amounts must be positive")
        }
        insertOperation(
            type = OperationType.TRANSFER,
            occurredAt = draft.occurredAt,
            entries = listOf(
                EntryDraft(draft.sourceAccountId, -draft.sentAmountMinor),
                EntryDraft(draft.destAccountId, draft.receivedAmountMinor),
            ),
            categoryId = draft.categoryId,
            description = draft.description,
            tagIds = draft.tagIds,
            newTagNames = draft.newTagNames,
            moveOpeningBalanceBack = moveOpeningBalanceBack,
            now = now,
        )
    }

    /**
     * Rewrites a TRANSFER. Either side may move to another active account, or stay on its own
     * archived account. A currency change on either side needs [confirmCurrencyChange] (T12).
     */
    suspend fun updateTransfer(
        id: Long,
        draft: TransferDraft,
        moveOpeningBalanceBack: Boolean = false,
        confirmCurrencyChange: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val op = db.operationDao().getById(id)
            ?: throw InvariantViolationException("Unknown operation $id")
        if (op.type != OperationType.TRANSFER) {
            throw InvariantViolationException("Only TRANSFER operations can be updated here")
        }
        if (draft.occurredAt > now) throw FutureDateException(draft.occurredAt, now)
        if (draft.sentAmountMinor <= 0 || draft.receivedAmountMinor <= 0) {
            throw InvariantViolationException("Transfer amounts must be positive")
        }
        if (draft.sourceAccountId == draft.destAccountId) {
            throw InvariantViolationException("Transfer must use two different accounts")
        }

        val oldEntries = db.ledgerEntryDao().entriesOf(id)
        if (oldEntries.size != 2) throw InvariantViolationException("TRANSFER needs exactly 2 ledger entries")
        val oldSource = oldEntries.single { it.amountMinor < 0 }
        val oldDest = oldEntries.single { it.amountMinor > 0 }

        val newSource = db.accountDao().getById(draft.sourceAccountId)
            ?: throw InvariantViolationException("Unknown account ${draft.sourceAccountId}")
        val newDest = db.accountDao().getById(draft.destAccountId)
            ?: throw InvariantViolationException("Unknown account ${draft.destAccountId}")

        // A side may sit on an archived account only when it is that side's own original account.
        listOf(newSource to oldSource, newDest to oldDest).forEach { (account, old) ->
            if (account.status == AccountStatus.ARCHIVED && account.id != old.accountId) {
                throw InvariantViolationException("Cannot move transfer to a different archived account")
            }
        }

        // T12: a currency change on either side needs explicit confirmation.
        listOf(newSource to oldSource, newDest to oldDest).forEach { (account, old) ->
            if (account.currencyCode != old.currencyCode && !confirmCurrencyChange) {
                throw CurrencyChangeNotConfirmedException(old.currencyCode, account.currencyCode)
            }
        }

        enforceOpeningOrder(newSource.id, draft.occurredAt, moveOpeningBalanceBack, now)
        enforceOpeningOrder(newDest.id, draft.occurredAt, moveOpeningBalanceBack, now)

        val newSourceAmount = -draft.sentAmountMinor
        val newDestAmount = draft.receivedAmountMinor

        requireBalancesFit(
            old = oldEntries.map { EntryDraft(it.accountId, it.amountMinor) },
            new = listOf(EntryDraft(newSource.id, newSourceAmount), EntryDraft(newDest.id, newDestAmount)),
        )

        validateCategoryType(OperationType.TRANSFER, draft.categoryId)

        db.operationDao().updateFields(
            id = id,
            occurredAt = draft.occurredAt,
            categoryId = draft.categoryId,
            description = draft.description?.trim()?.takeIf { it.isNotEmpty() },
            updatedAt = now,
        )
        db.ledgerEntryDao().updateEntryById(
            entryId = oldSource.id,
            accountId = newSource.id,
            currencyCode = newSource.currencyCode,
            amountMinor = newSourceAmount,
            occurredAt = draft.occurredAt,
        )
        db.ledgerEntryDao().updateEntryById(
            entryId = oldDest.id,
            accountId = newDest.id,
            currencyCode = newDest.currencyCode,
            amountMinor = newDestAmount,
            occurredAt = draft.occurredAt,
        )

        db.operationTagDao().deleteAllFor(id)
        if (draft.tagIds.isNotEmpty() || draft.newTagNames.isNotEmpty()) {
            resolveAndLinkTags(id, draft.tagIds, draft.newTagNames, now)
        }
    }

    /** Deletes a TRANSFER. Both ledger entries and the tag links cascade with the operation row. */
    suspend fun deleteTransfer(id: Long) = db.withTransaction {
        val op = db.operationDao().getById(id)
            ?: throw InvariantViolationException("Unknown operation $id")
        if (op.type != OperationType.TRANSFER) {
            throw InvariantViolationException("Only TRANSFER operations can be deleted here")
        }
        db.operationDao().deleteById(id)
    }

    suspend fun setTags(
        operationId: Long,
        tagIds: Set<Long>,
        newTagNames: List<String> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val op = db.operationDao().getById(operationId)
            ?: throw InvariantViolationException("Unknown operation $operationId")
        if (op.type == OperationType.OPENING_BALANCE) {
            throw InvariantViolationException("Tags cannot be assigned to an opening balance")
        }
        db.operationTagDao().deleteAllFor(operationId)
        resolveAndLinkTags(operationId, tagIds, newTagNames, now)
    }

    /** Moves the operation and every one of its ledger entries to [occurredAt] together. */
    suspend fun changeOccurredAt(
        operationId: Long,
        occurredAt: Long,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val op = db.operationDao().getById(operationId)
            ?: throw InvariantViolationException("Unknown operation $operationId")
        if (op.type == OperationType.INCOME || op.type == OperationType.EXPENSE) {
            if (occurredAt > now) throw FutureDateException(occurredAt, now)
        }

        if (op.type == OperationType.OPENING_BALANCE) {
            val accountId = op.openingAccountId
                ?: throw InvariantViolationException("Opening balance operation has no openingAccountId")
            val earliestOther = db.ledgerEntryDao().earliestNonOpeningEntryAt(accountId)
            if (earliestOther != null && occurredAt > earliestOther) {
                throw OpeningBalanceOrderException(accountId, occurredAt, earliestOther)
            }
        } else {
            val entries = db.ledgerEntryDao().entriesOf(operationId)
            entries.forEach { e ->
                val openingDate = db.ledgerEntryDao().openingDateOf(e.accountId)
                if (openingDate != null && occurredAt < openingDate) {
                    throw OpeningBalanceOrderException(e.accountId, openingDate, occurredAt)
                }
            }
        }

        db.operationDao().updateOccurredAt(operationId, occurredAt, now)
        db.ledgerEntryDao().updateOccurredAt(operationId, occurredAt)
    }

    suspend fun setOpeningBalance(
        accountId: Long,
        amountMinor: Long?,
        occurredAt: Long,
        now: Long = System.currentTimeMillis(),
    ): Unit = db.withTransaction {
        val openingOp = db.operationDao().openingBalanceOf(accountId)
        if (amountMinor == null || amountMinor == 0L) {
            if (openingOp != null) {
                db.operationDao().deleteById(openingOp.id)
            }
            return@withTransaction
        }

        val earliestOther = db.ledgerEntryDao().earliestNonOpeningEntryAt(accountId)
        if (earliestOther != null && occurredAt > earliestOther) {
            throw OpeningBalanceOrderException(accountId, occurredAt, earliestOther)
        }

        if (openingOp == null) {
            insertOperation(
                type = OperationType.OPENING_BALANCE,
                occurredAt = occurredAt,
                entries = listOf(EntryDraft(accountId, amountMinor)),
                openingAccountId = accountId,
                now = now,
            )
        } else {
            db.ledgerEntryDao().updateAmount(openingOp.id, amountMinor)
            changeOccurredAt(openingOp.id, occurredAt, now)
        }
    }

    suspend fun addTag(operationId: Long, tagId: Long) = db.withTransaction {
        val op = db.operationDao().getById(operationId)
            ?: throw InvariantViolationException("Unknown operation $operationId")
        if (op.type == OperationType.OPENING_BALANCE) {
            throw InvariantViolationException("Tags cannot be assigned to an opening balance")
        }
        db.operationTagDao().insert(OperationTagEntity(operationId, tagId))
    }

    /** Balance of an account. SQLite "integer overflow" is mapped to [MoneyOverflowException]. */
    suspend fun balanceMinor(accountId: Long): Long = try {
        db.ledgerEntryDao().balanceMinor(accountId)
    } catch (e: SQLiteException) {
        if (e.message?.contains("integer overflow", ignoreCase = true) == true) {
            throw MoneyOverflowException("Balance overflow for account $accountId", e)
        }
        throw e
    }

    suspend fun resolveTagIds(
        tagIds: Set<Long>,
        newTagNames: List<String>,
        now: Long,
    ): Set<Long> {
        val existingIds = db.tagDao().getAll().map { it.id }.toSet()
        tagIds.forEach { id ->
            if (id !in existingIds) throw InvariantViolationException("Unknown tag id $id")
        }

        val resolvedIds = tagIds.toMutableSet()
        newTagNames.map { TagNameRules.normalize(it) }.distinct().forEach { name ->
            val error = TagNameRules.validate(name)
            if (error != null) throw InvalidTagNameException(error)
            val key = TagNameRules.key(name)
            val matched = db.tagDao().getAll().find { TagNameRules.key(it.name) == key }
            val id = matched?.id
                ?: db.tagDao().insert(TagEntity(name = name, color = null, createdAt = now))
            resolvedIds.add(id)
        }
        return resolvedIds
    }

    private suspend fun resolveAndLinkTags(
        operationId: Long,
        tagIds: Set<Long>,
        newTagNames: List<String>,
        now: Long,
    ) {
        val resolvedIds = resolveTagIds(tagIds, newTagNames, now)
        resolvedIds.forEach { tagId ->
            db.operationTagDao().insert(OperationTagEntity(operationId, tagId))
        }
    }

    private suspend fun insertEntry(operationId: Long, entry: EntryDraft, occurredAt: Long) {
        val currency = db.accountDao().currencyCodeOf(entry.accountId)
            ?: throw InvariantViolationException("Unknown account ${entry.accountId}")
        db.ledgerEntryDao().insert(
            LedgerEntryEntity(
                operationId = operationId,
                accountId = entry.accountId,
                currencyCode = currency,
                amountMinor = entry.amountMinor,
                occurredAt = occurredAt,
            ),
        )
    }

    /** What the shares add to the debts. */
    private fun SplitWrite?.entries(): List<EntryDraft> = this?.shares.orEmpty().map { EntryDraft(it.accountId, it.recordedMinor) }

    private suspend fun replaceShares(operationId: Long, oldShares: List<LedgerEntryEntity>, split: SplitWrite?, occurredAt: Long) {
        if (oldShares.isNotEmpty()) {
            db.ledgerEntryDao().deleteByIds(oldShares.map { it.id })
            db.splitDao().deleteSplit(operationId)
        }
        if (split != null) {
            split.entries().forEach { insertEntry(operationId, it, occurredAt) }
            insertSplit(operationId, split)
        }
    }

    private suspend fun insertSplit(operationId: Long, split: SplitWrite) {
        db.splitDao().insertSplit(ExpenseSplitEntity(operationId, split.myShareMinor, split.myRule?.store()))
        db.splitDao().insertShares(
            split.shares.mapIndexed { i, share ->
                ExpenseShareEntity(
                    operationId = operationId,
                    accountId = share.accountId,
                    shareMinor = share.shareMinor,
                    rule = share.rule.store(),
                    rate = share.rate?.rate?.toPlainString(),
                    rateDate = share.rate?.date?.toString(),
                    position = i,
                    billShareMinor = share.billShareMinor,
                )
            },
        )
    }

    /** Pre-check of a rewrite: the net change per account, the [old] entries removed, must fit in its balance. */
    private suspend fun requireBalancesFit(old: List<EntryDraft>, new: List<EntryDraft>) {
        val deltas = mutableMapOf<Long, Long>()
        fun addDelta(accountId: Long, amount: Long) {
            deltas[accountId] = try {
                Math.addExact(deltas[accountId] ?: 0L, amount)
            } catch (_: ArithmeticException) {
                throw MoneyOverflowException("Balance overflow for account $accountId")
            }
        }
        old.forEach { addDelta(it.accountId, -it.amountMinor) }
        new.forEach { addDelta(it.accountId, it.amountMinor) }
        deltas.forEach { (accountId, delta) ->
            try {
                Math.addExact(balanceMinor(accountId), delta)
            } catch (_: ArithmeticException) {
                throw MoneyOverflowException("Balance overflow for account $accountId")
            }
        }
    }

    /**
     * The shares of an expense paid by [payer]. [oldPayerIds] and [oldShareIds] are the accounts the split already had:
     * those may since have been archived or changed their type.
     */
    private suspend fun validateSplit(
        type: OperationType,
        payer: EntryDraft,
        split: SplitWrite,
        oldPayerIds: Set<Long> = emptySet(),
        oldShareIds: Set<Long> = emptySet(),
    ) {
        fun fail(message: String): Nothing = throw InvariantViolationException(message)
        if (type != OperationType.EXPENSE) fail("Only an expense can be shared")
        if (split.shares.isEmpty()) fail("A shared expense needs at least one share")
        if (split.shares.distinctBy { it.accountId }.size != split.shares.size) fail("A person can have only one share")
        if (split.shares.any { it.shareMinor <= 0 || it.recordedMinor <= 0 }) fail("Shares must be positive")
        if (split.myShareMinor < 0 || split.myShareMinor + split.shares.sumOf { it.shareMinor } != -payer.amountMinor) {
            fail("The shares must add up to the expense")
        }
        val payerAccount = db.accountDao().getById(payer.accountId) ?: fail("Unknown account ${payer.accountId}")
        if (payerAccount.type == AccountType.DEBT.name && payer.accountId !in oldPayerIds) fail("An expense paid from a debt can't be shared")
        split.shares.forEach { share ->
            val account = db.accountDao().getById(share.accountId) ?: fail("Unknown account ${share.accountId}")
            if (account.id == payer.accountId) fail("The paying account can't have a share")
            if (account.id !in oldShareIds) {
                if (account.type != AccountType.DEBT.name) fail("Only a debt can have a share")
                if (account.status == AccountStatus.ARCHIVED) fail("Account ${account.id} is archived")
            }
            // On a part of a payment in another currency than the bill, the debt gets what its share of the bill is worth.
            val converted = share.billShareMinor != null
            if (!converted && account.currencyCode == payerAccount.currencyCode && (share.recordedMinor != share.shareMinor || share.rate != null)) {
                fail("A share in the same currency is recorded as it is")
            }
        }
    }

    private suspend fun enforceOpeningOrder(
        accountId: Long,
        occurredAt: Long,
        moveOpeningBalanceBack: Boolean,
        now: Long,
    ) {
        val openingDate = db.ledgerEntryDao().openingDateOf(accountId)
        if (openingDate != null && occurredAt < openingDate) {
            if (moveOpeningBalanceBack) {
                val startOfLocalDay = OpeningDatePolicy(ZoneId.systemDefault()).startOfDay(occurredAt)
                val openingOp = db.operationDao().openingBalanceOf(accountId)
                if (openingOp != null) {
                    db.operationDao().updateOccurredAt(openingOp.id, startOfLocalDay, now)
                    db.ledgerEntryDao().updateOccurredAt(openingOp.id, startOfLocalDay)
                }
            } else {
                throw OpeningBalanceOrderException(accountId, openingDate, occurredAt)
            }
        }
    }

    private suspend fun validateCategoryType(type: OperationType, categoryId: Long?) {
        if (categoryId != null) {
            val category = db.categoryDao().getById(categoryId)
                ?: throw InvariantViolationException("Unknown category $categoryId")
            val expected = when (type) {
                OperationType.INCOME -> CategoryType.INCOME
                OperationType.EXPENSE -> CategoryType.EXPENSE
                OperationType.TRANSFER -> CategoryType.TRANSFER
                OperationType.OPENING_BALANCE -> null
            }
            if (category.type != expected) {
                throw InvariantViolationException("Category type does not match operation type")
            }
        }
    }

    private suspend fun validate(
        type: OperationType,
        entries: List<EntryDraft>,
        categoryId: Long?,
        openingAccountId: Long?,
    ) {
        if (type != OperationType.OPENING_BALANCE && openingAccountId != null) {
            throw InvariantViolationException("opening_account_id is only for OPENING_BALANCE")
        }
        when (type) {
            OperationType.INCOME -> {
                requireEntries(entries, 1, type)
                if (entries.single().amountMinor <= 0) {
                    throw InvariantViolationException("Income entry must be positive")
                }
            }
            OperationType.EXPENSE -> {
                requireEntries(entries, 1, type)
                if (entries.single().amountMinor >= 0) {
                    throw InvariantViolationException("Expense entry must be negative")
                }
            }
            OperationType.TRANSFER -> {
                requireEntries(entries, 2, type)
                if (entries[0].accountId == entries[1].accountId) {
                    throw InvariantViolationException("Transfer must use two different accounts")
                }
                if (entries.any { it.amountMinor == 0L } ||
                    (entries[0].amountMinor > 0) == (entries[1].amountMinor > 0)
                ) {
                    throw InvariantViolationException("Transfer needs one negative and one positive entry")
                }
            }
            OperationType.OPENING_BALANCE -> {
                requireEntries(entries, 1, type)
                val entry = entries.single()
                if (openingAccountId == null) {
                    throw InvariantViolationException("Opening balance requires opening_account_id")
                }
                if (entry.accountId != openingAccountId) {
                    throw InvariantViolationException("Opening balance entry must be on opening_account_id")
                }
                if (entry.amountMinor == 0L) {
                    throw InvariantViolationException("Opening balance must be non-zero")
                }
                if (categoryId != null) {
                    throw InvariantViolationException("Opening balance has no category")
                }
            }
        }
        validateCategoryType(type, categoryId)
    }

    private fun requireEntries(entries: List<EntryDraft>, count: Int, type: OperationType) {
        if (entries.size != count) {
            throw InvariantViolationException("$type needs exactly $count ledger entries")
        }
    }
}
