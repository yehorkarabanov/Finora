package com.yehor.finora.ui.recurring

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.dialog.FinoraChoiceAlert
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.DetailRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.recurring.GenerationIssue
import com.yehor.finora.domain.recurring.RecurringSchedule
import com.yehor.finora.domain.recurring.ScheduleDisplayState
import com.yehor.finora.domain.recurring.ScheduleStatus
import com.yehor.finora.domain.recurring.displayState
import com.yehor.finora.ui.common.TagChip
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    viewModel: RecurringDetailViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The schedule disappears after a successful delete.
    LaunchedEffect(state.isMissing) {
        if (state.isMissing) onBack()
    }

    PageScaffold(
        topBar = {
            val schedule = state.schedule
            TopBar(schedule?.name?.takeIf { recurringInWidgets } ?: stringResource(R.string.recurring_detail_title), onBack) {
                if (schedule != null) {
                    RoundIconButton(AppIcons.Edit, stringResource(R.string.action_edit), { onEdit(schedule.id) })
                    MoreMenuButton(
                        listOfNotNull(
                            // Paused, it has the one button that ends the pause.
                            MenuAction(stringResource(R.string.recurring_action_skip_next), AppIcons.SkipNext, viewModel::onSkipNextRequest)
                                .takeIf { recurringInWidgets && schedule.displayState() == ScheduleDisplayState.PAUSED },
                            MenuAction(stringResource(R.string.action_delete), AppIcons.Delete, viewModel::onDeleteRequest, destructive = true),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        val schedule = state.schedule
        if (schedule == null) {
            Box(Modifier
                .fillMaxSize()
                .padding(padding))
            return@PageScaffold
        }
        val displayState = schedule.displayState()

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(if (recurringInWidgets) WidgetGap else FinoraSpacing.lg),
        ) {
            state.issue?.let { IssueBanner(schedule, it, state, viewModel) }
            RecurringHero(schedule, history = state.history.rows, upcoming = state.upcoming, blocked = state.issue != null)
            if (displayState != ScheduleDisplayState.ENDED) {
                ScheduleActions(displayState == ScheduleDisplayState.PAUSED, viewModel::onPause, viewModel::onResumeRequest, viewModel::onSkipNextRequest)
            }
            DetailsGroup(schedule)
            // On widgets the circles under the amount are the dates to come.
            if (!recurringInWidgets) UpcomingCard(schedule, state.upcoming, displayState)
            HistoryCard(state.history, onOpenTransaction)
        }

        DetailDialogs(state.dialog, viewModel)
    }
}

@Composable
internal fun RecurringHero(
    schedule: RecurringSchedule,
    modifier: Modifier = Modifier,
    history: List<HistoryRow> = emptyList(),
    upcoming: List<LocalDate> = RecurringDetailLogic.upcoming(schedule),
    today: LocalDate = LocalDate.now(),
    /** The next one cannot be recorded, so it is not due in any number of days. */
    blocked: Boolean = false,
) {
    if (recurringInWidgets) {
        PaymentWidget(schedule, history, upcoming, today, blocked, modifier)
        return
    }
    val displayState = schedule.displayState()
    GroupedCard(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(FinoraSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            RecurringScheduleBadge(schedule, FinoraSize.badgeXl)
            Text(schedule.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            MainFigure(
                RecurringListLogic.signedAmount(schedule.kind, schedule.money),
                FigureSize.Hero,
                MaterialTheme.typography.headlineMedium,
                recurringSignedAmountColor(schedule.kind),
                Modifier.figureAir(),
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            ) {
                FinoraBadge(ruleText(schedule.rule), icon = AppIcons.Recurring)
                FinoraBadge(
                    when (displayState) {
                        ScheduleDisplayState.ACTIVE -> statusText(schedule)
                        ScheduleDisplayState.PAUSED -> stringResource(R.string.recurring_section_paused)
                        ScheduleDisplayState.ENDED -> stringResource(R.string.recurring_section_ended)
                    },
                    icon = if (displayState == ScheduleDisplayState.ACTIVE) AppIcons.Calendar else null,
                )
            }
        }
    }
}

/** What the schedule has recorded, as the guide draws it on its phone. */
@Composable
internal fun HistoryCardPicture(history: HistoryView) = HistoryCard(history, onOpenTransaction = {})

@Composable
private fun statusText(schedule: RecurringSchedule): String = statusLineText(
    when (schedule.displayState()) {
        ScheduleDisplayState.ACTIVE -> StatusLine.Next(schedule.nextDate ?: schedule.startDate)
        ScheduleDisplayState.PAUSED -> StatusLine.Paused
        ScheduleDisplayState.ENDED -> StatusLine.Ended(schedule.endDate ?: schedule.startDate)
    },
)

/** To pause the schedule or skip its next time; paused, a look with widgets has one button, that ends the pause. [pauseModifier] is for the first one. */
@Composable
internal fun ScheduleActions(paused: Boolean, onPause: () -> Unit, onResume: () -> Unit, onSkip: () -> Unit, pauseModifier: Modifier = Modifier) {
    if (recurringInWidgets) {
        if (paused) {
            PrimaryButton(stringResource(R.string.recurring_action_resume), onResume, pauseModifier)
        } else {
            WidgetRow(
                { SecondaryButton(stringResource(R.string.recurring_action_pause_short), onPause, pauseModifier, icon = AppIcons.Pause) },
                { SecondaryButton(stringResource(R.string.recurring_action_skip_short), onSkip, icon = AppIcons.SkipNext) },
            )
        }
        return
    }
    EqualColumns(FinoraSpacing.sm) {
        ActionTile(
            icon = if (paused) AppIcons.Resume else AppIcons.Pause,
            label = stringResource(if (paused) R.string.recurring_action_resume else R.string.recurring_action_pause),
            onClick = if (paused) onResume else onPause,
            modifier = pauseModifier,
        )
        ActionTile(icon = AppIcons.SkipNext, label = stringResource(R.string.recurring_action_skip_next), onClick = onSkip)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsGroup(schedule: RecurringSchedule) {
    val categoryText = if (schedule.categoryPath.isEmpty()) {
        stringResource(R.string.picker_uncategorized)
    } else {
        schedule.categoryPath.joinToString(" › ") { it.name }
    }
    val endsText = schedule.endDate?.let { formatScheduleDate(it) } ?: stringResource(R.string.recurring_detail_no_end)
    if (recurringInWidgets) {
        ScheduleFacts(schedule, categoryText, endsText)
        return
    }
    val rows = buildList<@Composable () -> Unit> {
        add {
            DetailRow(
                AppIcons.Account,
                stringResource(R.string.recurring_label_account),
                "${schedule.account.name} · ${schedule.account.currency.code}",
            )
        }
        add {
            DetailRow(
                AppIcons.Category,
                stringResource(R.string.recurring_label_category),
                categoryText
            )
        }
        add {
            DetailRow(
                AppIcons.Recurring,
                stringResource(R.string.recurring_label_repeats),
                ruleText(schedule.rule)
            )
        }
        add {
            DetailRow(
                AppIcons.Calendar,
                stringResource(R.string.recurring_label_ends),
                endsText
            )
        }
        if (schedule.tags.isNotEmpty()) {
            add {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    RoundIcon(AppIcons.Tag, MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                        Text(
                            stringResource(R.string.recurring_label_tags),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PillFlow {
                            schedule.tags.forEach { TagChip(it) }
                        }
                    }
                }
            }
        }
    }
    GroupedCard(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, content ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            Box(Modifier.padding(ListRowInset)) { content() }
        }
    }
}

@Composable
internal fun UpcomingCard(
    schedule: RecurringSchedule,
    upcoming: List<LocalDate>,
    displayState: ScheduleDisplayState,
) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            Overline(stringResource(R.string.recurring_detail_upcoming), heading = true)
            if (displayState == ScheduleDisplayState.PAUSED) {
                Text(
                    stringResource(R.string.recurring_detail_upcoming_paused),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (upcoming.isEmpty()) {
                Text(
                    stringResource(R.string.recurring_detail_upcoming_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val amount = RecurringListLogic.signedAmount(schedule.kind, schedule.money)
                val dimmed = displayState != ScheduleDisplayState.ACTIVE
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    upcoming.forEach { date ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(formatScheduleDate(date), style = MaterialTheme.typography.bodyMedium)
                            AmountText(
                                amount,
                                style = AmountStyle,
                                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else recurringSignedAmountColor(schedule.kind),
                                animate = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(history: HistoryView, onOpenTransaction: (Long) -> Unit) {
    if (recurringInWidgets) {
        ScheduleHistory(history, onOpenTransaction)
        return
    }
    // The rows are 48dp tall around their text, which already makes the gaps above the first and under the last one.
    val endsWithRow = history.rows.isNotEmpty() && !history.hasMore
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, top = FinoraSpacing.lg, bottom = if (endsWithRow) FinoraSpacing.xs else FinoraSpacing.lg)) {
            Overline(stringResource(R.string.recurring_detail_history), heading = true)
            if (history.rows.isEmpty()) {
                Text(
                    stringResource(R.string.recurring_detail_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = FinoraSpacing.sm),
                )
            } else {
                Column {
                    history.rows.forEachIndexed { index, row ->
                        if (index > 0) FinoraDivider()
                        HistoryItem(row, onOpenTransaction)
                    }
                }
                if (history.hasMore) {
                    Text(
                        stringResource(R.string.recurring_detail_history_more, RecurringDetailLogic.HISTORY_LIMIT),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(row: HistoryRow, onOpenTransaction: (Long) -> Unit) {
    when (row) {
        is HistoryRow.Generated -> HistoryLine(onClick = { onOpenTransaction(row.operationId) }) {
            Icon(
                AppIcons.Recurring,
                contentDescription = stringResource(R.string.recurring_marker),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(formatScheduleDate(row.date), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                row.money?.let {
                    // Stored signed, like a transaction entry: red below zero, green above.
                    val color = when {
                        it.amountMinor > 0 -> MaterialTheme.finance.income
                        it.amountMinor < 0 -> MaterialTheme.finance.listExpense
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    AmountText(shownAmount(it.amountMinor, it.currency, AmountSigns.Both), style = AmountStyle, color = color, animate = false)
                }
                Icon(
                    AppIcons.Next,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }
        is HistoryRow.Deleted -> HistorySecondaryRow(row, stringResource(R.string.recurring_history_deleted))
        is HistoryRow.Skipped -> HistorySecondaryRow(row, stringResource(R.string.recurring_history_skipped))
    }
}

@Composable
private fun HistoryLine(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .let {
                if (onClick != null) {
                    it
                        .pressScale(interaction, PressScale.ROW)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = onClick
                        )
                } else {
                    it
                }
            }
            .heightIn(min = FinoraSize.touch)
            .padding(vertical = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        content = content,
    )
}

@Composable
private fun HistorySecondaryRow(row: HistoryRow, label: String) {
    HistoryLine {
        Text(formatScheduleDate(row.date), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IssueBanner(
    schedule: RecurringSchedule,
    issue: GenerationIssue,
    state: RecurringDetailUiState,
    viewModel: RecurringDetailViewModel,
) {
    val nextDate = schedule.nextDate
    StatusBanner(
        when (issue) {
            GenerationIssue.ACCOUNT_ARCHIVED -> stringResource(R.string.recurring_issue_archived)
            GenerationIssue.BEFORE_OPENING_BALANCE -> stringResource(
                R.string.recurring_issue_opening,
                nextDate?.let(::formatScheduleDate).orEmpty(),
                schedule.account.name,
                state.openingDate?.let(::formatScheduleDate).orEmpty(),
            )
            GenerationIssue.BALANCE_OVERFLOW -> stringResource(R.string.recurring_issue_overflow, schedule.account.name)
        },
        tone = BannerTone.Error,
        icon = AppIcons.Warning,
        action = if (issue == GenerationIssue.BEFORE_OPENING_BALANCE) {
            {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                    PrimaryButton(stringResource(R.string.recurring_issue_move_back), viewModel::onMoveBackRequest)
                    SecondaryButton(stringResource(R.string.recurring_issue_skip), viewModel::onSkipBlocked)
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun DetailDialogs(dialog: DetailDialog?, viewModel: RecurringDetailViewModel) {
    when (dialog) {
        null -> Unit
        is DetailDialog.SkipNext -> FinoraAlert(
            title = stringResource(R.string.recurring_skip_title),
            text = stringResource(R.string.recurring_skip_body, formatScheduleDate(dialog.date)),
            onConfirm = viewModel::onConfirmSkipNext,
            onDismiss = viewModel::onDismissDialog,
            confirmLabel = stringResource(R.string.recurring_action_skip),
        )
        is DetailDialog.Resume -> {
            val info = dialog.info
            FinoraChoiceAlert(
                title = stringResource(R.string.recurring_resume_title),
                text = pluralStringResource(R.plurals.recurring_resume_body, info.count, info.count, rangeText(info.first, info.last)),
                onDismiss = viewModel::onDismissDialog,
                primaryLabel = stringResource(R.string.recurring_resume_create),
                onPrimary = { viewModel.onResumeCreate() },
                secondaryLabel = info.continueFrom?.let { stringResource(R.string.recurring_resume_skip, formatScheduleDate(it)) }
                    ?: stringResource(R.string.recurring_resume_skip_ended),
                onSecondary = viewModel::onResumeSkip,
                tertiaryLabel = stringResource(R.string.action_cancel),
                onTertiary = viewModel::onDismissDialog,
            )
        }
        is DetailDialog.Delete -> RecurringDeleteAlert(
            generatedCount = dialog.generatedCount,
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onDismissDialog,
        )
        is DetailDialog.MoveBack -> FinoraAlert(
            title = stringResource(R.string.recurring_move_back_title),
            text = stringResource(R.string.recurring_move_back_body),
            onConfirm = { viewModel.onConfirmMoveBack(dialog.then) },
            onDismiss = viewModel::onDismissDialog,
            confirmLabel = stringResource(R.string.action_confirm),
        )
        is DetailDialog.Error -> FinoraAlert(
            title = stringResource(R.string.recurring_error_title),
            text = stringResource(
                when (dialog.kind) {
                    DetailError.ACCOUNT_ARCHIVED -> R.string.recurring_error_archived
                    DetailError.BALANCE_OVERFLOW -> R.string.recurring_error_overflow
                },
            ),
            onConfirm = viewModel::onDismissDialog,
            onDismiss = viewModel::onDismissDialog,
            confirmLabel = stringResource(R.string.recurring_error_ok),
            dismissLabel = null,
        )
    }
}

// ---- Previews ----

@Composable
private fun RecurringPagePreviewContent(dark: Boolean, status: ScheduleStatus) {
    PreviewTheme(dark) {
        val schedule = previewSchedule(status = status)
        val money = -schedule.money
        val history = listOf(
            HistoryRow.Generated(LocalDate.of(2026, 11, 1), 1, money),
            HistoryRow.Skipped(LocalDate.of(2026, 10, 1)),
            HistoryRow.Generated(LocalDate.of(2026, 9, 1), 2, money),
        )
        Column(Modifier.pageBackground().padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            RecurringHero(schedule, history = history, today = LocalDate.of(2026, 11, 11))
            ScheduleActions(status == ScheduleStatus.PAUSED, {}, {}, {})
            DetailsGroup(schedule)
            HistoryCard(HistoryView(history, hasMore = false), {})
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun RecurringPagePreview() = RecurringPagePreviewContent(dark = false, ScheduleStatus.ACTIVE)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun RecurringPageDarkPreview() = RecurringPagePreviewContent(dark = true, ScheduleStatus.ACTIVE)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun RecurringPagePausedDarkPreview() = RecurringPagePreviewContent(dark = true, ScheduleStatus.PAUSED)

@Composable
private fun RecurringHeroPreviewContent(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                RecurringHero(previewSchedule())
                RecurringHero(previewSchedule(2, "Gym", status = ScheduleStatus.PAUSED))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun RecurringHeroPreview() = RecurringHeroPreviewContent(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun RecurringHeroDarkPreview() = RecurringHeroPreviewContent(dark = true)
