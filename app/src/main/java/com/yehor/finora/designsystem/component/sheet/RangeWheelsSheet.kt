package com.yehor.finora.designsystem.component.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.button.trimTextAction
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.designsystem.component.input.CalendarMode
import com.yehor.finora.designsystem.component.input.CalendarPicker
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.Wheel
import com.yehor.finora.designsystem.component.input.WheelGroup
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hasDots
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

/**
 * One tap for a [range] that is often wanted. [onPick] applies it as what it is, a week or a month, not as its days.
 * [chosen] when the sheet opens on it.
 */
data class QuickRange(val label: String, val range: DateRangeResult, val chosen: Boolean = false, val onPick: () -> Unit)

/**
 * Range picker in a bottom sheet: FROM and TO month wheels, a count chip, quick options and a
 * confirm CTA. With [showExactDates] an "Exact dates" action switches to a range calendar that
 * confirms [DateRangeResult.Days]; without it [onConfirm] only ever gets [DateRangeResult.Months].
 */
@Composable
fun RangeWheelsSheet(
    initial: DateRangeResult,
    today: LocalDate,
    earliest: LocalDate?,
    quickOptions: List<QuickRange>,
    onConfirm: (DateRangeResult) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showExactDates: Boolean = false,
) {
    FinoraSheet(onDismiss = onDismiss, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RangeWheelsContent(initial, today, earliest, quickOptions, onConfirm, showExactDates = showExactDates)
        }
    }
}

/** Body of [RangeWheelsSheet] without the modal window, for the catalog and tests. */
@Composable
internal fun RangeWheelsContent(
    initial: DateRangeResult,
    today: LocalDate,
    earliest: LocalDate?,
    quickOptions: List<QuickRange>,
    onConfirm: (DateRangeResult) -> Unit,
    modifier: Modifier = Modifier,
    showExactDates: Boolean = false,
) {
    if (hasDots()) {
        PeriodWheelsContent(initial, today, earliest, quickOptions, onConfirm, modifier, showExactDates)
        return
    }
    val start = remember { RangeWheelsLogic.normalize(initial, today) }
    val startMonths = remember {
        when (start) {
            is DateRangeResult.Months -> start
            is DateRangeResult.Days -> RangeWheelsLogic.toMonths(start)
        }
    }
    // Saveable, so a rotation or a language switch keeps the mode and the picked range.
    // LocalDate and YearMonth are Serializable; the range is saved as its two ends.
    var calendar by rememberSaveable { mutableStateOf(RangeWheelsLogic.opensInCalendar(start, showExactDates, today)) }
    var fromMonth by rememberSaveable { mutableStateOf(startMonths.from) }
    var toMonth by rememberSaveable { mutableStateOf(startMonths.to) }
    var range by rememberSaveable(stateSaver = RangeSaver) {
        val days = start as? DateRangeResult.Days ?: RangeWheelsLogic.toDays(startMonths, today)
        mutableStateOf(CalendarMode.Range(days.start, days.end))
    }
    // Only grows, so the year wheels' indexes stay valid; takes in the years a calendar range brings.
    var years by rememberSaveable(stateSaver = YearsSaver) { mutableStateOf(wheelYears(today, earliest, startMonths)) }
    // The first date can arrive after the sheet opened; widen the wheels then (never shrink).
    LaunchedEffect(earliest) {
        years = RangeWheelsLogic.grow(years, wheelYears(today, earliest, DateRangeResult.Months(fromMonth, toMonth)))
    }
    val reduceMotion = rememberReduceMotion()

    fun toCalendar() {
        val months = DateRangeResult.Months(fromMonth, toMonth)
        val days = RangeWheelsLogic.normalize(RangeWheelsLogic.toDays(months, today), today) as DateRangeResult.Days
        range = CalendarMode.Range(days.start, days.end)
        calendar = true
    }

    fun toWheels() {
        val months = RangeWheelsLogic.toMonths(DateRangeResult.Days(range.start, range.end ?: range.start))
        years = RangeWheelsLogic.grow(years, wheelYears(today, earliest, months))
        fromMonth = months.from
        toMonth = months.to
        calendar = false
    }

    Column(modifier.padding(bottom = FinoraSpacing.lg)) {
        SheetHeader(
            stringResource(R.string.range_title),
            trailing = {
                if (calendar) {
                    val days = CalendarLogic.days(range.start, range.end ?: range.start)
                    CountChip(pluralStringResource(R.plurals.date_range_days, days, days), valid = true)
                } else {
                    MonthCountChip(RangeWheelsLogic.validate(fromMonth, toMonth, today))
                }
            },
        )
        if (quickOptions.isNotEmpty()) {
            Row(
                Modifier
                    .trimTarget()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            ) {
                quickOptions.forEach { FilterPill(label = it.label, active = false, onClick = it.onPick) }
            }
        }
        AnimatedContent(
            targetState = calendar,
            transitionSpec = { FinoraMotion.fadeThrough(reduceMotion) },
            label = "rangeMode",
        ) { inCalendar ->
            Column {
                if (showExactDates) {
                    TextAction(
                        stringResource(if (inCalendar) R.string.range_by_months else R.string.range_exact_dates),
                        onClick = { if (inCalendar) toWheels() else toCalendar() },
                        // Its text starts where the title does.
                        modifier = Modifier.trimTextAction().trimTarget(),
                    )
                }
                if (inCalendar) {
                    CalendarBody(range, onRange = { range = it }, today = today, onConfirm = onConfirm)
                } else {
                    WheelsBody(
                        from = fromMonth,
                        to = toMonth,
                        years = years,
                        today = today,
                        onFrom = { fromMonth = it },
                        onTo = { toMonth = it },
                        onConfirm = onConfirm,
                    )
                }
            }
        }
    }
}

