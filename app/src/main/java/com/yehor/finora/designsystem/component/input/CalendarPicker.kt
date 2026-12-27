package com.yehor.finora.designsystem.component.input

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.dots.hasDots
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.selection
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val CellHeight = FinoraSize.touch

/** Circle of the selected day and height of the range band, inside a [CellHeight] cell. */
private val MarkSize = 40.dp

/** The row of weekday letters above the grid. */
private val WeekdayRowHeight = 32.dp

/** Outline of today: heavier than a hairline, lighter than a selection ring. */
private val TodayRing = 1.5.dp
private const val MAX_WEEKS = 6

/** Which part of a cell the range band covers. */
private enum class Band { None, Full, Leading, Trailing }

/**
 * Finora calendar: a single date or a range. Day grid pages by month (swipe or arrows); the header
 * title opens a month grid. Days outside [minDate]..[maxDate] stay visible, dimmed and inert.
 */
@Composable
fun CalendarPicker(
    mode: CalendarMode,
    onChange: (CalendarMode) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
    today: LocalDate = LocalDate.now(),
) {
    val locale = LocalConfiguration.current.locales[0]
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val bounds = remember(minDate, maxDate) { CalendarLogic.monthBounds(minDate, maxDate) }
    val pageCount = ChronoUnit.MONTHS.between(bounds.start, bounds.endInclusive).toInt() + 1
    fun monthAt(page: Int): YearMonth = bounds.start.plusMonths(page.toLong())
    fun pageOf(month: YearMonth): Int = ChronoUnit.MONTHS.between(bounds.start, month).toInt().coerceIn(0, pageCount - 1)

    var displayed by rememberSaveable { mutableStateOf(CalendarLogic.initialMonth(mode, minDate, maxDate)) }
    var showMonths by rememberSaveable { mutableStateOf(false) }
    var gridYear by rememberSaveable { mutableIntStateOf(displayed.year) }
    val pager = rememberPagerState(initialPage = pageOf(displayed)) { pageCount }
    LaunchedEffect(pager, bounds) {
        snapshotFlow { pager.currentPage }.collect { displayed = monthAt(it) }
    }

    // Follow a date set from outside (a "Now" action, a clamp). The user's own taps are always on the
    // displayed month, so moving only when the month differs never jumps the view under a tap.
    var lastMode by remember { mutableStateOf(mode) }
    LaunchedEffect(mode) {
        val moved = movedDate(lastMode, mode)
        lastMode = mode
        if (moved == null) return@LaunchedEffect
        val month = YearMonth.from(moved).coerceIn(bounds.start, bounds.endInclusive)
        if (month == displayed) return@LaunchedEffect
        when {
            showMonths -> {
                displayed = month
                pager.requestScrollToPage(pageOf(month))
            }
            reduceMotion -> pager.scrollToPage(pageOf(month))
            else -> pager.animateScrollToPage(pageOf(month))
        }
    }

    fun step(delta: Int) {
        scope.launch {
            val target = (pager.targetPage + delta).coerceIn(0, pageCount - 1)
            if (reduceMotion) pager.scrollToPage(target) else pager.animateScrollToPage(target)
        }
    }

    Column(modifier.fillMaxWidth()) {
        CalendarHeader(
            title = CalendarLogic.monthTitle(displayed, locale),
            showArrows = !showMonths,
            prevEnabled = displayed > bounds.start,
            nextEnabled = displayed < bounds.endInclusive,
            onPrev = { step(-1) },
            onNext = { step(1) },
            onTitle = {
                if (!showMonths) gridYear = displayed.year
                showMonths = !showMonths
            },
        )
        AnimatedContent(
            targetState = showMonths,
            transitionSpec = {
                val spec = if (reduceMotion) FinoraMotion.reducedFade<Float>() else FinoraMotion.fade()
                (fadeIn(spec) togetherWith fadeOut(spec)).using(null)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(WeekdayRowHeight + CellHeight * MAX_WEEKS),
            label = "calendarGrid",
        ) { months ->
            if (months) {
                MonthGrid(
                    year = gridYear,
                    onYear = { gridYear = it },
                    displayed = displayed,
                    bounds = bounds,
                    minDate = minDate,
                    maxDate = maxDate,
                    locale = locale,
                    onPick = { month ->
                        displayed = month
                        pager.requestScrollToPage(pageOf(month))
                        showMonths = false
                    },
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    WeekdayRow(locale)
                    HorizontalPager(
                        state = pager,
                        beyondViewportPageCount = 0,
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth().height(CellHeight * MAX_WEEKS),
                    ) { page ->
                        MonthDays(monthAt(page), mode, onChange, minDate, maxDate, today, locale)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarHeader(
    title: String,
    showArrows: Boolean,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTitle: () -> Unit,
) {
    val chooseMonth = stringResource(R.string.calendar_choose_month)
    val titleInteraction = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (showArrows) {
            RoundIconButton(AppIcons.Previous, stringResource(R.string.calendar_prev_month), onPrev, enabled = prevEnabled)
        } else {
            Spacer(Modifier.size(FinoraSize.touch))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .heightIn(min = FinoraSize.touch)
                    .pressScale(titleInteraction)
                    .clip(PillShape)
                    .clickable(interactionSource = titleInteraction, indication = ripple(), role = Role.Button, onClick = onTitle)
                    .semantics { contentDescription = "$title, $chooseMonth" }
                    .padding(start = FinoraSpacing.md, end = FinoraSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Icon(AppIcons.Dropdown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showArrows) {
            RoundIconButton(AppIcons.Next, stringResource(R.string.calendar_next_month), onNext, enabled = nextEnabled)
        } else {
            Spacer(Modifier.size(FinoraSize.touch))
        }
    }
}

@Composable
private fun WeekdayRow(locale: Locale) {
    val labels = remember(locale) { CalendarLogic.weekdayLabels(locale) }
    Row(Modifier.fillMaxWidth().height(WeekdayRowHeight), verticalAlignment = Alignment.CenterVertically) {
        labels.forEach { label ->
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun MonthDays(
    month: YearMonth,
    mode: CalendarMode,
    onChange: (CalendarMode) -> Unit,
    minDate: LocalDate?,
    maxDate: LocalDate?,
    today: LocalDate,
    locale: Locale,
) {
    val firstDay = remember(locale) { CalendarLogic.firstDayOfWeek(locale) }
    val weeks = remember(month, firstDay) { CalendarLogic.weeks(month, firstDay) }
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    val haptics = LocalHapticFeedback.current
    val marks = if (hasDots()) LocalDayMarks.current?.of(month).orEmpty() else emptyMap()
    Column(Modifier.fillMaxWidth()) {
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth().height(CellHeight)) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(
                            day = date.dayOfMonth.toString(),
                            description = date.format(formatter),
                            mark = marks[date] ?: 0f,
                            selected = isEndpoint(mode, date),
                            band = bandOf(mode, date),
                            today = date == today,
                            enabled = CalendarLogic.isSelectable(date, minDate, maxDate),
                            onClick = {
                                when (mode) {
                                    is CalendarMode.Single -> onChange(CalendarMode.Single(date))
                                    is CalendarMode.Range -> {
                                        val next = CalendarLogic.tapRange(mode, date)
                                        if (next.end != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onChange(next)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** The date the view should show after [prev] became [next]: a new single date, a new start, or a newly set end. */
private fun movedDate(prev: CalendarMode, next: CalendarMode): LocalDate? = when (next) {
    is CalendarMode.Single -> next.date.takeIf { prev !is CalendarMode.Single || prev.date != next.date }
    is CalendarMode.Range -> when {
        prev !is CalendarMode.Range || prev.start != next.start -> next.start
        next.end != null && next.end != prev.end -> next.end
        else -> null
    }
}

private fun isEndpoint(mode: CalendarMode, date: LocalDate): Boolean = when (mode) {
    is CalendarMode.Single -> date == mode.date
    is CalendarMode.Range -> date == mode.start || date == mode.end
}

private fun bandOf(mode: CalendarMode, date: LocalDate): Band {
    if (mode !is CalendarMode.Range) return Band.None
    val end = mode.end ?: return Band.None
    if (end == mode.start) return Band.None
    return when {
        date == mode.start -> Band.Trailing
        date == end -> Band.Leading
        date > mode.start && date < end -> Band.Full
        else -> Band.None
    }
}

@Composable
private fun DayCell(
    day: String,
    description: String,
    /** Strength of the dot under it; 0 for none. */
    mark: Float,
    selected: Boolean,
    band: Band,
    today: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val selection = MaterialTheme.selection
    val bandColor = selection.soft
    val interaction = remember { MutableInteractionSource() }
    val spoken = if (mark > 0f) stringResource(R.string.calendar_day_spending, description) else description
    Box(
        modifier = modifier
            .height(CellHeight)
            .drawBehind { drawBand(band, bandColor) }
            .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = spoken
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        val circle = Modifier
            .sizeIn(maxWidth = MarkSize, maxHeight = MarkSize)
            .pressScale(interaction)
            .aspectRatio(1f)
            .clip(CircleShape)
            .let {
                when {
                    selected -> it.background(selection.solid, CircleShape)
                    today -> it.border(TodayRing, MaterialTheme.mark, CircleShape)
                    else -> it
                }
            }
            .dayMark(mark, if (selected) selection.onSolid else scheme.onSurface)
            .indication(interaction, ripple())
        Box(circle, contentAlignment = Alignment.Center) {
            Text(
                day,
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    selected -> selection.onSolid
                    today -> scheme.primary
                    else -> scheme.onSurface
                },
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** The band is as tall as the mark; endpoints carry the half facing the range, so neighbours join without gaps. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBand(band: Band, color: Color) {
    if (band == Band.None) return
    val height = MarkSize.toPx().coerceAtMost(size.height)
    val top = (size.height - height) / 2
    val half = size.width / 2
    val trailingIsRight = layoutDirection == LayoutDirection.Ltr
    val (left, width) = when (band) {
        Band.Full -> 0f to size.width
        Band.Trailing -> (if (trailingIsRight) half else 0f) to half
        Band.Leading -> (if (trailingIsRight) 0f else half) to half
        Band.None -> return
    }
    drawRect(color, topLeft = Offset(left, top), size = Size(width, height))
}

@Composable
private fun MonthGrid(
    year: Int,
    onYear: (Int) -> Unit,
    displayed: YearMonth,
    bounds: ClosedRange<YearMonth>,
    minDate: LocalDate?,
    maxDate: LocalDate?,
    locale: Locale,
    onPick: (YearMonth) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(
                AppIcons.Previous,
                stringResource(R.string.calendar_prev_year),
                { onYear(year - 1) },
                enabled = year > bounds.start.year,
            )
            Text(
                year.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            RoundIconButton(
                AppIcons.Next,
                stringResource(R.string.calendar_next_year),
                { onYear(year + 1) },
                enabled = year < bounds.endInclusive.year,
            )
        }
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            (1..12).chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { m ->
                        val month = YearMonth.of(year, m)
                        MonthCell(
                            label = CalendarLogic.capitalized(month.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale), locale),
                            selected = month == displayed,
                            enabled = month in bounds && CalendarLogic.isMonthSelectable(month, minDate, maxDate),
                            onClick = { onPick(month) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCell(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(CellHeight)
            .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .padding(horizontal = FinoraSpacing.xs)
                .fillMaxWidth()
                .height(MarkSize)
                .pressScale(interaction)
                .clip(PillShape)
                .let { if (selected) it.background(MaterialTheme.selection.solid, PillShape) else it }
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.selection.onSolid else scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
