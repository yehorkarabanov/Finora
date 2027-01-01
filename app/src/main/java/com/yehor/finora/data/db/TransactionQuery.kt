package com.yehor.finora.data.db

import androidx.sqlite.db.SimpleSQLiteQuery
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.tag.TagMatchMode

object TransactionQuery {

    fun build(
        filter: TransactionFilter,
        sort: TransactionSort,
        categoryClosure: Set<Long>,
        scopeCurrency: String? = filter.amount?.currency?.code,
        limit: Int? = null,
        sortFactors: Map<String, Double>? = null,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, scopeCurrency, args) + PaymentSql.listedOnce(filter.accountIds, args)
        val whereSql = where(whereClauses)

        val orderSql = when (sort) {
            TransactionSort.DATE_DESC -> "ORDER BY o.occurred_at DESC, o.id DESC"
            TransactionSort.DATE_ASC -> "ORDER BY o.occurred_at ASC, o.id ASC"
            TransactionSort.AMOUNT_DESC -> amountOrderSql("DESC", filter.accountIds, scopeCurrency, sortFactors, args)
            TransactionSort.AMOUNT_ASC -> amountOrderSql("ASC", filter.accountIds, scopeCurrency, sortFactors, args)
        }

        val limitSql = if (limit != null) {
            args.add(limit)
            " LIMIT ?"
        } else {
            ""
        }
        val sql = "SELECT o.* FROM operation o $whereSql $orderSql$limitSql"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /**
     * ORDER BY for an amount sort. A single-currency scope sorts by the raw minor units of that
     * currency. Without a scope, [sortFactors] (currency code to factor into the common unit) convert
     * each entry; an operation sorts last only when none of its entries has a factor (a transfer with
     * one convertible leg sorts by that leg). The factors are bound after the WHERE args.
     * With no scope currency and `sortFactors == null` the legacy raw `MAX(ABS(amount_minor))` order is
     * kept, which is only correct within one currency: callers with a mixed scope must pass factors
     * (as `TransactionRepository.observePage` does).
     *
     * An expense sorts by the amount its row shows: the full one, of a payment only what the chosen accounts paid, or the
     * sum of the chosen debts' shares when no paying account is among [accountIds].
     */
    private fun amountOrderSql(
        direction: String,
        accountIds: Set<Long>,
        scopeCurrency: String?,
        sortFactors: Map<String, Double>?,
        args: MutableList<Any>,
    ): String {
        val tieBreak = "o.occurred_at $direction, o.id $direction"
        if (scopeCurrency == null && sortFactors?.isEmpty() == true) return "ORDER BY $tieBreak"
        val factors = sortFactors?.toSortedMap().takeIf { scopeCurrency == null }

        /**
         * The sum over the row's operations of [aggregate] of their entries in the common unit; binds the factors, then
         * the currency.
         */
        fun amount(aggregate: String, entry: String, condition: () -> String): String {
            val factor = factors?.let {
                it.forEach { (code, factor) ->
                    args.add(code)
                    args.add(factor)
                }
                " * CASE e.currency_code ${it.keys.joinToString(" ") { "WHEN ? THEN ?" }} ELSE NULL END"
            }.orEmpty()
            val where = condition()
            val currency = scopeCurrency?.let { args.add(it); " AND e.currency_code = ?" }.orEmpty()
            return "(SELECT SUM(shown) FROM (SELECT $aggregate($entry$factor) AS shown FROM ledger_entry e " +
                "WHERE e.operation_id IN ${PaymentSql.ROW_OPERATIONS} AND $where$currency GROUP BY e.operation_id))"
        }

        fun whole() = amount("MAX", "ABS(e.amount_minor)") { SplitSql.NOT_A_SHARE + chosenPayers(accountIds, args) }
        val shown = if (accountIds.isEmpty()) {
            whole()
        } else {
            val onlyShares = SplitSql.rowHasOnlyShares(accountIds, args)
            val shares = amount("SUM", "e.amount_minor") {
                args.addAll(accountIds)
                "e.account_id IN (${accountIds.joinToString(",") { "?" }})"
            }
            "(CASE WHEN $onlyShares THEN $shares ELSE ${whole()} END)"
        }
        val nulls = if (factors != null) " NULLS LAST" else ""
        return "ORDER BY $shown $direction$nulls, $tieBreak"
    }

    /** Narrows the entries of an expense to what [accountIds] paid, when there are any. Binds the ids once. */
    private fun chosenPayers(accountIds: Set<Long>, args: MutableList<Any>): String {
        if (accountIds.isEmpty()) return ""
        args.addAll(accountIds)
        return " AND (o.type != 'EXPENSE' OR e.account_id IN (${accountIds.joinToString(",") { "?" }}))"
    }

