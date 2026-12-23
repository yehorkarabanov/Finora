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
        val whereClauses = buildWhereClauses(filter, categoryClosure, scopeCurrency, args)

        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE " + whereClauses.joinToString(" AND ")
        } else ""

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
     * A shared expense sorts by the amount its row shows: the full one, or the sum of the chosen debts' shares when its
     * paying account is not among [accountIds].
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

        /** [aggregate] of the operation's entries in the common unit; binds the factors, then the currency. */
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
            return "(SELECT $aggregate($entry$factor) FROM ledger_entry e WHERE e.operation_id = o.id AND $where$currency)"
        }

        fun whole() = amount("MAX", "ABS(e.amount_minor)") { SplitSql.NOT_A_SHARE }
        val shown = if (accountIds.isEmpty()) {
            whole()
        } else {
            val onlyShares = SplitSql.onlyShares(accountIds, args)
            val shares = amount("SUM", "e.amount_minor") {
                args.addAll(accountIds)
                "e.account_id IN (${accountIds.joinToString(",") { "?" }})"
            }
            "(CASE WHEN $onlyShares THEN $shares ELSE ${whole()} END)"
        }
        val nulls = if (factors != null) " NULLS LAST" else ""
        return "ORDER BY $shown $direction$nulls, $tieBreak"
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
            "1"
        } else {
            args.addAll(accounts)
            "${SplitSql.NOT_A_SHARE} OR e.id = (SELECT MIN(x.id) FROM ledger_entry x WHERE x.operation_id = o.id AND x.account_id IN ($chosen))"
        }
        val clauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args).toMutableList()
        clauses += "o.type IN ('INCOME', 'EXPENSE')"
        clauses += if (accounts.isEmpty()) {
            SplitSql.NOT_A_SHARE
        } else {
            args.addAll(accounts)
            "e.account_id IN ($chosen) AND (${SplitSql.NOT_A_SHARE} OR ${SplitSql.onlyShares(accounts, args)})"
        }

        val whereSql = "WHERE " + clauses.joinToString(" AND ")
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
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE " + whereClauses.joinToString(" AND ")
        } else {
            ""
        }
        val sql = "SELECT COUNT(*) FROM operation o $whereSql"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /** Count and date bounds of the operations an export of [filter] would contain. */
    fun buildExportSpan(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE " + whereClauses.joinToString(" AND ")
        } else {
            ""
        }
        val sql = "SELECT COUNT(*) AS count, MIN(o.occurred_at) AS firstAt, MAX(o.occurred_at) AS lastAt FROM operation o $whereSql"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    /** Currencies of every ledger entry of the operations an export of [filter] would contain. */
    fun buildExportCurrencies(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val whereClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE " + whereClauses.joinToString(" AND ")
        } else {
            ""
        }
        val sql = "SELECT DISTINCT le.currency_code FROM ledger_entry le " +
            "WHERE le.operation_id IN (SELECT o.id FROM operation o $whereSql) ORDER BY le.currency_code"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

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
            // Of a shared expense the amount its row shows is compared: the full one when its paying account is chosen (or
            // no account is), otherwise the sum of the chosen debts' shares.
            val whole = "EXISTS (SELECT 1 FROM ledger_entry e WHERE e.operation_id = o.id AND ${SplitSql.NOT_A_SHARE} " +
                "AND e.currency_code = ? AND ABS(e.amount_minor) >= ? AND ABS(e.amount_minor) <= ?)"
            if (filter.accountIds.isEmpty()) {
                clauses += whole
                args.addAll(listOf(scopeCurrency, min, max))
            } else {
                val onlyShares = SplitSql.onlyShares(filter.accountIds, args)
                args.addAll(filter.accountIds)
                args.addAll(listOf(scopeCurrency, min, max, scopeCurrency, min, max))
                clauses += "(CASE WHEN $onlyShares THEN (SELECT SUM(e.amount_minor) FROM ledger_entry e WHERE e.operation_id = o.id " +
                    "AND e.account_id IN (${filter.accountIds.joinToString(",") { "?" }}) AND e.currency_code = ?) BETWEEN ? AND ? " +
                    "ELSE $whole END)"
            }
        }

        return clauses
    }
}
