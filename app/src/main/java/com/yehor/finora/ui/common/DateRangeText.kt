package com.yehor.finora.ui.common

import com.yehor.finora.designsystem.component.input.DateWheelsLogic
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal const val NBSP = ' '

/** A date (or month, "Неделя с 9 нояб.") as one unit: "13 окт. 2025 г." never splits across lines. */
fun String.unbreakable(): String = replace(' ', NBSP)

/**
 * "13 окт. 2025 г. – 5 нояб. 2025 г." that may wrap only after the dash, never inside a date:
 * "13 окт. 2025 г. –" / "5 нояб. 2025 г.".
 */
fun dateRange(from: String, to: String): String = "${from.unbreakable()}$NBSP– ${to.unbreakable()}"

/**
 * Full localized range in the medium date style: "14 дек. 2026 г." for one day,
 * "13 окт. 2025 г. – 5 нояб. 2026 г." otherwise. Never a hardcoded word like "to" between the dates.
 */
fun mediumRangeLabel(from: LocalDate, to: LocalDate, locale: Locale = Locale.getDefault()): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return if (from == to) from.format(formatter).unbreakable()
    else dateRange(from.format(formatter), to.format(formatter))
}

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

/** What wheels can choose, as short as it can be said: "Sep – Dec 2026", "Dec 2026", "5 – 16 Dec". The year of [today] is left out beside days. */
internal fun monthsOrDaysLabel(from: LocalDate, to: LocalDate, today: LocalDate, locale: Locale): String {
    fun month(date: LocalDate) = DateWheelsLogic.monthLabel(date.month, locale)
    fun day(date: LocalDate, year: Boolean) = "${date.dayOfMonth} ${month(date)}" + if (year) " ${date.year}" else ""
    val sameYear = from.year == to.year
    val sameMonth = sameYear && from.month == to.month
    if (from.dayOfMonth == 1 && to.plusDays(1).dayOfMonth == 1) return when {
        sameMonth -> "${month(from)} ${from.year}".unbreakable()
        else -> dateRange(if (sameYear) month(from) else "${month(from)} ${from.year}", "${month(to)} ${to.year}")
    }
    val year = !sameYear || to.year != today.year
    return when {
        from == to -> day(to, year).unbreakable()
        sameMonth -> dateRange(from.dayOfMonth.toString(), day(to, year))
        else -> dateRange(day(from, !sameYear), day(to, year))
    }
}
