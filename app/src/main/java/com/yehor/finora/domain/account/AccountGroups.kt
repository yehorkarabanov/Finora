package com.yehor.finora.domain.account

/** The two groups accounts are shown in. The declaration order is the default one. */
enum class AccountGroup {
    ACCOUNTS, DEBTS;

    companion object {
        /** The stored order; a missing group is added at the end, unknown and repeated names are ignored. */
        fun orderOf(stored: String?): List<AccountGroup> {
            val known = stored.orEmpty().split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }
            return (known + entries).distinct()
        }

        fun store(order: List<AccountGroup>): String = order.joinToString(",") { it.name }
    }
}

val AccountType.group: AccountGroup
    get() = if (this == AccountType.DEBT) AccountGroup.DEBTS else AccountGroup.ACCOUNTS

/** One shown group: its [open] items, and the [settled] debts folded away under them. */
data class AccountSection<T>(val group: AccountGroup, val open: List<T>, val settled: List<T>)

/** Group titles are drawn only when there are debts. */
fun List<AccountSection<*>>.titled(): Boolean = any { it.group == AccountGroup.DEBTS }

/**
 * How lists of accounts are drawn: the owner's order of the groups and which debts are settled, and what is on each. It never says which
 * accounts exist: a filter's list of all accounts must keep the settled ones, or its sums would change.
 */
data class AccountLayout(
    val groupOrder: List<AccountGroup> = AccountGroup.entries,
    val settledIds: Set<Long> = emptySet(),
    /** Of every account, by its id, for a list that shows them; empty until it is known. */
    val balances: Map<Long, Balance> = emptyMap(),
) {
    /** [items] by group, each in the order given; a group without items is left out. */
    fun <T> sections(items: List<T>, account: (T) -> Account): List<AccountSection<T>> {
        val byGroup = items.groupBy { account(it).type.group }
        return groupOrder.mapNotNull { group ->
            byGroup[group]?.let { members ->
                val (settled, open) = members.partition { account(it).id in settledIds }
                AccountSection(group, open, settled)
            }
        }
    }
}

/**
 * [full] after the item at [from] of its shown part [visible] was dragged to [to]. The item lands right beside the
 * shown neighbor it was dropped at, so ids that aren't shown (settled debts, the other group) keep their place among
 * the rest.
 */
fun moveAmongVisible(full: List<Long>, visible: List<Long>, from: Int, to: Int): List<Long> {
    val moved = visible.getOrNull(from) ?: return full
    val neighbor = visible.getOrNull(to) ?: return full
    if (from == to) return full
    val rest = full - moved
    val at = rest.indexOf(neighbor)
    if (at < 0) return full
    return rest.toMutableList().apply { add(if (to > from) at + 1 else at, moved) }
}
