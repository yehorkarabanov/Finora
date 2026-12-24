package com.yehor.finora.data.db

/**
 * How the parts of a payment from several accounts are one row and one operation, in SQL over `operation o`. Sums don't
 * need it: every part is an expense of its own. The constants fit into a `@Query` too.
 */
internal object PaymentSql {

    /** `o` has an earlier part, `b`; conditions on `b` follow. */
    private const val EARLIER_PART =
        "SELECT 1 FROM payment_part a JOIN payment_part b ON b.payment_id = a.payment_id AND b.position < a.position WHERE a.operation_id = o.id"

    /** A part that debts cover completely is not my spending, so it can't stand for the payment there. */
    private const val IS_MINE = "NOT EXISTS (SELECT 1 FROM expense_split z WHERE z.operation_id = b.operation_id AND z.my_share_minor = 0)"

    /** True for every operation but the later parts of a payment. */
    const val LISTED_ONCE = "NOT EXISTS ($EARLIER_PART)"

    /** The same among the parts that make up my spending. */
    const val COUNTED_ONCE = "NOT EXISTS ($EARLIER_PART AND $IS_MINE)"

    /** The operations behind the row of `o`: itself and the other parts of its payment. */
    const val ROW_OPERATIONS =
        "(SELECT o.id UNION ALL SELECT b.operation_id FROM payment_part a JOIN payment_part b ON b.payment_id = a.payment_id " +
            "AND b.operation_id != a.operation_id WHERE a.operation_id = o.id)"

    /**
     * [LISTED_ONCE] in a list filtered by [accountIds]: the first part with an entry on one of them, a debt's included,
     * stands for the payment. Binds the ids once.
     */
    fun listedOnce(accountIds: Collection<Long>, args: MutableList<Any>): String =
        if (accountIds.isEmpty()) LISTED_ONCE else "NOT EXISTS ($EARLIER_PART AND ${hasEntry(accountIds, args)}))"

    /** [COUNTED_ONCE] when only spending from [accountIds] counts. Binds the ids once. */
    fun countedOnce(accountIds: Collection<Long>, args: MutableList<Any>): String =
        if (accountIds.isEmpty()) COUNTED_ONCE else "NOT EXISTS ($EARLIER_PART AND $IS_MINE AND ${hasEntry(accountIds, args)} AND x.amount_minor < 0))"

    /** An open `EXISTS (…`, so that a condition on the entry `x` can follow. */
    private fun hasEntry(accountIds: Collection<Long>, args: MutableList<Any>): String {
        args.addAll(accountIds)
        return "EXISTS (SELECT 1 FROM ledger_entry x WHERE x.operation_id = b.operation_id AND x.account_id IN (${accountIds.joinToString(",") { "?" }})"
    }
}
