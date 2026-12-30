package com.yehor.finora.ui.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.analytics.UpcomingOccurrences
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.GenerationIssue
import com.yehor.finora.domain.recurring.RecurrenceRule
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.RecurringSchedule
import com.yehor.finora.domain.recurring.ScheduleDisplayState
import com.yehor.finora.domain.recurring.ScheduleStatus
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun RecurringScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    viewModel: RecurringListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecurringContent(state, onBack, onAdd, onOpen)
}

@Composable
fun RecurringContent(
    state: RecurringListUiState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val sections = state.sections
    val isEmpty = !state.loading && sections.isEmpty
    val listState = rememberLazyListState()
    if (!isEmpty) BindShellFab(listState, null, stringResource(R.string.recurring_add), onClick = onAdd)

    PageScaffold(
        topBar = {
            Column {
                TopBar(stringResource(R.string.more_recurring), onBack)
                PageGuide()
            }
        },
    ) { padding ->
        if (isEmpty) {
            EmptyState(
                icon = AppIcons.Recurring,
                title = stringResource(R.string.recurring_empty_title),
                body = stringResource(R.string.recurring_empty_body),
                modifier = Modifier.padding(padding).padding(bottom = shellBottomPadding),
                actionLabel = stringResource(R.string.recurring_empty_cta),
                onAction = onAdd,
            )
        } else {
            val blocked = RecurringListLogic.blockedCount(sections)
            val inWidgets = recurringInWidgets
            val upcoming = remember(sections.active, today) {
                val blockedIds = sections.active.filter { it.issue != null }.map { it.schedule.id }.toSet()
                UpcomingOccurrences.build(sections.active.map { it.schedule }, blockedIds, today, limit = UPCOMING_LIMIT)
            }
            // Sections come and go as schedules change state: they fade, and the ones below slide into place.
            val reduceMotion = rememberReduceMotion()
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                state = listState,
                contentPadding = PaddingValues(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance),
                verticalArrangement = Arrangement.spacedBy(if (inWidgets) WidgetGap else FinoraSpacing.lg),
            ) {
                // On widgets the row of the schedule says what is wrong with it.
                if (blocked > 0 && !inWidgets) {
                    item(key = "attention") { Box(listItemMotion(reduceMotion)) { RecurringAttentionBanner(blocked) } }
                }
                if (upcoming.isNotEmpty()) {
                    item(key = "next30") { Box(listItemMotion(reduceMotion)) { NextThirtyDaysCard(upcoming, today) } }
                }
                if (sections.active.isNotEmpty()) {
                    item(key = "upcoming") {
                        Box(listItemMotion(reduceMotion)) { RecurringGroup(R.string.recurring_list_upcoming, sections.active, today, onOpen) }
                    }
                }
                if (sections.paused.isNotEmpty()) {
                    item(key = "paused") {
                        Box(listItemMotion(reduceMotion)) { RecurringGroup(R.string.recurring_section_paused, sections.paused, today, onOpen) }
                    }
                }
                if (sections.ended.isNotEmpty()) {
                    item(key = "ended") {
                        Box(listItemMotion(reduceMotion)) { RecurringGroup(R.string.recurring_section_ended, sections.ended, today, onOpen) }
                    }
                }
            }
        }
    }
}

/** Schedules per currency with an occurrence inside the horizon; enough for any real list. */
private const val UPCOMING_LIMIT = 1000