/** Saves a calendar range as its two ends (LocalDate is Serializable; the end may be null). */
private val RangeSaver: Saver<CalendarMode.Range, Any> = listSaver(
    save = { listOf(it.start, it.end) },
    restore = { CalendarMode.Range(it[0] as LocalDate, it[1]) },
)

private val YearsSaver: Saver<List<Int>, Any> = listSaver(save = { it }, restore = { it })

/** [RangeWheelsLogic.years], widened back to the years of [months]; always ends at the current year. */
private fun wheelYears(today: LocalDate, earliest: LocalDate?, months: DateRangeResult.Months): List<Int> {
    val base = RangeWheelsLogic.years(today, earliest)
    return (minOf(base.first(), months.from.year, months.to.year)..today.year).toList()
}

@Composable
private fun CalendarBody(
    range: CalendarMode.Range,
    onRange: (CalendarMode.Range) -> Unit,
    today: LocalDate,
    onConfirm: (DateRangeResult) -> Unit,
) {
    Column {
        CalendarPicker(
            mode = range,
            onChange = { (it as? CalendarMode.Range)?.let(onRange) },
            maxDate = today,
            today = today,
            modifier = Modifier.padding(top = FinoraSpacing.sm),
        )
        val end = range.end
        PrimaryButton(
            text = if (end == null) {
                stringResource(R.string.calendar_choose_end)
            } else {
                val days = CalendarLogic.days(range.start, end)
                stringResource(R.string.date_range_apply, pluralStringResource(R.plurals.date_range_days, days, days))
            },
            onClick = { if (end != null) onConfirm(DateRangeResult.Days(range.start, end)) },
            enabled = end != null,
            modifier = Modifier.padding(top = FinoraSpacing.lg),
        )
    }
}

@Composable
private fun WheelsBody(
    from: YearMonth,
    to: YearMonth,
    years: List<Int>,
    today: LocalDate,
    onFrom: (YearMonth) -> Unit,
    onTo: (YearMonth) -> Unit,
    onConfirm: (DateRangeResult) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthNames = remember(locale) { Month.entries.map { it.getDisplayName(TextStyle.SHORT, locale) } }
    val yearLabels = remember(years) { years.map { it.toString() } }
    val current = YearMonth.from(today)
    val validity = RangeWheelsLogic.validate(from, to, today)
    fun label(ym: YearMonth) = "${monthNames[ym.monthValue - 1]} ${ym.year}"

    Column {
        Row(Modifier
            .fillMaxWidth()
            .padding(top = FinoraSpacing.lg)) {
            WheelHeading(stringResource(R.string.range_from), Modifier.weight(1f))
            Box(Modifier.width(Dimens.Sheet.WheelsArrowWidth))
            WheelHeading(stringResource(R.string.range_to), Modifier.weight(1f))
        }
        WheelGroup(Modifier.padding(top = FinoraSpacing.sm)) {
            Wheel(
                items = monthNames,
                selected = from.monthValue - 1,
                onSelect = { onFrom(from.withMonth(it + 1)) },
                selectedColor = MaterialTheme.colorScheme.onSurface,
                isDisabled = { from.withMonth(it + 1).isAfter(current) },
                modifier = Modifier.weight(1f),
            )
            Wheel(
                items = yearLabels,
                selected = years.indexOf(from.year).coerceAtLeast(0),
                onSelect = { onFrom(from.withYear(years[it])) },
                selectedColor = MaterialTheme.colorScheme.onSurface,
                isDisabled = { from.withYear(years[it]).isAfter(current) },
                modifier = Modifier.weight(1f),
            )
            Text("→", color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(Dimens.Sheet.WheelsArrowWidth))
            Wheel(
                items = monthNames,
                selected = to.monthValue - 1,
                onSelect = { onTo(to.withMonth(it + 1)) },
                selectedColor = MaterialTheme.colorScheme.primary,
                isDisabled = { to.withMonth(it + 1).isAfter(current) },
                modifier = Modifier.weight(1f),
            )
            Wheel(
                items = yearLabels,
                selected = years.indexOf(to.year).coerceAtLeast(0),
                onSelect = { onTo(to.withYear(years[it])) },
                selectedColor = MaterialTheme.colorScheme.primary,
                isDisabled = { to.withYear(years[it]).isAfter(current) },
                modifier = Modifier.weight(1f),
            )
        }
        PrimaryButton(
            text = when (validity) {
                is RangeValidity.Valid -> if (from == to) {
                    stringResource(R.string.range_show_one, label(from))
                } else {
                    stringResource(R.string.range_show, label(from), label(to))
                }
                RangeValidity.EndBeforeStart -> stringResource(R.string.range_invalid_order)
                RangeValidity.InFuture -> stringResource(R.string.range_in_future)
            },
            onClick = { onConfirm(DateRangeResult.Months(from, to)) },
            enabled = validity is RangeValidity.Valid,
            modifier = Modifier.padding(top = FinoraSpacing.lg),
        )
    }
}

@Composable
private fun WheelHeading(text: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) { Overline(text) }
}

@Composable
private fun MonthCountChip(validity: RangeValidity) {
    val text = when (validity) {
        is RangeValidity.Valid -> pluralStringResource(R.plurals.range_months_count, validity.months, validity.months)
        RangeValidity.EndBeforeStart -> stringResource(R.string.range_invalid_order)
        RangeValidity.InFuture -> stringResource(R.string.range_in_future)
    }
    CountChip(text, valid = validity is RangeValidity.Valid)
}

@Composable
private fun CountChip(text: String, valid: Boolean) {
    val color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.finance.negative
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = FinoraAlpha.SOFT), PillShape)
            .padding(horizontal = FinoraSpacing.sm, vertical = FinoraSpacing.xs),
    )
}