    /**
     * Totals per currency. Of an expense only the paying entry counts, with my share; the rest of it is
     * "paid for others". The shares of chosen debts are a figure of their own when the paying account isn't chosen.
     */
    fun buildSummary(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val accounts = filter.accountIds
        val chosen = accounts.joinToString(",") { "?" }
        // An expense shown by several shares is one operation, whatever currencies they are in.
        val countedEntry = if (accounts.isEmpty()) {
            PaymentSql.LISTED_ONCE
        } else {
            args.addAll(accounts)
            "(${SplitSql.NOT_A_SHARE} OR e.id = (SELECT MIN(x.id) FROM ledger_entry x WHERE x.operation_id = o.id AND x.account_id IN ($chosen))) " +
                "AND ${PaymentSql.listedOnce(accounts, args)}"
        }
        val clauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args).toMutableList()
        clauses += "o.type IN ('INCOME', 'EXPENSE')"
        clauses += if (accounts.isEmpty()) {
            SplitSql.NOT_A_SHARE
        } else {
            args.addAll(accounts)
            "e.account_id IN ($chosen) AND (${SplitSql.NOT_A_SHARE} OR ${SplitSql.onlyShares(accounts, args)})"
        }

        val whereSql = where(clauses)
        val sql = """
            SELECT e.currency_code AS currencyCode,
                   SUM(CASE WHEN o.type = 'INCOME' THEN e.amount_minor ELSE 0 END) AS incomeMinor,
                   SUM(CASE WHEN o.type = 'EXPENSE' AND e.amount_minor < 0 THEN ${SplitSql.MY_AMOUNT} ELSE 0 END) AS expenseMinor,
                   SUM(${SplitSql.PAID_FOR_OTHERS}) AS paidForOthersMinor,
                   SUM(CASE WHEN ${SplitSql.NOT_A_SHARE} THEN 0 ELSE e.amount_minor END) AS paidForDebtsMinor,
                   COUNT(DISTINCT CASE WHEN $countedEntry THEN o.id END) AS operationCount
            FROM operation o
            JOIN ledger_entry e ON e.operation_id = o.id
            ${SplitSql.JOIN}
            $whereSql
            GROUP BY e.currency_code
        """.trimIndent()
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    fun buildCount(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args) + PaymentSql.listedOnce(filter.accountIds, args)
        val sql = "SELECT COUNT(*) FROM operation o ${where(whereClauses)}"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /** When the last operation that [filter] lists before [at] was, and the first one from then on. */
    fun buildAround(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
        at: Long,
    ): SimpleSQLiteQuery {
        // In the order of the question marks: first those of the SELECT.
        val args = mutableListOf<Any>(at, at)
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args) + PaymentSql.listedOnce(filter.accountIds, args)
        val sql = "SELECT MAX(CASE WHEN o.occurred_at < ? THEN o.occurred_at END) AS lastBefore, " +
            "MIN(CASE WHEN o.occurred_at >= ? THEN o.occurred_at END) AS firstFrom FROM operation o ${where(whereClauses)}"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /** Count and date bounds of the operations an export of [filter] would contain. */
    fun buildExportSpan(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val whereSql = where(whereClauses)
        val sql = "SELECT COUNT(*) AS count, MIN(o.occurred_at) AS firstAt, MAX(o.occurred_at) AS lastAt FROM operation o $whereSql"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /** The next [limit] operations of an export of [filter], in the order of the file; [after] is the time and the id of the last one before them. */
    fun buildExportPage(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
        after: Pair<Long, Long>?,
        limit: Int,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val clauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args).toMutableList()
        if (after != null) {
            val (occurredAt, id) = after
            clauses += "(o.occurred_at > ? OR (o.occurred_at = ? AND o.id > ?))"
            args.addAll(listOf(occurredAt, occurredAt, id))
        }
        args.add(limit)
        return SimpleSQLiteQuery("SELECT o.* FROM operation o ${where(clauses)} ORDER BY o.occurred_at ASC, o.id ASC LIMIT ?", args.toTypedArray())
    }

