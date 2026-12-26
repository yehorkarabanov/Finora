package com.yehor.finora.data.repo

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.yehor.finora.data.db.ExpenseShareEntity
import com.yehor.finora.data.db.ExpenseSplitEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.LedgerEntryEntity
import com.yehor.finora.data.db.OperationWithDetails
import com.yehor.finora.data.db.PartWithPayment
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.operation.SortFactors
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.operation.joinedPayment
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.shareRuleOf
import com.yehor.finora.domain.tag.Tag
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
     * result.
     */
    fun observePage(
        filter: TransactionFilter,
        sort: TransactionSort,
    ): Flow<PagingData<TransactionItem>> =
        combine(categoryRepository.observeAll(), observeAccounts()) { cats, accounts -> cats to accounts }
            .flatMapLatest { (cats, accounts) ->
                val tree = CategoryTree(cats)
                val accountMap = accounts.associateBy { it.id }
                val catMap = cats.associateBy { it.id }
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
                        pagingSourceFactory = { db.operationDao().page(query) },
                    ).flow.map { pagingData ->
                        pagingData.map { mapToItem(it, accountMap, catMap, tree) }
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
                val tree = CategoryTree(cats)
                val accountMap = accounts.associateBy { it.id }
                val catMap = cats.associateBy { it.id }
                val scopeCurrency = FilterScope.scopeCurrency(filter, accounts)
                val query = TransactionQuery.build(
                    filter = filter,
                    sort = TransactionSort.DATE_DESC,
                    categoryClosure = categoryClosure(filter, tree),
                    scopeCurrency = scopeCurrency?.code,
                    limit = limit,
                )
                db.operationDao().listWithDetails(query).map { list ->
                    list.take(limit).map { mapToItem(it, accountMap, catMap, tree) }
                }
            }

    fun observeTransaction(id: Long): Flow<TransactionItem?> =
        combine(
            db.operationDao().observeWithDetails(id),
            observeAccounts(),
            categoryRepository.observeAll(),
        ) { details, accounts, cats ->
            if (details == null) return@combine null
            mapToItem(details, accounts.associateBy { it.id }, cats.associateBy { it.id }, CategoryTree(cats))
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

    /** What a CSV export of [filter] would contain: row count, date span and currencies. */
    suspend fun exportSummary(filter: TransactionFilter): ExportSummary {
        val tree = CategoryTree(categoryRepository.observeAll().first())
        val closure = categoryClosure(filter, tree)
        val span = db.operationDao().exportSpan(TransactionQuery.buildExportSpan(filter, closure))
        if (span.count == 0) return ExportSummary.EMPTY
        val currencies = db.operationDao().exportCurrencies(TransactionQuery.buildExportCurrencies(filter, closure))
        return ExportSummary(span.count, span.firstAt, span.lastAt, currencies)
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
    ) {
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

    suspend fun delete(id: Long) = operationRepository.deleteOperation(id)

    private fun categoryClosure(filter: TransactionFilter, tree: CategoryTree): Set<Long> =
        FilterScope.categoryClosure(filter, tree)

    private fun mapToItem(
        details: OperationWithDetails,
        accountMap: Map<Long, Account>,
        catMap: Map<Long, Category>,
        tree: CategoryTree,
    ): TransactionItem {
        val op = details.operation
        val category = op.categoryId?.let { catMap[it] }
        val categoryPath = if (category != null) tree.ancestorsOf(category.id) + category else emptyList()
        val tags = details.tags
            .map { Tag(it.id, it.name, it.color, it.createdAt) }
            .sortedBy { it.name.lowercase() }
        val entries = details.entries.sortedBy { it.id }.map { mapToEntry(it, accountMap) }
        val item = TransactionItem(
            id = op.id,
            type = op.type,
            occurredAt = op.occurredAt,
            description = op.description,
            category = category,
            categoryPath = categoryPath,
            tags = tags,
            entries = entries,
            createdAt = op.createdAt,
            updatedAt = op.updatedAt,
            recurringScheduleId = details.occurrences.firstOrNull()?.scheduleId,
        )
        val payment = details.part ?: return if (details.split == null) item else item.copy(split = mapToSplit(entries, details.split, details.shares))
        return item.copy(recurringScheduleId = payment.parts.firstNotNullOfOrNull { it.occurrences.firstOrNull() }?.scheduleId)
            .joinedPayment(payment.part.paymentId, mapToParts(payment, accountMap))
    }

    private fun mapToParts(payment: PartWithPayment, accountMap: Map<Long, Account>): List<PaymentPart> {
        val sorted = payment.parts.sortedBy { it.part.position }
        val entries = sorted.map { part -> part.entries.sortedBy { it.id }.map { mapToEntry(it, accountMap) } }
        fun paidIn(part: List<TransactionEntryView>) = part.first { it.money.amountMinor < 0 }
        val currency = paidIn(entries.first()).account.currency
        val bill = Money(sorted.sumOf { it.part.shareMinor }, currency)
        return sorted.mapIndexed { i, details ->
            val paid = paidIn(entries[i])
            val row = details.part
            val share = Money(row.shareMinor, currency)
            PaymentPart(
                operationId = row.operationId,
                account = paid.account,
                share = share,
                paid = -paid.money,
                rule = shareRuleOf(row.rule, share, bill),
                rate = mapToRate(currency, row.rate, row.rateDate),
                split = details.split?.let { mapToSplit(entries[i], it, details.shares, bill = currency) },
            )
        }
    }

    private fun mapToEntry(entry: LedgerEntryEntity, accountMap: Map<Long, Account>): TransactionEntryView {
        val account = accountMap[entry.accountId] ?: Account(
            id = entry.accountId,
            name = "?",
            currency = CurrencyRegistry.get(entry.currencyCode),
            type = AccountType.OTHER,
            icon = null,
            color = null,
            description = null,
            status = AccountStatus.ACTIVE,
            createdAt = 0L,
        )
        return TransactionEntryView(account = account, money = Money(entry.amountMinor, account.currency))
    }

    /** The saved rate of an amount that was converted from [from]; null for a typed one. */
    private fun mapToRate(from: Currency, rate: String?, date: String?): Recorded.AtRate? {
        val value = rate?.toBigDecimalOrNull() ?: return null
        return runCatching { LocalDate.parse(date) }.getOrNull()?.let { Recorded.AtRate(from, value, it) }
    }

    /**
     * The shares written on one expense, whose [entries] are the paying account's and the debts'; [bill] is the currency of
     * the payment it is a part of. Once it is on its own, what was converted from another bill's currency counts as typed.
     */
    private fun mapToSplit(entries: List<TransactionEntryView>, split: ExpenseSplitEntity, shares: List<ExpenseShareEntity>, bill: Currency? = null): ExpenseSplit {
        val total = -entries.first { it.money.amountMinor < 0 }.money
        val mine = Money(split.myShareMinor, total.currency)
        val debts = entries.filter { it.money.amountMinor > 0 }.associateBy { it.account.id }
        return ExpenseSplit(
            total = total,
            mine = mine,
            myRule = split.myRule?.let { shareRuleOf(it, mine, total) },
            shares = shares.sortedBy { it.position }.mapNotNull { row ->
                val debt = debts[row.accountId] ?: return@mapNotNull null
                val share = Money(row.shareMinor, total.currency)
                ExpenseShare(
                    account = debt.account,
                    share = share,
                    recorded = debt.money,
                    rule = shareRuleOf(row.rule, share, total),
                    rate = if (row.billShareMinor != null && bill == null) null else mapToRate(bill ?: total.currency, row.rate, row.rateDate),
                    billShare = if (bill == null || bill == total.currency) null else row.billShareMinor?.let { Money(it, bill) },
                )
            },
        )
    }
}
