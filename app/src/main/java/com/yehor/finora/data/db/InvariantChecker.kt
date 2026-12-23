package com.yehor.finora.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import com.yehor.finora.domain.dataio.ImportProblem

/**
 * Runs SQL over the whole database for each invariant that is not a schema constraint
 * (design section 6.4 and 10). Returns human-readable violations; an empty list means the data is valid.
 * Reused by import validation.
 */
object InvariantChecker {

    fun check(db: SupportSQLiteDatabase): List<String> =
        checkDetailed(db).map { "${it.check}: ${it.subject}" }

    fun checkDetailed(db: SupportSQLiteDatabase): List<ImportProblem> {
        val violations = mutableListOf<ImportProblem>()
        checks.forEach { (name, sql) ->
            db.query(sql).use { c ->
                while (c.moveToNext()) violations += ImportProblem(name, c.getString(0))
            }
        }
        return violations
    }

    private val checks = listOf(
        "opening balance fields" to """
            SELECT 'operation ' || o.id FROM operation o
            LEFT JOIN ledger_entry e ON e.operation_id = o.id
            WHERE o.type = 'OPENING_BALANCE'
            GROUP BY o.id
            HAVING o.opening_account_id IS NULL
                OR o.category_id IS NOT NULL
                OR COUNT(e.id) <> 1
                OR MIN(e.account_id) <> o.opening_account_id
                OR MIN(e.amount_minor) = 0
        """,
        "opening_account_id on non-opening operation" to """
            SELECT 'operation ' || id FROM operation
            WHERE type <> 'OPENING_BALANCE' AND opening_account_id IS NOT NULL
        """,
        "tag on opening balance" to """
            SELECT 'operation ' || ot.operation_id FROM operation_tag ot
            JOIN operation o ON o.id = ot.operation_id
            WHERE o.type = 'OPENING_BALANCE'
        """,
        "ledger occurred_at mismatch" to """
            SELECT 'entry ' || e.id FROM ledger_entry e
            JOIN operation o ON o.id = e.operation_id
            WHERE e.occurred_at <> o.occurred_at
        """,
        "income entry not positive" to """
            SELECT 'operation ' || o.id FROM operation o
            JOIN ledger_entry e ON e.operation_id = o.id
            GROUP BY o.id HAVING o.type = 'INCOME' AND (COUNT(e.id) <> 1 OR MIN(e.amount_minor) <= 0)
        """,
        // One negative entry, the paying account. Positive ones are other people's shares.
        "expense entry not negative" to """
            SELECT 'operation ' || o.id FROM operation o
            JOIN ledger_entry e ON e.operation_id = o.id
            LEFT JOIN expense_split s ON s.operation_id = o.id
            GROUP BY o.id HAVING o.type = 'EXPENSE' AND (
                SUM(e.amount_minor < 0) <> 1 OR SUM(e.amount_minor = 0) > 0
                OR (COUNT(e.id) > 1 AND s.operation_id IS NULL)
            )
        """,
        "split on other operation" to """
            SELECT 'operation ' || s.operation_id FROM expense_split s
            JOIN operation o ON o.id = s.operation_id
            WHERE o.type <> 'EXPENSE'
        """,
        "split without shares" to """
            SELECT 'operation ' || operation_id FROM expense_split s
            WHERE NOT EXISTS (SELECT 1 FROM expense_share h WHERE h.operation_id = s.operation_id)
        """,
        "split share not positive" to """
            SELECT 'operation ' || operation_id FROM expense_share WHERE share_minor <= 0
            UNION
            SELECT 'operation ' || operation_id FROM expense_split WHERE my_share_minor < 0
        """,
        // TOTAL, not SUM: broken data must be reported, not overflow.
        "split shares differ from total" to """
            SELECT 'operation ' || s.operation_id FROM expense_split s
            JOIN ledger_entry e ON e.operation_id = s.operation_id AND e.amount_minor < 0
            WHERE (SELECT TOTAL(h.share_minor) FROM expense_share h WHERE h.operation_id = s.operation_id)
                <> -(e.amount_minor + s.my_share_minor)
        """,
        "split share and ledger differ" to """
            SELECT 'operation ' || h.operation_id FROM expense_share h
            LEFT JOIN ledger_entry p ON p.operation_id = h.operation_id AND p.amount_minor < 0
            WHERE (SELECT COUNT(*) FROM ledger_entry e WHERE e.operation_id = h.operation_id
                       AND e.account_id = h.account_id AND e.amount_minor > 0) <> 1
               OR EXISTS (SELECT 1 FROM ledger_entry e WHERE e.operation_id = h.operation_id
                       AND e.account_id = h.account_id AND e.amount_minor > 0
                       AND e.currency_code = p.currency_code AND e.amount_minor <> h.share_minor)
            UNION
            SELECT 'operation ' || e.operation_id FROM ledger_entry e
            JOIN expense_split s ON s.operation_id = e.operation_id
            WHERE e.amount_minor > 0 AND NOT EXISTS (SELECT 1 FROM expense_share h
                WHERE h.operation_id = e.operation_id AND h.account_id = e.account_id)
        """,
        "split share on paying account" to """
            SELECT 'operation ' || h.operation_id FROM expense_share h
            JOIN ledger_entry e ON e.operation_id = h.operation_id AND e.account_id = h.account_id
            WHERE e.amount_minor < 0
        """,
        "split rate invalid" to """
            SELECT 'operation ' || operation_id FROM expense_share
            WHERE (rate IS NULL) <> (rate_date IS NULL)
               OR rate GLOB '*[^0-9.]*' OR rate GLOB '*.*.*' OR rate NOT GLOB '*[1-9]*'
               OR rate_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
        """,
        "event purchase shape" to """
            SELECT 'purchase ' || id FROM event_purchase
            WHERE (operation_id IS NULL) = (payer_id IS NULL)
               OR only_mine NOT IN (0, 1)
               OR (operation_id IS NOT NULL AND COALESCE(amount_minor, currency_code, occurred_at, note, category_id,
                       my_share_minor, my_rule, my_rate, my_rate_date, expense_id) IS NOT NULL)
               OR (payer_id IS NOT NULL AND (only_mine <> 0 OR amount_minor IS NULL OR amount_minor <= 0
                       OR currency_code IS NULL OR occurred_at IS NULL))
        """,
        "event purchase is not an expense" to """
            SELECT 'operation ' || o.id FROM event_purchase p
            JOIN operation o ON o.id IN (p.operation_id, p.expense_id)
            WHERE o.type <> 'EXPENSE'
        """,
        "event category is not an expense one" to """
            SELECT 'category ' || c.id FROM event_purchase p JOIN category c ON c.id = p.category_id
            WHERE c.type <> 'EXPENSE'
        """,
        "event person of another event" to """
            SELECT 'purchase ' || p.id FROM event_purchase p
            JOIN event_person e ON e.id = p.payer_id WHERE e.event_id <> p.event_id
            UNION
            SELECT 'purchase ' || p.id FROM event_purchase p
            JOIN event_share h ON h.purchase_id = p.id
            JOIN event_person e ON e.id = h.person_id WHERE e.event_id <> p.event_id
        """,
        "event shares differ from total" to """
            SELECT 'purchase ' || p.id FROM event_purchase p
            WHERE p.my_share_minor IS NOT NULL AND (p.my_share_minor < 0
                OR (SELECT TOTAL(h.share_minor) FROM event_share h WHERE h.purchase_id = p.id) <> p.amount_minor - p.my_share_minor)
            UNION
            SELECT 'purchase ' || purchase_id FROM event_share WHERE share_minor <= 0
            UNION
            SELECT 'purchase ' || p.id FROM event_purchase p
            WHERE p.my_share_minor IS NULL AND EXISTS (SELECT 1 FROM event_share h WHERE h.purchase_id = p.id)
        """,
        "event rate invalid" to """
            SELECT 'purchase ' || id FROM event_purchase
            WHERE (my_rate IS NULL) <> (my_rate_date IS NULL)
               OR my_rate GLOB '*[^0-9.]*' OR my_rate GLOB '*.*.*' OR my_rate NOT GLOB '*[1-9]*'
               OR my_rate_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
        """,
        "event expense without a share" to """
            SELECT 'purchase ' || id FROM event_purchase
            WHERE expense_id IS NOT NULL AND COALESCE(my_share_minor, 0) = 0
        """,
        "transfer shape" to """
            SELECT 'operation ' || o.id FROM operation o
            LEFT JOIN ledger_entry e ON e.operation_id = o.id
            GROUP BY o.id HAVING o.type = 'TRANSFER'
                AND (COUNT(e.id) <> 2 OR COUNT(DISTINCT e.account_id) <> 2)
        """,
        "transfer entries have invalid signs" to """
            SELECT 'operation ' || o.id FROM operation o
            JOIN ledger_entry e ON e.operation_id = o.id
            GROUP BY o.id HAVING o.type = 'TRANSFER'
                AND (MIN(e.amount_minor) >= 0 OR MAX(e.amount_minor) <= 0)
        """,
        "category type mismatch" to """
            SELECT 'operation ' || o.id FROM operation o
            JOIN category c ON c.id = o.category_id
            WHERE c.type <> o.type
        """,
        "child category type differs from parent" to """
            SELECT 'category ' || c.id FROM category c
            JOIN category p ON p.id = c.parent_id
            WHERE p.type <> c.type
        """,
        "opening balance dated after an entry" to """
            SELECT 'account ' || o.opening_account_id FROM operation o
            WHERE o.type = 'OPENING_BALANCE' AND EXISTS (
                SELECT 1 FROM ledger_entry e
                WHERE e.account_id = o.opening_account_id
                  AND e.operation_id <> o.id
                  AND e.occurred_at < o.occurred_at
            )
        """,
        // chain(start_id, cur_id, depth): cur_id is the depth-th ancestor of start_id. Bounded at 5,
        // so it terminates on any data, including cycles.
        "category deeper than 3 levels" to """
            WITH RECURSIVE chain(start_id, cur_id, depth) AS (
                SELECT id, parent_id, 1 FROM category
                UNION ALL
                SELECT chain.start_id, c.parent_id, chain.depth + 1
                FROM chain JOIN category c ON c.id = chain.cur_id
                WHERE chain.depth < 5
            )
            SELECT DISTINCT 'category ' || start_id FROM chain
            WHERE depth = 3 AND cur_id IS NOT NULL
        """,
        "category cycle" to """
            WITH RECURSIVE chain(start_id, cur_id, depth) AS (
                SELECT id, parent_id, 1 FROM category
                UNION ALL
                SELECT chain.start_id, c.parent_id, chain.depth + 1
                FROM chain JOIN category c ON c.id = chain.cur_id
                WHERE chain.depth < 5
            )
            SELECT DISTINCT 'category ' || start_id FROM chain
            WHERE cur_id = start_id
        """,
        "exchange_rate same currency" to """
            SELECT base_currency || '/' || quote_currency FROM exchange_rate
            WHERE base_currency = quote_currency
        """,
        "exchange_rate invalid rate" to """
            SELECT base_currency || '/' || quote_currency FROM exchange_rate
            WHERE rate GLOB '*[^0-9.]*' OR rate GLOB '*.*.*' OR rate NOT GLOB '*[1-9]*'
        """,
        "exchange_rate invalid quote date" to """
            SELECT base_currency || '/' || quote_currency FROM exchange_rate
            WHERE quote_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
        """,
        "exchange_rate blank source" to """
            SELECT base_currency || '/' || quote_currency FROM exchange_rate
            WHERE trim(source) = ''
        """,
        "recurring amount not positive" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE amount_minor <= 0
        """,
        "recurring bad interval" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE interval_count < 1 OR interval_count > 365
        """,
        "recurring end before start" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE end_date IS NOT NULL AND end_date < start_date
        """,
        "recurring next out of range" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE next_date IS NOT NULL AND (next_date < start_date OR (end_date IS NOT NULL AND next_date > end_date))
        """,
        "recurring open-ended without next" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE next_date IS NULL AND end_date IS NULL
        """,
        "recurring category type mismatch" to """
            SELECT 'schedule ' || s.id FROM recurring_schedule s
            JOIN category c ON c.id = s.category_id
            WHERE c.type <> s.kind
        """,
        "recurring occurrence not before next" to """
            SELECT 'occurrence ' || o.id FROM recurring_occurrence o
            JOIN recurring_schedule s ON s.id = o.schedule_id
            WHERE s.next_date IS NOT NULL AND o.occurrence_date >= s.next_date
        """,
        "recurring skipped with operation" to """
            SELECT 'occurrence ' || id FROM recurring_occurrence
            WHERE status = 'SKIPPED' AND operation_id IS NOT NULL
        """,
        "recurring generated operation mismatch" to """
            SELECT 'occurrence ' || ro.id FROM recurring_occurrence ro
            JOIN recurring_schedule s ON s.id = ro.schedule_id
            JOIN operation o ON o.id = ro.operation_id
            WHERE ro.operation_id IS NOT NULL AND o.type <> s.kind
        """,
        "account status domain" to """
            SELECT 'account ' || id FROM account
            WHERE status NOT IN ('ACTIVE', 'ARCHIVED')
        """,
        "category type domain" to """
            SELECT 'category ' || id FROM category
            WHERE type NOT IN ('INCOME', 'EXPENSE', 'TRANSFER')
        """,
        "operation type domain" to """
            SELECT 'operation ' || id FROM operation
            WHERE type NOT IN ('INCOME', 'EXPENSE', 'TRANSFER', 'OPENING_BALANCE')
        """,
        "recurring kind domain" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE kind NOT IN ('INCOME', 'EXPENSE')
        """,
        "recurring unit domain" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE unit NOT IN ('DAY', 'WEEK', 'MONTH', 'YEAR')
        """,
        "recurring status domain" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE status NOT IN ('ACTIVE', 'PAUSED')
        """,
        "recurring occurrence status domain" to """
            SELECT 'occurrence ' || id FROM recurring_occurrence
            WHERE status NOT IN ('GENERATED', 'SKIPPED')
        """,
        "ledger amount storage class" to """
            SELECT 'entry ' || id FROM ledger_entry
            WHERE typeof(amount_minor) <> 'integer'
        """,
        "split storage class" to """
            SELECT 'operation ' || operation_id FROM expense_split WHERE typeof(my_share_minor) <> 'integer'
            UNION
            SELECT 'operation ' || operation_id FROM expense_share WHERE typeof(share_minor) <> 'integer'
        """,
        "event storage class" to """
            SELECT 'purchase ' || id FROM event_purchase
            WHERE typeof(amount_minor) NOT IN ('integer', 'null') OR typeof(my_share_minor) NOT IN ('integer', 'null')
               OR typeof(occurred_at) NOT IN ('integer', 'null')
            UNION
            SELECT 'purchase ' || purchase_id FROM event_share WHERE typeof(share_minor) <> 'integer'
            UNION
            SELECT 'event ' || id FROM event WHERE typeof(created_at) <> 'integer'
        """,
        "timestamp storage class" to """
            SELECT 'operation ' || id FROM operation
            WHERE typeof(occurred_at) <> 'integer'
               OR typeof(created_at) <> 'integer'
               OR typeof(updated_at) <> 'integer'
            UNION
            SELECT 'entry ' || id FROM ledger_entry
            WHERE typeof(occurred_at) <> 'integer'
        """,
        "recurring storage class" to """
            SELECT 'schedule ' || id FROM recurring_schedule
            WHERE typeof(amount_minor) <> 'integer'
               OR typeof(start_date) <> 'integer'
               OR typeof(interval_count) <> 'integer'
               OR (end_date IS NOT NULL AND typeof(end_date) <> 'integer')
               OR (next_date IS NOT NULL AND typeof(next_date) <> 'integer')
        """,
    )
}
