package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the wheels of dates say and where they may stop. */
internal object DateWheelsLogic {
    /** Today and the days of the week before it: a turn or two of the wheel away. */
    private const val NEAR_DAYS = 7

    /** The wheel of days reaches back to here, or to an older date that it opens on. */
    fun firstDay(date: LocalDate): LocalDate = minOf(date, LocalDate.of(CalendarLogic.MIN_YEAR, 1, 1))

    fun isNear(date: LocalDate, today: LocalDate): Boolean = ChronoUnit.DAYS.between(date, today) in 0 until NEAR_DAYS

    /** "Mon, 28 Dec" in the year of [today], otherwise "14 Mar 2024". */
    fun dayLabel(date: LocalDate, today: LocalDate, locale: Locale): String =
        plain(date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE, d MMM" else "d MMM yyyy", locale)), locale)

    fun monthLabels(locale: Locale): List<String> = Month.entries.map { monthLabel(it, locale) }

    fun monthLabel(month: Month, locale: Locale): String = month.getDisplayName(TextStyle.SHORT, locale).replace(".", "")

    /** "Thursday", as a title. */
    fun weekday(date: LocalDate, locale: Locale): String = CalendarLogic.capitalized(date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale), locale)

    /** [day] of the month of [date]: the last one of a shorter month, and never after [maxDate]. */
    fun withDay(date: LocalDate, day: Int, maxDate: LocalDate?): LocalDate = inMonth(YearMonth.from(date), day, maxDate)

    /** The day of [date] in [month], by the same rules. */
    fun inMonth(month: YearMonth, day: Int, maxDate: LocalDate?): LocalDate {
        val date = month.atDay(day.coerceAtMost(month.lengthOfMonth()))
        return if (maxDate != null && date > maxDate) maxDate else date
    }

    /** A row of the wheel of days that has no date behind it. */
    fun isNoDay(month: YearMonth, day: Int, maxDate: LocalDate?): Boolean =
        day > month.lengthOfMonth() || (maxDate != null && month.atDay(day) > maxDate)

    fun isNoMonth(month: YearMonth, maxDate: LocalDate?): Boolean = maxDate != null && month.atDay(1) > maxDate

    private fun plain(text: String, locale: Locale) = CalendarLogic.capitalized(text.replace(".", ""), locale)
}

/** The days from [first] to [last], each written only when it comes into view. */
internal class DayList(private val first: LocalDate, last: LocalDate, private val label: (LocalDate) -> String) : AbstractList<String>() {
    override val size = CalendarLogic.days(first, last)

    override fun get(index: Int): String = label(dateAt(index))

    fun dateAt(index: Int): LocalDate = first.plusDays(index.toLong())

    fun placeOf(date: LocalDate): Int = ChronoUnit.DAYS.between(first, date).toInt()
}

/** The digits of the days of a month, for a wheel. */
internal val MonthDayLabels = (1..31).map { it.toString() }

/** Day, hours and minutes on one line. Days end at [maxDate]. */
@Composable
internal fun DayTimeWheels(
    date: LocalDate,
    time: LocalTime,
    today: LocalDate,
    maxDate: LocalDate,
    onDate: (LocalDate) -> Unit,
    onTime: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val todayWord = stringResource(R.string.transactions_day_today)
    val yesterdayWord = stringResource(R.string.transactions_day_yesterday)
    val days = remember(today, maxDate, locale, todayWord, yesterdayWord) {
        DayList(DateWheelsLogic.firstDay(date), maxDate) {
            when (it) {
                today -> todayWord
                today.minusDays(1) -> yesterdayWord
                else -> DateWheelsLogic.dayLabel(it, today, locale)
            }
        }
    }
    WheelGroup(modifier) {
        Wheel(
            items = days,
            selected = days.placeOf(date),
            onSelect = { onDate(days.dateAt(it)) },
            modifier = Modifier.weight(DAY_WEIGHT).padding(start = FinoraSpacing.xs),
            contentDescription = stringResource(R.string.wheel_day),
            align = Alignment.CenterStart,
        )
        TimeWheels(time.hour, time.minute, { hour, minute -> onTime(LocalTime.of(hour, minute)) })
    }
}

/** The day takes the room of two wheels of the time. */
private const val DAY_WEIGHT = 2f

/** Day, month and year on one line, up to [maxDate]: any date is three movements away. */
@Composable
internal fun DateWheels(date: LocalDate, maxDate: LocalDate?, onDate: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val months = remember(locale) { DateWheelsLogic.monthLabels(locale) }
    val firstYear = remember { DateWheelsLogic.firstDay(date).year }
    val years = remember(maxDate) { (firstYear..(maxDate?.year ?: CalendarLogic.MAX_YEAR)).map { it.toString() } }
    val month = YearMonth.from(date)
    WheelGroup(modifier) {
        Wheel(
            items = MonthDayLabels,
            selected = date.dayOfMonth - 1,
            onSelect = { onDate(DateWheelsLogic.withDay(date, it + 1, maxDate)) },
            modifier = Modifier.weight(1f),
            isDisabled = { DateWheelsLogic.isNoDay(month, it + 1, maxDate) },
            contentDescription = stringResource(R.string.wheel_day),
            dots = FigureSize.Card,
        )
        Wheel(
            items = months,
            selected = date.monthValue - 1,
            onSelect = { onDate(DateWheelsLogic.inMonth(month.withMonth(it + 1), date.dayOfMonth, maxDate)) },
            modifier = Modifier.weight(1f),
            isDisabled = { DateWheelsLogic.isNoMonth(month.withMonth(it + 1), maxDate) },
            contentDescription = stringResource(R.string.period_month),
        )
        Wheel(
            items = years,
            selected = date.year - firstYear,
            onSelect = { onDate(DateWheelsLogic.inMonth(month.withYear(firstYear + it), date.dayOfMonth, maxDate)) },
            modifier = Modifier.weight(YEAR_WEIGHT),
            contentDescription = stringResource(R.string.period_year),
            dots = FigureSize.Card,
        )
    }
}

/** Four digits in dots are wider than two. */
private const val YEAR_WEIGHT = 1.4f