@Composable
internal fun NextThirtyDaysCard(upcoming: List<UpcomingItem>, today: LocalDate) {
    if (recurringInWidgets) {
        ThirtyDaysWidget(upcoming, today)
        return
    }
    val totals = remember(upcoming, today) { nextThirtyDaysByCurrency(upcoming, today) }
    val finance = MaterialTheme.finance
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            Overline(stringResource(R.string.recurring_next30_title), heading = true)
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                totals.forEach { total ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
                        NextThirtyDaysFigure(R.string.recurring_next30_out, "−" + total.out.format(), finance.expense, Modifier.weight(1f))
                        NextThirtyDaysFigure(R.string.recurring_next30_in, "+" + total.income.format(), finance.income, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun NextThirtyDaysFigure(labelRes: Int, amount: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MainFigure(amount, FigureSize.Pair, MaterialTheme.typography.titleLarge, color)
    }
}

@Composable
private fun RecurringAttentionBanner(count: Int, modifier: Modifier = Modifier) {
    StatusBanner(
        pluralStringResource(R.plurals.recurring_attention_banner, count, count),
        modifier.semantics(mergeDescendants = true) {},
        tone = BannerTone.Error,
        icon = AppIcons.Warning,
    )
}

/** A titled [GroupedCard] with one [RecurringListRow] per schedule. */
@Composable
internal fun RecurringGroup(
    titleRes: Int,
    rows: List<RecurringRow>,
    today: LocalDate,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    rowModifier: (RecurringRow) -> Modifier = { Modifier },
) {
    val inWidgets = recurringInWidgets
    Column(modifier) {
        // On widgets the first card needs no title: the days over it are its own.
        if (!inWidgets || titleRes != R.string.recurring_list_upcoming) SectionHeader(stringResource(titleRes))
        GroupedCard(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                if (index > 0 && !inWidgets) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                Box(rowModifier(row)) { RecurringListRow(row, today, onOpen) }
            }
        }
    }
}

@Composable
internal fun RecurringListRow(
    row: RecurringRow,
    today: LocalDate,
    onOpen: (Long) -> Unit,
) {
    if (recurringInWidgets) {
        ScheduleRow(row, today, onOpen)
        return
    }
    val schedule = row.schedule
    val line = RecurringListLogic.statusLine(row)
    val isBlocked = line is StatusLine.Blocked
    val paused = row.state == ScheduleDisplayState.PAUSED
    val rule = ruleText(schedule.rule)
    val timing = when (line) {
        is StatusLine.Next -> dueText(line.date, today)
        else -> statusLineText(line)
    }
    val subtitle = stringResource(
        R.string.recurring_row_subtitle,
        stringResource(R.string.recurring_row_subtitle, rule, timing),
        schedule.account.name,
    )
    val faded = row.state != ScheduleDisplayState.ACTIVE
    val signed = RecurringListLogic.signedAmount(schedule.kind, schedule.money)
    ListRow(
        icon = { Box(if (faded) Modifier.alpha(FinoraAlpha.MUTED) else Modifier) { RecurringScheduleBadge(schedule) } },
        title = schedule.name,
        subtitle = subtitle,
        titleWeight = FontWeight.SemiBold,
        titleColor = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        signed,
                        style = AmountStyle,
                        color = if (row.state == ScheduleDisplayState.ACTIVE) {
                            recurringSignedAmountColor(schedule.kind)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animate = false,
                    )
                    val date = (line as? StatusLine.Next)?.date ?: (line as? StatusLine.Ended)?.date
                    if (isBlocked) {
                        Icon(
                            AppIcons.Warning,
                            contentDescription = statusLineText(line),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(IconSize.Small),
                        )
                    } else if (date != null) {
                        Text(
                            formatScheduleDate(date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        modifier = Modifier.semantics(mergeDescendants = true) {},
        onClick = { onOpen(schedule.id) },
        // Under the name: beside it there would be no room for the name. Resuming can need a choice about the occurrences
        // that came due, which the detail screen offers.
        below = if (paused) {
            { SoftButton(stringResource(R.string.recurring_action_resume), onClick = { onOpen(schedule.id) }, modifier = Modifier.padding(top = FinoraSpacing.sm)) }
        } else {
            null
        },
    )
}

/** "in 3 days" / "today"; a date already behind [today] (overdue, not yet generated) reads as today. */
@Composable
internal fun dueText(date: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, date).toInt()
    return if (days <= 0) {
        stringResource(R.string.recurring_due_today)
    } else {
        pluralStringResource(R.plurals.recurring_due_in_days, days, days)
    }
}

/** Category badge when the schedule has a category, otherwise the Income / Expense kind badge. */
@Composable
internal fun RecurringScheduleBadge(schedule: RecurringSchedule, size: Dp = FinoraSize.badge) {
    val category = schedule.category
    if (category != null) {
        IconBadge(
            icon = category.icon,
            color = category.color,
            fallbackColor = ColorPalette.defaultFor(category.type),
            size = size,
        )
    } else {
        RecurringKindBadge(schedule.kind, size)
    }
}

// ---- Previews ----

private val PreviewUsd = CurrencyRegistry.get("USD")

internal fun previewSchedule(
    id: Long = 1,
    name: String = "Rent",
    kind: TransactionKind = TransactionKind.EXPENSE,
    category: Category? = Category(1, "Housing", "home", null, CategoryType.EXPENSE, null, 0),
    status: ScheduleStatus = ScheduleStatus.ACTIVE,
    next: LocalDate? = LocalDate.of(2026, 12, 1),
) = RecurringSchedule(
    id = id,
    name = name,
    kind = kind,
    account = Account(1, "Main", PreviewUsd, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0),
    money = Money(1_250_00, PreviewUsd),
    category = category,
    categoryPath = listOfNotNull(category),
    tags = emptyList(),
    rule = RecurrenceRule(RecurrenceUnit.MONTH, 1),
    startDate = next?.minusYears(1) ?: LocalDate.of(2026, 1, 1),
    endDate = null,
    nextDate = next,
    status = status,
    createdAt = 0,
    updatedAt = 0,
)

@Composable
private fun RecurringListPreviewContent(dark: Boolean) {
    PreviewTheme(dark) {
        val sections = RecurringListLogic.sections(
            listOf(
                previewSchedule(1),
                previewSchedule(2, "Salary", TransactionKind.INCOME, category = null, next = LocalDate.of(2026, 12, 5)),
                previewSchedule(3, "Gym", status = ScheduleStatus.PAUSED),
                previewSchedule(4, "Insurance", next = LocalDate.of(2026, 11, 1)),
                previewSchedule(5, "Music", next = LocalDate.of(2026, 11, 14)),
            ),
            mapOf(4L to GenerationIssue.ACCOUNT_ARCHIVED),
        )
        RecurringContent(
            state = RecurringListUiState(loading = false, sections = sections),
            onBack = {},
            onAdd = {},
            onOpen = {},
            today = LocalDate.of(2026, 11, 11),
        )
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
internal fun RecurringListPreview() = RecurringListPreviewContent(dark = false)

@Preview(showBackground = true, heightDp = 700, backgroundColor = 0xFF0F1412)
@Composable
private fun RecurringListDarkPreview() = RecurringListPreviewContent(dark = true)
