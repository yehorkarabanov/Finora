package com.yehor.finora.ui.common

import androidx.compose.ui.state.ToggleableState

/**
 * Account filters as an "excluded ids" set: an account created later is included by default.
 * Every function normalizes its input first, so callers never see a stale or all-covering set.
 */
object AccountSelection {
    /** Only ids in [universe]; a set covering all of [universe] becomes empty ("all"). */
    fun normalize(excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val all = universe.toSet()
        val kept = excluded.filterTo(mutableSetOf()) { it in all }
        return if (all.isNotEmpty() && kept.size == all.size) emptySet() else kept
    }

    /** `TransactionFilter.accountIds`: empty when nothing is excluded, else universe - excluded (after normalize). */
    fun toFilterIds(excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val normalized = normalize(excluded, universe)
        return if (normalized.isEmpty()) emptySet() else universe.toSet() - normalized
    }

    /** The excluded view of an explicit filter list (empty = all): universe - accountIds, normalized. */
    fun fromFilterIds(accountIds: Set<Long>, universe: Collection<Long>): Set<Long> =
        if (accountIds.isEmpty()) emptySet() else normalize(universe.toSet() - accountIds, universe)

    fun isIncluded(id: Long, excluded: Set<Long>): Boolean = id !in excluded

    /** False when [id] is the last included id of [universe]. */
    fun canExclude(id: Long, excluded: Set<Long>, universe: Collection<Long>): Boolean {
        val normalized = normalize(excluded, universe)
        val included = universe.toSet() - normalized
        return !(id in included && included.size == 1)
    }

    /** Flips [id]; excluding the last included id returns the normalized input unchanged. */
    fun toggle(id: Long, excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val normalized = normalize(excluded, universe)
        return when {
            id !in universe -> normalized
            id in normalized -> normalized - id
            canExclude(id, normalized, universe) -> normalize(normalized + id, universe)
            else -> normalized
        }
    }

    /**
     * "Deselect all": an empty selection is not allowed, so only the first id of [universe] stays included.
     * With one account (or none) this is "all".
     */
    fun keepFirstOnly(universe: Collection<Long>): Set<Long> {
        val first = universe.firstOrNull() ?: return emptySet()
        return normalize(universe.toSet() - first, universe)
    }

    /** The "All accounts" row: On when nothing is excluded, Indeterminate otherwise. */
    fun allState(excluded: Set<Long>, universe: Collection<Long>): ToggleableState =
        if (normalize(excluded, universe).isEmpty()) ToggleableState.On else ToggleableState.Indeterminate
}
