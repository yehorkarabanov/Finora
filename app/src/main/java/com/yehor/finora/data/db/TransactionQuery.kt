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
            TransactionSort.AMOUNT_DESC -> amountOrderSql("DESC", scopeCurrency, sortFactors, args)
            TransactionSort.AMOUNT_ASC -> amountOrderSql("ASC", scopeCurrency, sortFactors, args)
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
     */
    private fun amountOrderSql(
        direction: String,
        scopeCurrency: String?,
        sortFactors: Map<String, Double>?,
        args: MutableList<Any>,
    ): String {
        val tieBreak = "o.occurred_at $direction, o.id $direction"
        val entries = "FROM ledger_entry e WHERE e.operation_id = o.id"
        return when {
            scopeCurrency != null -> {
                args.add(scopeCurrency)
                "ORDER BY (SELECT MAX(ABS(e.amount_minor)) $entries AND e.currency_code = ?) $direction, $tieBreak"
            }
            sortFactors == null ->
                "ORDER BY (SELECT MAX(ABS(e.amount_minor)) $entries) $direction, $tieBreak"
            sortFactors.isEmpty() -> "ORDER BY $tieBreak"
            else -> {
                val factors = sortFactors.toSortedMap()
                factors.forEach { (code, factor) ->
                    args.add(code)
                    args.add(factor)
                }
                val whens = factors.keys.joinToString(" ") { "WHEN ? THEN ?" }
                "ORDER BY (SELECT MAX(ABS(e.amount_minor) * CASE e.currency_code $whens ELSE NULL END) " +
                    "$entries) $direction NULLS LAST, $tieBreak"
            }
        }
    }

    fun buildSummary(
        filter: TransactionFilter,
        categoryClosure: Set<Long>,
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val baseClauses = buildWhereClauses(filter, categoryClosure, filter.amount?.currency?.code, args)
        val clauses = baseClauses + "o.type IN ('INCOME', 'EXPENSE')"

        val whereSql = "WHERE " + clauses.joinToString(" AND ")
        val sql = """
            SELECT e.currency_code AS currencyCode,
                   COALESCE(SUM(CASE WHEN e.amount_minor > 0 THEN e.amount_minor ELSE 0 END), 0) AS incomeMinor,
                   COALESCE(SUM(CASE WHEN e.amount_minor < 0 THEN ABS(e.amount_minor) ELSE 0 END), 0) AS expenseMinor,
                   COUNT(DISTINCT o.id) AS operationCount
            FROM operation o
            JOIN ledger_entry e ON e.operation_id = o.id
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
            clauses += "EXISTS (SELECT 1 FROM ledger_entry e WHERE e.operation_id = o.id AND e.currency_code = ? AND ABS(e.amount_minor) >= ? AND ABS(e.amount_minor) <= ?)"
            args.add(scopeCurrency)
            args.add(min)
            args.add(max)
        }

        return clauses
    }
}
