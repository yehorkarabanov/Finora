package com.yehor.finora.ui.recurring

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.chart.StepsLine
import com.yehor.finora.designsystem.chart.TimeStep
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.FactRow
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.widgetFigure
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.OverlineStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.RecurrenceRule
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.RecurringSchedule
import com.yehor.finora.domain.recurring.ScheduleDisplayState
import com.yehor.finora.domain.recurring.displayState
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.common.shortNumber
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The schedules in a look with widgets.

/** "1 Jan", with its year only when that is not plain: further from [today] than [NEAR_MONTHS]. */
@Composable
internal fun shortDay(date: LocalDate, today: LocalDate): String {
    val near = date > today.minusMonths(NEAR_MONTHS) && date < today.plusMonths(NEAR_MONTHS)
    return stepDateLabel(date, if (near) date else today, LocalConfiguration.current.locales[0])
}

private const val NEAR_MONTHS = 11L

/**
 * What the next 30 days take and bring, for each currency: both sums, whose dots explain the line of days under them. A day is red
 * when money goes and green when it comes. Silent: the rows below say each date.
 */
@Composable
internal fun ThirtyDaysWidget(upcoming: List<UpcomingItem>, today: LocalDate, modifier: Modifier = Modifier) {
    val shown = remember(upcoming, today) { thirtyDaysByCurrency(upcoming, today) }
    val scheme = MaterialTheme.colorScheme
    val out = MaterialTheme.mark
    val income = MaterialTheme.finance.income
    FigureCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
            shown.forEach { currency ->
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    WidgetRow(
                        { DaysSum(stringResource(R.string.recurring_next30_out), currency.totals.out, out) },
                        { DaysSum(stringResource(R.string.recurring_next30_in), currency.totals.income, income) },
                    )
                    val none = scheme.onSurface.copy(alpha = FinoraAlpha.SOFT)
                    PartsLine(
                        currency.days.mapIndexed { ahead, kind ->
                            LinePart(
                                ahead, 1.0,
                                when (kind) {
                                    null -> none
                                    TransactionKind.INCOME -> income
                                    else -> out
                                },
                            )
                        },
                        play = true,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), Arrangement.SpaceBetween) {
            listOf(stringResource(R.string.recurring_due_today), shortDay(today.plusDays(30), today)).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DaysSum(label: String, sum: Money, dot: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(FinoraSpacing.sm)) {
        Overline(label, Modifier.widgetFigure().labelDot(dot, OverlineStyle), quiet = true)
        MainFigure(shortNumber(sum), FigureSize.Sum, AmountStyle, MaterialTheme.colorScheme.onSurface, Modifier.widgetFigure(), symbol = sum.currency.symbol)
    }
}

/** One schedule: when it is due next, or in red what keeps it from being recorded. A paused one has a button to go on. */
@Composable
internal fun ScheduleRow(row: RecurringRow, today: LocalDate, onOpen: (Long) -> Unit) {
    val schedule = row.schedule
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val amount = RecurringListLogic.signedAmount(schedule.kind, schedule.money)
    val line = RecurringListLogic.statusLine(row)
    val open = { onOpen(schedule.id) }
    if (line is StatusLine.Next) {
        MoneyRow(
            icon = { RecurringScheduleBadge(schedule) },
            title = schedule.name,
            subtitle = dueText(line.date, today),
            amounts = listOf(amount),
            note = shortDay(line.date, today),
            amountColor = recurringSignedAmountColor(schedule.kind),
            titleWeight = FontWeight.SemiBold,
            onClick = open,
        )
        return
    }
    val blocked = line is StatusLine.Blocked
    val paused = line is StatusLine.Paused
    // Beside a button there is less room for the amount too.
    val large = if (paused) isTight() else isLargeText()
    val money = @Composable { AmountText(amount, AmountStyle, quiet, animate = false) }
    ListRow(
        icon = { Box(if (blocked) Modifier else Modifier.alpha(FinoraAlpha.MUTED)) { RecurringScheduleBadge(schedule) } },
        title = schedule.name,
        // Beside the amount and the button there is little room: these stand under both.
        subtitle = if (blocked || paused) null else statusLineText(line),
        titleWeight = FontWeight.SemiBold,
        titleColor = if (blocked) Color.Unspecified else quiet,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                if (!large) money()
                // Resuming can need a choice about the times that came due, which the page of the schedule offers.
                if (paused) RoundIconButton(AppIcons.Resume, stringResource(R.string.recurring_action_resume), open, raised = true)
            }
        },
        onClick = open,
        role = Role.Button,
        below = if (blocked || paused || large) {
            {
                val small = MaterialTheme.typography.bodySmall
                if (blocked) Text(statusLineText(line), Modifier.labelDot(MaterialTheme.mark, small), style = small, color = quiet)
                if (paused) Text(ruleText(schedule.rule), style = small, color = quiet)
                if (large) money()
            }
        } else {
            null
        },
    )
}

