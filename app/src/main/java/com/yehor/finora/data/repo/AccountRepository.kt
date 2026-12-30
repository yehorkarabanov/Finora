package com.yehor.finora.data.repo

import androidx.room.withTransaction
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.AppSettingEntity
import com.yehor.finora.data.db.CurrencySumRow
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDeletion
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountUsage
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.OpeningBalance
import com.yehor.finora.domain.account.OpeningDatePolicy
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.CurrencyUsage
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class AccountRepository @Inject constructor(
    private val db: FinoraDatabase,
    private val operationRepo: OperationRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {

    private fun AccountEntity.toDomain(): Account = Account(
        id = id,
        name = name,
        currency = CurrencyRegistry.get(currencyCode),
        type = AccountType.fromStorage(type),
        icon = icon,
        color = color,
        description = description,
        status = status,
        createdAt = createdAt,
    )

    /** One upstream per process: later subscribers replay the latest list without running SQL. */
    private val all: Flow<List<AccountWithBalance>> = buildAll()
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    fun observeAll(): Flow<List<AccountWithBalance>> = all

    /** One-shot read straight from the DAO (no shared replay, so never stale). In the user's order (position, then id). */
    suspend fun getAccounts(): List<Account> =
        db.accountDao().observeAll().first().map { it.toDomain() }

    private fun buildAll(): Flow<List<AccountWithBalance>> {
        return db.accountDao().observeWithBalance()
            .map { rows ->
                rows.map { row ->
                    val currency = CurrencyRegistry.get(row.account.currencyCode)
                    val balance = try {
                        Balance.Value(Money(row.balanceMinor, currency))
                    } catch (e: MoneyOverflowException) {
                        Balance.Overflow
                    }
                    AccountWithBalance(row.account.toDomain(), balance, row.hasEntries)
                }
            }
            .catch { e ->
                if (e is android.database.sqlite.SQLiteException && e.message?.contains("integer overflow", ignoreCase = true) == true) {
                    emitAll(observeAllFallback())
                } else {
                    throw e
                }
            }
    }

    private fun observeAllFallback(): Flow<List<AccountWithBalance>> {
        return db.accountDao().observeAll().flatMapLatest { accounts ->
            flow {
                val list = accounts.map { entity ->
                    val currency = CurrencyRegistry.get(entity.currencyCode)
                    val balance = try {
                        Balance.Value(Money(operationRepo.balanceMinor(entity.id), currency))
                    } catch (e: MoneyOverflowException) {
                        Balance.Overflow
                    }
                    AccountWithBalance(entity.toDomain(), balance, db.ledgerEntryDao().hasEntries(entity.id))
                }
                emit(list)
            }
        }
    }

    /** Currencies of existing accounts with the time each was last used, newest first. */
    fun observeCurrencyUsage(): Flow<List<CurrencyUsage>> =
        db.accountDao().observeCurrencyUsage()
            .map { rows -> rows.map { CurrencyUsage(it.currencyCode, it.lastUsed) } }
            .distinctUntilChanged()

    /** The owner's order of the account groups. */
    fun observeGroupOrder(): Flow<List<AccountGroup>> =
        db.appSettingDao().observe(KEY_GROUP_ORDER).map { AccountGroup.orderOf(it) }.distinctUntilChanged()

    /** How account lists are drawn; changes only with the group order or when a debt is settled or comes back. */
    fun observeLayout(): Flow<AccountLayout> =
        combine(observeGroupOrder(), observeAll()) { order, accounts ->
            AccountLayout(order, accounts.filter { it.settled }.mapTo(HashSet()) { it.account.id }, accounts.associate { it.account.id to it.balance })
        }.distinctUntilChanged()

    /** How often each debt was used, by account id; "recent" is the 30 days before [now]. */
    fun observeDebtUsage(now: Long = System.currentTimeMillis()): Flow<Map<Long, AccountUsage>> =
        db.accountDao().observeDebtUsage(since = now - RECENT_USE_MS)
            .map { rows -> rows.associate { it.accountId to AccountUsage(it.recentCount, it.totalCount, it.lastUsed) } }
            .distinctUntilChanged()

    fun observe(id: Long): Flow<AccountDetail?> {
        return combine(
            db.accountDao().observeById(id),
            db.operationDao().observeAll(),
        ) { entity, _ -> entity }.flatMapLatest { entity ->
            flow {
                if (entity == null) {
                    emit(null)
                } else {
                    val currency = CurrencyRegistry.get(entity.currencyCode)
                    val balance = try {
                        Balance.Value(Money(operationRepo.balanceMinor(entity.id), currency))
                    } catch (e: MoneyOverflowException) {
                        Balance.Overflow
                    }

                    val openingOp = db.operationDao().openingBalanceOf(entity.id)
                    val openingBalance = if (openingOp != null) {
                        val entries = db.ledgerEntryDao().entriesOf(openingOp.id)
                        val entry = entries.firstOrNull()
                        if (entry != null) {
                            OpeningBalance(
                                operationId = openingOp.id,
                                money = Money(entry.amountMinor, currency),
                                occurredAt = openingOp.occurredAt,
                            )
                        } else null
                    } else null

                    val earliestOther = db.ledgerEntryDao().earliestNonOpeningEntryAt(entity.id)
                    emit(
                        AccountDetail(
                            account = entity.toDomain(),
                            balance = balance,
                            openingBalance = openingBalance,
                            earliestOtherEntryAt = earliestOther,
                        ),
                    )
                }
            }
        }
    }

    suspend fun create(
        name: String,
        currencyCode: String,
        type: String,
        icon: String?,
        color: Long?,
        description: String?,
        openingMinor: Long?,
        openingDate: Long?,
        now: Long = System.currentTimeMillis(),
    ): Long = db.withTransaction {
        val accountId = db.accountDao().insert(
            AccountEntity(
                name = name,
                currencyCode = currencyCode,
                type = type,
                icon = icon,
                color = color,
                description = description,
                status = AccountStatus.ACTIVE,
                createdAt = now,
                position = db.accountDao().nextPosition(),
            ),
        )
        if (openingMinor != null && openingMinor != 0L) {
            val opDate = openingDate ?: OpeningDatePolicy(ZoneId.systemDefault()).startOfDay(now)
            operationRepo.setOpeningBalance(accountId, openingMinor, opDate, now)
        }
        accountId
    }

    /**
     * Creates [debts] and runs [write] in one transaction: a refused write leaves no debt behind. `resolve` turns the
     * temporary id of a new debt into the stored one and returns any other id as it is.
     */
    suspend fun <T> withNewDebts(
        debts: List<NewDebt>,
        now: Long = System.currentTimeMillis(),
        write: suspend (resolve: (Long) -> Long) -> T,
    ): T = db.withTransaction {
        val stored = debts.associate { it.id to createDebt(it.name, it.currency, it.color, now) }
        write { id -> stored[id] ?: id }
    }

    /** The debt of a person who so far was only a name. */
    suspend fun createDebt(name: String, currency: Currency, color: Long, now: Long = System.currentTimeMillis()): Long = create(
        name = name,
        currencyCode = currency.code,
        type = AccountType.DEBT.name,
        icon = DEBT_ICON,
        color = color,
        description = null,
        openingMinor = null,
        openingDate = null,
        now = now,
    )

    suspend fun update(
        id: Long,
        name: String,
        type: String,
        icon: String?,
        color: Long?,
        description: String?,
    ) {
        db.accountDao().updateDetails(id, name, type, icon, color, description)
    }

    /**
     * Edit form save: details and the opening balance in one transaction. [openingMinor] null or 0
     * removes the opening balance. Throws [OpeningBalanceOrderException] for a date after the
     * earliest other entry, and rejects adding a new opening balance to an archived account.
     */
    suspend fun updateWithOpeningBalance(
        id: Long,
        name: String,
        type: String,
        icon: String?,
        color: Long?,
        description: String?,
        openingMinor: Long?,
        openingDate: Long,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        update(id, name, type, icon, color, description)
        operationRepo.setOpeningBalance(id, openingMinor, openingDate, now)
    }

    suspend fun scheduleCount(id: Long): Int = db.recurringDao().scheduleCountForAccount(id)

    /**
     * Saves the user's order of the active accounts and of the groups together, in the application scope, so leaving
     * the screen cannot cancel it.
     */
    fun saveOrder(activeIds: List<Long>, groupOrder: List<AccountGroup>): Job = appScope.launch {
        db.withTransaction {
            db.accountDao().updatePositions(activeIds)
            db.appSettingDao().upsert(AppSettingEntity(KEY_GROUP_ORDER, AccountGroup.store(groupOrder), System.currentTimeMillis()))
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val status = if (archived) AccountStatus.ARCHIVED else AccountStatus.ACTIVE
        db.accountDao().setStatus(id, status)
    }

    /** What [delete] would do. */
    suspend fun deletionOf(id: Long): AccountDeletion = db.withTransaction {
        val accounts = getAccounts().associateBy { it.id }
        val counts = db.operationDao().deletedByAccount(id)
        fun sum(rows: List<CurrencySumRow>) = rows.map { Money(it.totalMinor, CurrencyRegistry.get(it.currencyCode)) }
        AccountDeletion(
            keptExpenses = db.splitDao().shareCount(id),
            sharesToMe = sum(db.splitDao().shareSums(id)),
            deletedTransfers = counts.filter { it.type == OperationType.TRANSFER }.sumOf { it.operations },
            deletedOther = counts.filter { it.type != OperationType.TRANSFER }.sumOf { it.operations - it.parts },
            deletedParts = counts.sumOf { it.parts },
            deletedSplits = counts.sumOf { it.splits },
            balanceChanges = db.operationDao().balancesLostWithAccount(id)
                .filter { it.totalMinor != 0L }
                .mapNotNull { row -> accounts[row.accountId]?.let { BalanceChange(it, Money(-row.totalMinor, it.currency)) } }
                .sortedBy { accounts.keys.indexOf(it.account.id) },
        )
    }

    /**
     * Deletes the account together with its transactions and its opening balance. A transfer touching the account is
     * deleted as a whole, so the other account loses that entry too, and so is an expense it paid, shares included. An
     * expense where the account only has a share stays: the share becomes mine. Of a payment from several accounts only
     * its part goes. In an event the person stays as a name, and someone else's purchase that lost its expense this way
     * has to be split again.
     */
    suspend fun delete(id: Long) = db.withTransaction {
        db.recurringDao().deleteForAccount(id)
        val now = System.currentTimeMillis()
        db.splitDao().touchExpensesSharedWith(id, now)
        db.splitDao().takeOverShares(id)
        db.splitDao().deleteShareEntries(id)
        db.splitDao().deleteShares(id)
        db.eventDao().keepEmptiedSplits()
        db.splitDao().deleteEmptySplits()
        db.eventDao().keepNameOf(id)
        operationRepo.leavePayments(id)
        db.operationDao().deleteAllTouchingAccount(id)
        db.accountDao().deleteById(id)
    }

    companion object {
        const val KEY_GROUP_ORDER = "account_group_order"
        private const val RECENT_USE_MS = 30L * 24 * 60 * 60 * 1000
    }
}
