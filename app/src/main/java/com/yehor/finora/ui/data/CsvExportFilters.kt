package com.yehor.finora.ui.data

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.TagMatchMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The three export types, in pill order. */
val ExportTypes: List<OperationType> = listOf(OperationType.EXPENSE, OperationType.INCOME, OperationType.TRANSFER)

/** Empty set means every type is included. */
fun isTypeOn(types: Set<OperationType>, type: OperationType): Boolean =
    types.isEmpty() || type in types

/**
 * Spec §6.3: off from "all" → the other two; turning the third on → empty (all);
 * the last one on stays on.
 */
fun toggleType(types: Set<OperationType>, type: OperationType): Set<OperationType> {
    if (types.isEmpty()) return ExportTypes.toSet() - type
    if (type in types) {
        val next = types - type
        return if (next.isEmpty()) types else next
    }
    val next = types + type
    return if (next.containsAll(ExportTypes)) emptySet() else next
}

/** Removing the last account returns to "all accounts" (empty), never [TransactionFilter.NO_ACCOUNT]. */
fun TransactionFilter.removeAccount(id: Long): TransactionFilter {
    if (id !in accountIds) return this
    return copy(accountIds = accountIds - id)
}

/** Removing the last category also clears [TransactionFilter.categoryExact], which means nothing without one. */
fun TransactionFilter.removeCategory(id: Long): TransactionFilter {
    val next = categoryIds - id
    return copy(
        categoryIds = next,
        exactCategoryIds = exactCategoryIds - id,
        categoryExact = categoryExact && next.isNotEmpty(),
    )
}

fun TransactionFilter.removeUncategorized(): TransactionFilter =
    copy(includeUncategorized = false)

/** Removing the last tag resets the match mode to [TagMatchMode.ANY]. */
fun TransactionFilter.removeTag(id: Long): TransactionFilter {
    val next = tagIds - id
    return copy(
        tagIds = next,
        tagMode = if (next.isEmpty()) TagMatchMode.ANY else tagMode,
    )
}

fun TransactionFilter.clearPeriod(): TransactionFilter =
    copy(from = null, toExclusive = null)

/**
 * Spec §6.5: "3 Jan – 26 Nov 2026 · UAH, USD · without starting balances", or null when nothing matches.
 * The span is one date for a single day and spells both years when they differ; parts that are unknown are dropped.
 */
fun summarySubtitle(summary: ExportSummary, zone: ZoneId, locale: Locale, noInitial: String): String? {
    if (summary.count <= 0) return null
    val currencies = summary.currencies.takeIf { it.isNotEmpty() }?.joinToString(", ")
    return listOfNotNull(
        summarySpan(summary, zone, locale),
        currencies,
        noInitial
    ).joinToString(" · ")
}

/** The date part of [summarySubtitle] ("3 Jan – 26 Nov 2026"), or null when neither end is known. */
fun summarySpan(summary: ExportSummary, zone: ZoneId, locale: Locale): String? {
    val first = summary.firstAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val last = summary.lastAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return when {
        first == null || last == null -> (first ?: last)?.format(full)
        first == last -> first.format(full)
        first.year == last.year -> "${first.format(DateTimeFormatter.ofPattern("d MMM", locale))} – ${last.format(full)}"
        else -> "${first.format(full)} – ${last.format(full)}"
    }
}