/** As long as the name of a month is under a circle: "Feb", not "Febr". */
private const val MONTH_LETTERS = 3

/** "Jan" for what comes by months, "15" by weeks and days, "2027" by years. */
internal fun stepLabel(date: LocalDate, rule: RecurrenceRule, locale: Locale): String {
    val pattern = when (rule.unit) {
        RecurrenceUnit.DAY, RecurrenceUnit.WEEK -> "d"
        RecurrenceUnit.MONTH -> if (rule.interval % 12 == 0) "yyyy" else "LLL"
        RecurrenceUnit.YEAR -> "yyyy"
    }
    val label = DateTimeFormatter.ofPattern(pattern, locale).format(date)
    return if (pattern == "LLL") label.take(MONTH_LETTERS) else label
}

/** How often and when next, the amount, and a circle for each of the last times and the next ones. */
@Composable
internal fun PaymentWidget(
    schedule: RecurringSchedule,
    history: List<HistoryRow>,
    upcoming: List<LocalDate>,
    today: LocalDate,
    blocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val state = schedule.displayState()
    val paused = state == ScheduleDisplayState.PAUSED
    val next = schedule.nextDate ?: schedule.startDate
    val rule = ruleText(schedule.rule)
    FigureCard(modifier) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(FinoraSpacing.md),
            Alignment.CenterVertically,
        ) {
            RecurringScheduleBadge(schedule)
            Column(Modifier.weight(1f)) {
                Text(if (paused) stringResource(R.string.recurring_status_paused) else rule, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    when {
                        paused -> rule
                        state == ScheduleDisplayState.ENDED -> stringResource(R.string.recurring_status_ended, shortDay(schedule.endDate ?: schedule.startDate, today))
                        blocked -> shortDay(next, today)
                        else -> "${shortDay(next, today)}, ${dueText(next, today)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        MainFigure(
            RecurringListLogic.signedAmount(schedule.kind, schedule.money),
            FigureSize.Hero,
            MaterialTheme.typography.headlineMedium,
            scheme.onSurface,
            Modifier.padding(top = FinoraSpacing.sm).figureAir().shrinkToFit(),
        )
        val steps = RecurringDetailLogic.steps(schedule, history, upcoming)
        if (steps.isNotEmpty()) {
            val dates = upcoming.map { shortDay(it, today) }
            StepsLine(
                steps.map { (date, mark) -> TimeStep(stepLabel(date, schedule.rule, locale), mark) },
                // The past ones are the history, further down.
                description = if (dates.isEmpty()) "" else (listOf(stringResource(R.string.recurring_detail_upcoming)) + dates).joinToString(),
                Modifier.padding(top = FinoraSpacing.md),
            )
        }
    }
}

/** What the payment's card has not said: whose money it is, what for, and until when. */
@Composable
internal fun ScheduleFacts(schedule: RecurringSchedule, category: String, ends: String) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = FinoraSpacing.xs)) {
            FactRow(stringResource(R.string.recurring_label_account), schedule.account.name)
            FactRow(stringResource(R.string.recurring_label_category), category)
            FactRow(stringResource(R.string.recurring_label_ends), ends)
            if (schedule.tags.isNotEmpty()) FactRow(stringResource(R.string.recurring_label_tags), schedule.tags.joinToString { it.name })
        }
    }
}

/** What the schedule has recorded, newest first: a tap opens the entry. */
@Composable
internal fun ScheduleHistory(history: HistoryView, onOpenTransaction: (Long) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val today = LocalDate.now()
    TitledSection(stringResource(R.string.recurring_detail_history)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            if (history.rows.isEmpty()) {
                Text(stringResource(R.string.recurring_detail_history_empty), Modifier.padding(FinoraSpacing.lg), quiet, style = MaterialTheme.typography.bodyMedium)
            }
            history.rows.forEach { row ->
                val opens = if (row is HistoryRow.Generated) Modifier.clickable(role = Role.Button) { onOpenTransaction(row.operationId) } else Modifier
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.then(opens).heightIn(min = FinoraSize.touch).padding(horizontal = FinoraSpacing.lg),
                    Arrangement.spacedBy(FinoraSpacing.md),
                    Alignment.CenterVertically,
                ) {
                    Text(shortDay(row.date, today), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    when (row) {
                        is HistoryRow.Generated -> row.money?.let { AmountText(shownAmount(it.amountMinor, it.currency, AmountSigns.LongMinus), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false) }
                        is HistoryRow.Deleted -> Text(stringResource(R.string.recurring_history_deleted), color = quiet, style = MaterialTheme.typography.bodyMedium)
                        is HistoryRow.Skipped -> Text(stringResource(R.string.recurring_history_skipped), color = quiet, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (history.hasMore) {
                Text(
                    stringResource(R.string.recurring_detail_history_more, RecurringDetailLogic.HISTORY_LIMIT),
                    Modifier.padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, bottom = FinoraSpacing.lg),
                    quiet,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