    /** Currencies of every ledger entry of the operations an export of [filter] would contain. */
    fun buildExportCurrencies(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val whereSql = where(whereClauses)
        val sql = "SELECT DISTINCT le.currency_code FROM ledger_entry le " +
            "WHERE le.operation_id IN (SELECT o.id FROM operation o $whereSql) ORDER BY le.currency_code"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    private fun where(clauses: List<String>): String = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")

    internal fun buildWhereClauses(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
        scopeCurrency: String?,
        args: MutableList<Any>,
    ): List<String> {
        val clauses = mutableListOf<String>()

        if (filter.types.isEmpty()) {
            clauses += "o.type != 'OPENING_BALANCE'"
        } else {
            val allowed = filter.types.filter { it != OperationType.OPENING_BALANCE }
            val placeholders = allowed.joinToString(",") { "?" }
            clauses += "o.type IN ($placeholders)"
            args.addAll(allowed.map { it.name })
        }

        if (filter.from != null) {
            clauses += "o.occurred_at >= ?"
            args.add(filter.from)
        }
        if (filter.toExclusive != null) {
            clauses += "o.occurred_at < ?"
            args.add(filter.toExclusive)
        }

        if (filter.categoryIds.isNotEmpty() || filter.includeUncategorized) {
            val catClauses = mutableListOf<String>()
            if (categoryClosure.isNotEmpty()) {
                val placeholders = categoryClosure.joinToString(",") { "?" }
                catClauses += "o.category_id IN ($placeholders)"
                args.addAll(categoryClosure)
            }
            if (filter.includeUncategorized) {
                catClauses += "o.category_id IS NULL"
            }
            if (catClauses.isNotEmpty()) {
                clauses += "(" + catClauses.joinToString(" OR ") + ")"
            }
        }

        if (filter.accountIds.isNotEmpty()) {
            val placeholders = filter.accountIds.joinToString(",") { "?" }
            // Stays correlated: an account matches a large share of operations, and IN (SELECT ...) then
            // builds the whole id set before the date-ordered walk can stop at the first page
            // (page 1 on the 10-year seed: 0.16 ms -> 5.8 ms). Tags are selective, so they use IN below.
            clauses += "EXISTS (SELECT 1 FROM ledger_entry e WHERE e.operation_id = o.id AND e.account_id IN ($placeholders))"
            args.addAll(filter.accountIds)
        }

        if (filter.tagIds.isNotEmpty()) {
            when (filter.tagMode) {
                TagMatchMode.ANY -> {
                    val placeholders = filter.tagIds.joinToString(",") { "?" }
                    clauses += "o.id IN (SELECT t.operation_id FROM operation_tag t WHERE t.tag_id IN ($placeholders))"
                    args.addAll(filter.tagIds)
                }
                TagMatchMode.ALL -> {
                    val placeholders = filter.tagIds.joinToString(",") { "?" }
                    clauses += "o.id IN (SELECT t.operation_id FROM operation_tag t WHERE t.tag_id IN ($placeholders) " +
                        "GROUP BY t.operation_id HAVING COUNT(DISTINCT t.tag_id) = ?)"
                    args.addAll(filter.tagIds)
                    args.add(filter.tagIds.size)
                }
            }
        }

        if (filter.text.isNotBlank()) {
            clauses += "o.description LIKE ? ESCAPE '\\'"
            val escaped = filter.text.trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            args.add("%$escaped%")
        }

        if (filter.amount != null) {
            requireNotNull(scopeCurrency) { "Scope currency required for amount filter" }
            val min = filter.amount.minMinor ?: 0L
            val max = filter.amount.maxMinor ?: Long.MAX_VALUE
            // Of an expense the amount its row shows is compared: the full one, of a payment what the chosen accounts paid,
            // or the sum of the chosen debts' shares when no paying account is chosen.
            fun whole(): String {
                args.addAll(listOf(scopeCurrency, min, max))
                val paid = "(SELECT SUM(ABS(e.amount_minor)) FROM ledger_entry e WHERE e.operation_id IN ${PaymentSql.ROW_OPERATIONS} " +
                    "AND e.amount_minor < 0${chosenPayers(filter.accountIds, args)} AND e.currency_code = ?)"
                args.addAll(listOf(scopeCurrency, min, max))
                return "CASE WHEN o.type != 'EXPENSE' THEN EXISTS (SELECT 1 FROM ledger_entry e WHERE e.operation_id = o.id " +
                    "AND e.currency_code = ? AND ABS(e.amount_minor) >= ? AND ABS(e.amount_minor) <= ?) ELSE $paid BETWEEN ? AND ? END"
            }
            clauses += if (filter.accountIds.isEmpty()) {
                "(${whole()})"
            } else {
                val onlyShares = SplitSql.rowHasOnlyShares(filter.accountIds, args)
                args.addAll(filter.accountIds)
                args.addAll(listOf(scopeCurrency, min, max))
                "(CASE WHEN $onlyShares THEN (SELECT SUM(e.amount_minor) FROM ledger_entry e WHERE e.operation_id IN ${PaymentSql.ROW_OPERATIONS} " +
                    "AND e.account_id IN (${filter.accountIds.joinToString(",") { "?" }}) AND e.currency_code = ?) BETWEEN ? AND ? " +
                    "ELSE ${whole()} END)"
            }
        }

        return clauses
    }
}
