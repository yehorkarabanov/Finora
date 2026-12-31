package com.yehor.finora.designsystem.component.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.designsystem.component.input.DateWheelsLogic
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.MonthDayLabels
import com.yehor.finora.designsystem.component.input.Wheel
import com.yehor.finora.designsystem.component.input.WheelGroup
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * [RangeWheelsSheet] in a look with dots: the title says how much is chosen, months and exact days are the same four wheels,
 * and a quick range only turns them. "Done" applies whatever they show.
 */
@Composable
internal fun PeriodWheelsContent(
    initial: DateRangeResult,
    today: LocalDate,
    earliest: LocalDate?,
    quickOptions: List<QuickRange>,
    onConfirm: (DateRangeResult) -> Unit,
    modifier: Modifier = Modifier,
    showExactDates: Boolean = false,
    /** See [SheetHeader]. */
    onBack: (() -> Unit)? = null,
) {
    val opened = remember { quickOptions.firstOrNull { it.chosen }?.range ?: initial }
    val start = remember { RangeWheelsLogic.normalize(opened, today) }
    val startDays = remember { RangeWheelsLogic.daysOf(start, today) }
    var exact by rememberSaveable {
        mutableStateOf(RangeWheelsLogic.opensInCalendar(start, showExactDates, today) || (start is DateRangeResult.Days && opened !== initial))
    }
    // One pair of dates for both kinds of wheels: back from the months the exact days are still there.
    var from by rememberSaveable { mutableStateOf(startDays.start) }
    var to by rememberSaveable { mutableStateOf(startDays.end) }
    var tapped by rememberSaveable { mutableIntStateOf(quickOptions.indexOfFirst { it.chosen }) }

    val days = DateRangeResult.Days(from, to)
    val result = if (exact) days else RangeWheelsLogic.toMonths(days)
    val ranges = remember(quickOptions, today) { quickOptions.map { RangeWheelsLogic.normalize(it.range, today) } }
    // Two quick ranges can be the same days, on a Monday or in January: the tapped one is meant.
    val shown = if (ranges.getOrNull(tapped) == result) tapped else ranges.indexOf(result)
    // The wheels reach the first data, the range they open on and every quick one.
    val firstYear = remember(earliest, today) {
        (ranges + start).minOf { RangeWheelsLogic.daysOf(it, today).start.year }.coerceAtMost(earliest?.year ?: today.year)
    }
    val reduceMotion = rememberReduceMotion()
    val valid = !to.isBefore(from)

    Column(modifier.padding(bottom = FinoraSpacing.lg)) {
        SheetHeader(
            when {
                !valid -> stringResource(R.string.range_invalid_order)
                exact -> CalendarLogic.days(from, to).let { pluralStringResource(R.plurals.date_range_days, it, it) }
                else -> (ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)).toInt() + 1).let { pluralStringResource(R.plurals.range_months_count, it, it) }
            },
            trailing = {
                if (showExactDates) SheetAction(stringResource(if (exact) R.string.range_by_months else R.string.range_exact_dates), onClick = { exact = !exact })
            },
            onBack = onBack,
        )
        if (quickOptions.isNotEmpty()) {
            Row(Modifier.padding(top = FinoraSpacing.sm).trimTarget().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(FinoraSpacing.sm)) {
                quickOptions.forEachIndexed { index, quick ->
                    FilterPill(quick.label, active = index == shown, strong = true, onClick = {
                        val range = ranges[index]
                        val turned = RangeWheelsLogic.daysOf(range, today)
                        from = turned.start
                        to = turned.end
                        exact = range is DateRangeResult.Days
                        tapped = index
                    })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.lg)) {
            Heading(stringResource(R.string.range_from), Modifier.weight(1f))
            Box(Modifier.width(Dimens.Sheet.WheelsArrowWidth))
            Heading(stringResource(R.string.range_to), Modifier.weight(1f))
        }
        AnimatedContent(exact, transitionSpec = { FinoraMotion.fadeThrough(reduceMotion) }, label = "periodWheels") { byDays ->
            WheelGroup {
                End(from, firstYear, today, byDays, stringResource(R.string.range_from), last = false) { from = it }
                Box(Modifier.width(Dimens.Sheet.WheelsArrowWidth), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Next, contentDescription = null, Modifier.size(IconSize.Small), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                End(to, firstYear, today, byDays, stringResource(R.string.range_to), last = true) { to = it }
            }
        }
        PrimaryButton(
            stringResource(R.string.selector_done),
            // A tapped quick range is told as itself: "this week" goes on with the next week, seven dates do not.
            onClick = { if (shown >= 0 && shown == tapped) quickOptions[shown].onPick() else onConfirm(result) },
            enabled = valid,
            modifier = Modifier.padding(top = FinoraSpacing.lg),
        )
    }
}

/** The two wheels of one end of the range. By months the [last] end is the last day of its month, or [today]. */
@Composable
private fun RowScope.End(date: LocalDate, firstYear: Int, today: LocalDate, byDays: Boolean, name: String, last: Boolean, onDate: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val month = YearMonth.from(date)
    val current = YearMonth.from(today)
    val monthName = "$name, ${stringResource(R.string.period_month)}"
    if (byDays) {
        val first = YearMonth.of(firstYear, 1)
        // The months run on through the years; the year is written where it is not this one.
        val months = remember(first, current, locale) {
            (0..ChronoUnit.MONTHS.between(first, current)).map(first::plusMonths).map {
                DateWheelsLogic.monthLabel(it.month, locale) + if (it.year == current.year) "" else " ${it.year}"
            }
        }
        Wheel(
            items = MonthDayLabels,
            selected = date.dayOfMonth - 1,
            onSelect = { onDate(DateWheelsLogic.withDay(date, it + 1, today)) },
            modifier = Modifier.weight(DAY_WEIGHT),
            isDisabled = { DateWheelsLogic.isNoDay(month, it + 1, today) },
            contentDescription = "$name, ${stringResource(R.string.wheel_day)}",
            dots = FigureSize.Pair,
        )
        Wheel(
            items = months,
            selected = ChronoUnit.MONTHS.between(first, month).toInt(),
            onSelect = { onDate(DateWheelsLogic.inMonth(first.plusMonths(it.toLong()), date.dayOfMonth, today)) },
            modifier = Modifier.weight(1f),
            contentDescription = monthName,
        )
    } else {
        val months = remember(locale) { DateWheelsLogic.monthLabels(locale) }
        val years = remember(firstYear, current) { (firstYear..current.year).map { it.toString() } }
        fun choose(wanted: YearMonth) {
            val chosen = minOf(wanted, current)
            onDate(if (last) minOf(chosen.atEndOfMonth(), today) else chosen.atDay(1))
        }
        Wheel(
            items = months,
            selected = month.monthValue - 1,
            onSelect = { choose(month.withMonth(it + 1)) },
            modifier = Modifier.weight(1f),
            isDisabled = { month.withMonth(it + 1) > current },
            contentDescription = monthName,
        )
        Wheel(
            items = years,
            selected = month.year - firstYear,
            onSelect = { choose(month.withYear(firstYear + it)) },
            modifier = Modifier.weight(1f),
            contentDescription = "$name, ${stringResource(R.string.period_year)}",
            dots = FigureSize.Pair,
        )
    }
}

/** Two digits need less room than a month that can bring its year. */
private const val DAY_WEIGHT = 0.7f

@Composable
private fun Heading(text: String, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) { Overline(text, quiet = true) }
