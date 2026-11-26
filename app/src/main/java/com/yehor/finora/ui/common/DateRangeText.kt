package com.yehor.finora.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val NBSP = ' '

/** A date (or month, "Неделя с 9 нояб.") as one unit: "13 окт. 2025 г." never splits across lines. */
fun String.unbreakable(): String = replace(' ', NBSP)

/**
 * "13 окт. 2025 г. – 5 нояб. 2025 г." that may wrap only after the dash, never inside a date:
 * "13 окт. 2025 г. –" / "5 нояб. 2025 г.".
 */
fun dateRange(from: String, to: String): String = "${from.unbreakable()}$NBSP– ${to.unbreakable()}"

/** The Material date picker worked in UTC-midnight millis; the account opening date still stores that form. */
internal fun utcMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun utcDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Compact label of a custom range: "9 Nov 2026" for one day, "3 Nov – 9 Nov 2026" within a year,
 * "3 Nov 2025 – 9 Nov 2026" across years. Used for period pills so every screen reads the same.
 */
internal fun compactRangeLabel(from: LocalDate, to: LocalDate, locale: Locale = Locale.getDefault()): String {
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return if (from == to) from.format(full).unbreakable()
    else dateRange(from.format(if (from.year == to.year) dayMonth else full), to.format(full))
}
