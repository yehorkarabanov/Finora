package com.yehor.finora.data.db

/**
 * How a shared expense counts in SQL over `operation o JOIN ledger_entry e`. Its paying account has one negative entry
 * with the full amount; the positive ones are other people's shares and never income.
 */
internal object SplitSql {
    const val JOIN = "LEFT JOIN expense_split s ON s.operation_id = o.id"

    /** The entries that make up spending. An expense that was entirely for others is not mine at all. */
    const val MY_EXPENSE =
        "o.type = 'EXPENSE' AND e.amount_minor < 0 AND (s.operation_id IS NULL OR s.my_share_minor > 0)"

    /** What such an entry adds to spending: my share, or the whole amount of an ordinary expense. */
    const val MY_AMOUNT = "COALESCE(s.my_share_minor, -e.amount_minor)"

    /** The other people's part of an expense, on its paying entry; 0 elsewhere. */
    const val PAID_FOR_OTHERS =
        "CASE WHEN s.operation_id IS NOT NULL AND e.amount_minor < 0 THEN -e.amount_minor - s.my_share_minor ELSE 0 END"

    /** An expense is listed by its paying entry; the others have no such distinction. */
    const val NOT_A_SHARE = "(o.type != 'EXPENSE' OR e.amount_minor < 0)"

    /**
     * True for an expense whose paying account is not among [accountIds]: only the chosen debts' shares of it are shown.
     * Binds the ids once.
     */
    fun onlyShares(accountIds: Collection<Long>, args: MutableList<Any>): String {
        args.addAll(accountIds)
        return "(o.type = 'EXPENSE' AND NOT EXISTS (SELECT 1 FROM ledger_entry p WHERE p.operation_id = o.id " +
            "AND p.amount_minor < 0 AND p.account_id IN (${accountIds.joinToString(",") { "?" }})))"
    }

    /** [onlyShares] for the row of a list: of a payment none of the paying accounts is among [accountIds]. Binds the ids once. */
    fun rowHasOnlyShares(accountIds: Collection<Long>, args: MutableList<Any>): String {
        args.addAll(accountIds)
        return "(o.type = 'EXPENSE' AND NOT EXISTS (SELECT 1 FROM ledger_entry p WHERE p.operation_id IN ${PaymentSql.ROW_OPERATIONS} " +
            "AND p.amount_minor < 0 AND p.account_id IN (${accountIds.joinToString(",") { "?" }})))"
    }
}
