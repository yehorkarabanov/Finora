package com.yehor.finora.data.repo

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.operation.SortFactors
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.operation.exportedEntry
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.split.ShareRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TransactionRepository @Inject constructor(
    private val db: FinoraDatabase,
    private val operationRepository: OperationRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val rateRepository: RateRepository,
    private val settingsRepository: SettingsRepository,
    private val eventRepository: EventRepository,
) {

    /** Date of the earliest operation (opening balances included), or null when there is no data. */
    fun observeFirstDate(): Flow<LocalDate?> =
        db.operationDao().observeEarliestOccurredAt().map(::millisToDate).distinctUntilChanged()

    /** Date of the earliest entry of [accountId] (opening balance included), or null when it has none. */
    fun observeAccountFirstDate(accountId: Long): Flow<LocalDate?> =
        db.ledgerEntryDao().observeEarliestOccurredAt(accountId).map(::millisToDate).distinctUntilChanged()

    private fun millisToDate(millis: Long?): LocalDate? =
        millis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }

    /** Account definitions without balances, so a balance change does not rebuild the lists. */
    private fun observeAccounts(): Flow<List<Account>> =
        accountRepository.observeAll()
            .map { list -> list.map { it.account } }
            .distinctUntilChanged()

    /**
     * A new [Pager] is created only when accounts or categories change, and for a mixed-currency
     * amount sort when rates or the display currency change. Callers should apply `cachedIn` on the
     * result. The list begins [start] rows from its first one, and loads both ways from there.
     */
    fun observePage(
        filter: TransactionFilter,
        sort: TransactionSort,
        start: Int? = null,
    ): Flow<PagingData<TransactionItem>> =
        combine(categoryRepository.observeAll(), observeAccounts()) { cats, accounts -> cats to accounts }
            .flatMapLatest { (cats, accounts) ->
                val items = TransactionItems(accounts, cats)
                val tree = items.tree
                val scopeCurrency = FilterScope.scopeCurrency(filter, accounts)
                val closure = categoryClosure(filter, tree)
                sortFactors(sort, scopeCurrency, accounts).flatMapLatest { factors ->
                    val query = TransactionQuery.build(
                        filter = filter,
                        sort = sort,
                        categoryClosure = closure,
                        scopeCurrency = scopeCurrency?.code,
                        sortFactors = factors,
                    )
                    Pager(
                        config = PagingConfig(pageSize = 50, enablePlaceholders = false),
                        initialKey = start,
                        pagingSourceFactory = { db.operationDao().page(query) },
                    ).flow.map { pagingData ->
                        pagingData.map(items::of)
                    }
                }
            }

    /**
     * Factors for ordering by converted amount, or a single null when the sort does not need them.
     * Every account currency counts (archived included), so both legs of a transfer to an account
     * outside the filter are covered.
     */
    private fun sortFactors(
        sort: TransactionSort,
        scopeCurrency: Currency?,
        accounts: List<Account>,
    ): Flow<Map<String, Double>?> {
        if (!SortFactors.needed(sort, scopeCurrency)) return flowOf(null)
        val currencies = accounts.map { it.currency }.toSet()
        return combine(
            rateRepository.observeTable(),
            settingsRepository.displayCurrency.map { it.currency }.distinctUntilChanged(),
        ) { table, display -> SortFactors.build(currencies, display, table) }
            .distinctUntilChanged()
    }

    fun observeRecent(filter: TransactionFilter, limit: Int): Flow<List<TransactionItem>> =
        combine(categoryRepository.observeAll(), observeAccounts()) { cats, accounts -> cats to accounts }
            .flatMapLatest { (cats, accounts) ->
                val items = TransactionItems(accounts, cats)
                val tree = items.tree
                val scopeCurrency = FilterScope.scopeCurrency(filter, accounts)
                val query = TransactionQuery.build(
                    filter = filter,
                    sort = TransactionSort.DATE_DESC,
                    categoryClosure = categoryClosure(filter, tree),
                    scopeCurrency = scopeCurrency?.code,
                    limit = limit,
                )
                db.operationDao().listWithDetails(query).map { list ->
                    list.take(limit).map(items::of)
                }
            }

    fun observeTransaction(id: Long): Flow<TransactionItem?> =
        combine(
            db.operationDao().observeWithDetails(id),
            observeAccounts(),
            categoryRepository.observeAll(),
        ) { details, accounts, cats ->
            details?.let(TransactionItems(accounts, cats)::of)
        }

    suspend fun summarize(filter: TransactionFilter): List<CurrencySummary> {
        val tree = CategoryTree(categoryRepository.observeAll().first())
        val query = TransactionQuery.buildSummary(filter, categoryClosure(filter, tree))
        return db.operationDao().summarize(query).map { row ->
            val currency = CurrencyRegistry.findOrNull(row.currencyCode)
                ?: throw InvariantViolationException("Unknown currency ${row.currencyCode}")
            CurrencySummary(
                currency = currency,
                income = Money(row.incomeMinor, currency),
                expense = Money(row.expenseMinor, currency),
                operationCount = row.operationCount,
                paidForOthers = Money(row.paidForOthersMinor, currency),
                paidForDebts = Money(row.paidForDebtsMinor, currency),
            )
        }
    }

    suspend fun count(filter: TransactionFilter): Int {
        val tree = CategoryTree(categoryRepository.observeAll().first())
        val query = TransactionQuery.buildCount(filter, categoryClosure(filter, tree))
        return db.operationDao().count(query)
    }

    /** The days of the last operation that [filter] lists before [day] and of the first one from then on. */
    suspend fun daysAround(filter: TransactionFilter, day: LocalDate): Pair<LocalDate?, LocalDate?> {
        val tree = CategoryTree(categoryRepository.observeAll().first())
        val start = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val row = db.operationDao().around(TransactionQuery.buildAround(filter, categoryClosure(filter, tree), start))
        return millisToDate(row.lastBefore) to millisToDate(row.firstFrom)
    }

    /** How many rows a list of [filter] by date has before the first one of [day]. */
    suspend fun rowsBefore(filter: TransactionFilter, sort: TransactionSort, day: LocalDate): Int {
        fun start(of: LocalDate) = of.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return count(
            if (sort == TransactionSort.DATE_ASC) {
                filter.copy(toExclusive = minOf(start(day), filter.toExclusive ?: Long.MAX_VALUE))
            } else {
                filter.copy(from = maxOf(start(day.plusDays(1)), filter.from ?: Long.MIN_VALUE))
            },
        )
    }

    /** What a CSV export of [filter] would contain: row count, date span, currencies and how the file begins. */
    suspend fun exportSummary(filter: TransactionFilter): ExportSummary {
        val tree = CategoryTree(categoryRepository.observeAll().first())
        val closure = categoryClosure(filter, tree)
        val span = db.operationDao().exportSpan(TransactionQuery.buildExportSpan(filter, closure))
        if (span.count == 0) return ExportSummary.EMPTY
        val currencies = db.operationDao().exportCurrencies(TransactionQuery.buildExportCurrencies(filter, closure))
        val first = db.operationDao().listWithDetails(TransactionQuery.buildExportPage(filter, closure, after = null, ExportSummary.SHOWN_LINES)).first()
        val lines = first.map { (operation, entries) ->
            val entry = entries.sortedBy { it.id }.exportedEntry(operation.type) { it.amountMinor }
            ExportLine(
                operation.type,
                operation.occurredAt,
                operation.categoryId?.let(tree::category)?.name,
                entry?.let { Money(it.amountMinor, CurrencyRegistry.get(it.currencyCode)) },
            )
        }
        return ExportSummary(span.count, span.firstAt, span.lastAt, currencies, lines)
    }

    /** [summarize] again whenever operations, ledger entries, tags or categories change. */
    fun observeSummary(filter: TransactionFilter): Flow<List<CurrencySummary>> =
        combine(
            db.invalidationTracker.createFlow("operation", "ledger_entry", "operation_tag"),
            categoryRepository.observeAll(),
        ) { _, _ -> summarize(filter) }

    suspend fun recentCategoryIds(kind: TransactionKind, limit: Int = 5): List<Long> {
        val type = if (kind == TransactionKind.INCOME) OperationType.INCOME else OperationType.EXPENSE
        return db.operationDao().recentCategoryIds(type, limit)
    }

    suspend fun defaultAccountId(): Long? = db.operationDao().latestAccountId()

    /** Incomes and expenses from [from] until [to] to compare a payment with. */
    fun observeRecorded(from: Long, to: Long): Flow<List<RecordedAmount>> = db.operationDao().observeRecorded(from, to).map { rows ->
        rows.map { row ->
            val currency = CurrencyRegistry.get(row.currencyCode)
            RecordedAmount(
                operationId = row.id,
                kind = if (row.type == OperationType.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE,
                amounts = listOfNotNull(row.amountMinor, row.billMinor).map { Money(it, currency) }.toSet(),
                occurredAt = row.occurredAt,
                note = row.description,
            )
        }
    }

    fun observeLastRepeatable(): Flow<RepeatSource?> =
        db.operationDao().observeLastRepeatable()
            .map { row -> row?.let { RepeatSource(it.id, it.type) } }
            .distinctUntilChanged()

    suspend fun create(draft: TransactionDraft, moveOpeningBalanceBack: Boolean = false): Long {
        if (draft.categoryId == null) {
            throw InvariantViolationException("Category is required when creating a transaction")
        }
        val type = if (draft.kind == TransactionKind.INCOME) OperationType.INCOME else OperationType.EXPENSE
        if (draft.parts.isNotEmpty()) {
            return operationRepository.insertPayment(draft.parts, draft.details(moveOpeningBalanceBack))
        }
        val signedAmount = if (draft.kind == TransactionKind.INCOME) draft.amountMinor else -draft.amountMinor
        return operationRepository.insertOperation(
            type = type,
            occurredAt = draft.occurredAt,
            entries = listOf(EntryDraft(draft.accountId, signedAmount)),
            categoryId = draft.categoryId,
            description = draft.description,
            tagIds = draft.tagIds,
            newTagNames = draft.newTagNames,
            split = draft.split,
            moveOpeningBalanceBack = moveOpeningBalanceBack,
        )
    }

    suspend fun update(
        id: Long,
        draft: TransactionDraft,
        moveOpeningBalanceBack: Boolean = false,
        confirmCurrencyChange: Boolean = false,
    ) = eventRepository.following(id) { write(id, draft, moveOpeningBalanceBack, confirmCurrencyChange) }

    private suspend fun write(id: Long, draft: TransactionDraft, moveOpeningBalanceBack: Boolean, confirmCurrencyChange: Boolean) {
        if (draft.parts.isNotEmpty() || operationRepository.isPart(id)) {
            val parts = draft.parts.ifEmpty { listOf(PartWrite(draft.accountId, draft.amountMinor, draft.amountMinor, ShareRule.Equal, null, draft.split)) }
            operationRepository.updatePayment(id, parts, draft.details(moveOpeningBalanceBack), confirmCurrencyChange)
            return
        }
        operationRepository.updateOperation(
            id = id,
            accountId = draft.accountId,
            amountMinor = draft.amountMinor,
            categoryId = draft.categoryId,
            occurredAt = draft.occurredAt,
            description = draft.description,
            tagIds = draft.tagIds,
            newTagNames = draft.newTagNames,
            split = draft.split,
            moveOpeningBalanceBack = moveOpeningBalanceBack,
            confirmCurrencyChange = confirmCurrencyChange,
        )
    }

    private fun TransactionDraft.details(moveOpeningBalanceBack: Boolean) =
        OperationDetails(occurredAt, categoryId, description, tagIds, newTagNames, moveOpeningBalanceBack)

    suspend fun delete(id: Long) = eventRepository.following(id) { operationRepository.deleteOperation(id) }

    private fun categoryClosure(filter: TransactionFilter, tree: CategoryTree): Set<Long> =
        FilterScope.categoryClosure(filter, tree)
}
