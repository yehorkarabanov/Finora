package com.yehor.finora.ui.common

import androidx.compose.ui.state.ToggleableState
import com.yehor.finora.domain.operation.TransactionFilter

/**
 * Account filters as an "excluded ids" set: an account created later is included by default.
 * Empty = all accounts. [NONE] = the user deselected every account (the screens then show nothing; an account
 * created later stays hidden too). A set that covers every account only because accounts were archived or
 * deleted is read as all, so the screens never empty themselves.
 * Every function normalizes its input first, so callers never see stale ids.
 */
object AccountSelection {
    /** The excluded set of "no account": a marker id no account has (ids start at 1). */
    val NONE: Set<Long> = setOf(NONE_ID)

    /** [NONE] stays [NONE]; otherwise only ids in [universe], and a set covering all of [universe] becomes all. */
    fun normalize(excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        if (NONE_ID in excluded) return NONE
        val all = universe.toSet()
        val kept = excluded.filterTo(mutableSetOf()) { it in all }
        return if (all.isNotEmpty() && kept.size == all.size) emptySet() else kept
    }

    /** True when every account was deselected. */
    fun isNone(excluded: Set<Long>): Boolean = NONE_ID in excluded

    /**
     * `TransactionFilter.accountIds`: empty when nothing is excluded, [TransactionFilter.NO_ACCOUNT] for [NONE],
     * else universe - excluded.
     */
    fun toFilterIds(excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val normalized = normalize(excluded, universe)
        return when {
            normalized.isEmpty() -> emptySet()
            isNone(normalized) -> TransactionFilter.NO_ACCOUNT
            else -> universe.toSet() - normalized
        }
    }

    /** The excluded view of an explicit filter list: empty = all, [TransactionFilter.NO_ACCOUNT] = [NONE]. */
    fun fromFilterIds(accountIds: Set<Long>, universe: Collection<Long>): Set<Long> = when {
        accountIds.isEmpty() -> emptySet()
        accountIds == TransactionFilter.NO_ACCOUNT -> NONE
        else -> normalize(universe.toSet() - accountIds, universe)
    }

    fun isIncluded(id: Long, excluded: Set<Long>): Boolean = id !in excluded && !isNone(excluded)

    /** Flips [id]; excluding the last included id gives [NONE], including one from [NONE] shows only it. */
    fun toggle(id: Long, excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val normalized = normalize(excluded, universe)
        val all = universe.toSet()
        return when {
            id !in all -> normalized
            isNone(normalized) -> normalize(all - id, universe)
            id in normalized -> normalized - id
            normalized.size + 1 == all.size -> NONE
            else -> normalized + id
        }
    }

    /** One row that stands for several accounts ([ids]): On when all of them are included, Off when none is. */
    fun groupState(ids: Collection<Long>, excluded: Set<Long>, universe: Collection<Long>): ToggleableState {
        val normalized = normalize(excluded, universe)
        return when (ids.count { isIncluded(it, normalized) }) {
            ids.size -> ToggleableState.On
            0 -> ToggleableState.Off
            else -> ToggleableState.Indeterminate
        }
    }

    /** Excludes [ids] when all of them are included, else includes them all. */
    fun toggleGroup(ids: Collection<Long>, excluded: Set<Long>, universe: Collection<Long>): Set<Long> {
        val all = universe.toSet()
        val normalized = normalize(excluded, universe)
        val out = if (isNone(normalized)) all else normalized
        val next = if (groupState(ids, normalized, universe) == ToggleableState.On) out + ids.filter { it in all } else out - ids.toSet()
        return if (all.isNotEmpty() && next.size == all.size) NONE else next
    }

    /** The "All accounts" row: On when nothing is excluded, Off for [NONE], Indeterminate otherwise. */
    fun allState(excluded: Set<Long>, universe: Collection<Long>): ToggleableState {
        val normalized = normalize(excluded, universe)
        return when {
            normalized.isEmpty() -> ToggleableState.On
            isNone(normalized) -> ToggleableState.Off
            else -> ToggleableState.Indeterminate
        }
    }
}

private const val NONE_ID = -1L
