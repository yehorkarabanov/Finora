package com.yehor.finora.ui.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.PairedControls
import com.yehor.finora.designsystem.component.layout.PairedLabelStyle
import com.yehor.finora.designsystem.component.layout.bleed
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.PickerGroup
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.component.navigation.TopBarBleed
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.QuickRange
import com.yehor.finora.designsystem.component.sheet.RangeWheelsSheet
import com.yehor.finora.designsystem.gesture.rubberBand
import com.yehor.finora.designsystem.gesture.rubberBandInverse
import com.yehor.finora.designsystem.gesture.rubberBandSlope
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.lineHeight
import com.yehor.finora.designsystem.theme.textAccent
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Delta
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.ui.common.AccountChecklist
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * "Statistics" and the ☰ button that opens the account filter and Compare switch (null [onOptions] keeps its
 * room empty). [onBack] adds the
 * back button of a preset sub-screen before the title.
 */
@Composable
internal fun StatsTopBar(onOptions: (() -> Unit)?, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    Row(modifier
        .bleed(TopBarBleed)
        .fillMaxWidth()
        .padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) RoundIconButton(AppIcons.Back, stringResource(R.string.navigate_back), onBack)
        Text(
            stringResource(R.string.nav_statistics),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                // In line with the content; after a back button it only stands apart from it.
                .padding(start = if (onBack == null) TopBarBleed else FinoraSpacing.sm)
                .semantics { heading() },
        )
        // Without options an empty box keeps the row as tall as with the button, so tabs do not shift.
        if (onOptions != null) {
            RoundIconButton(AppIcons.Filter, stringResource(R.string.stats_options), onOptions)
        } else {
            Spacer(Modifier.size(FinoraSize.touch))
        }
    }
}

/** Expenses | Income | Tags | Accounts as a full-width segmented pill. */
@Composable
internal fun StatsTabs(selected: StatsTab, onSelect: (StatsTab) -> Unit, modifier: Modifier = Modifier) {
    SegmentedPill(
        options = StatsTab.entries.map { stringResource(it.titleRes()) },
        selected = selected.ordinal,
        onSelect = { onSelect(StatsTab.entries[it]) },
        modifier = modifier,
    )
}

private fun StatsTab.titleRes(): Int = when (this) {
    StatsTab.EXPENSES -> R.string.stats_tab_expenses
    StatsTab.INCOME -> R.string.stats_tab_income
    StatsTab.TAGS -> R.string.stats_tab_tags
    StatsTab.ACCOUNTS -> R.string.stats_tab_accounts
}

private val PeriodSegments = listOf(PeriodKind.WEEK, PeriodKind.MONTH, PeriodKind.YEAR)

/**
 * Week | Month | Year (nothing selected for Today and custom ranges) and the `‹ name ▾ ›` stepper.
 * The name opens the range wheels with a "Today" quick option and exact dates. In a look with widgets it is one pill: a calendar and
 * the name, then the arrows; the week, the month and the year are quick options of the sheet. Where both stand in one row, the names are
 * short and the stepper is one pill.
 */
@Composable
internal fun StatsPeriodBlock(
    state: PeriodState,
    period: ResolvedPeriod,
    today: LocalDate,
    canShiftForward: Boolean,
    onSelect: (PeriodKind) -> Unit,
    onShift: (Int) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The title the last arrow or swipe step left and its direction (-1, +1). Only a change from exactly that title
    // slides; any other change (picker, segment, reset, restore) crossfades. Cleared once the title has changed.
    var lastShift by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val name = stepperName(state, period, today)
    // Beside the switcher there is no room for the year, unless it is another one.
    val shortName = periodShortName(period, today)
    LaunchedEffect(name) { lastShift = null }
    val reduceMotion = rememberReduceMotion()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { Dimens.Analytics.PeriodSwipeThreshold.toPx() }
    val minFlingPx = with(LocalDensity.current) { Dimens.Gesture.SwipeFlingVelocity.toPx() }
    val edgeLimitPx = with(LocalDensity.current) { Dimens.Analytics.PeriodSwipeEdgeLimit.toPx() }
    // The title's horizontal offset. Written synchronously by the drag so no queued write can land after the release
    // and leave the title off-centre; only the settle back to 0 runs in a coroutine, cancelled by the next drag.
    var dragPx by remember { mutableFloatStateOf(0f) }
    // The finger's travel behind dragPx: forward with nothing after the current period, the title only gives a little.
    var travelPx by remember { mutableFloatStateOf(0f) }
    fun placeTitle(travel: Float): Float =
        if (travel < 0f && !canShiftForward) rubberBand(travel, edgeLimitPx) else travel
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val shift: (Int) -> Unit = { step ->
        lastShift = name to step
        onShift(step)
    }
    val title: @Composable (compact: Boolean, inPill: Boolean, modifier: Modifier) -> Unit = { compact, inPill, modifier ->
        Box(modifier.clipToBounds(), contentAlignment = if (inPill) Alignment.CenterStart else Alignment.Center) {
            val interaction = remember { MutableInteractionSource() }
            val moved = Modifier.graphicsLayer { translationX = if (reduceMotion) 0f else dragPx }
            Row(
                Modifier
                    .heightIn(min = FinoraSize.touch)
                    // Outside the graphicsLayer, so the drag is measured in coordinates that do not follow the
                    // finger. It also takes over from the tab swipe, which gives up once a child consumes a move.
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            travelPx += delta
                            dragPx = placeTitle(travelPx)
                        },
                        // Grabbed mid-settle: carry on from where the title is.
                        onDragStarted = {
                            settleJob?.cancel()
                            travelPx = if (dragPx < 0f && !canShiftForward) rubberBandInverse(dragPx, edgeLimitPx) else dragPx
                        },
                        onDragStopped = { velocity ->
                            val dragged = dragPx
                            val step = periodSwipeStep(
                                dragPx = dragged,
                                velocityPx = velocity,
                                thresholdPx = thresholdPx,
                                minFlingVelocityPx = minFlingPx,
                                canShiftForward = canShiftForward,
                            )
                            if (step != 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                shift(step)
                            }
                            // Committed or not, the offset springs home carrying the finger's velocity: on a commit
                            // it moves both titles while they slide, so the old one leaves from where the finger
                            // left it instead of jumping back to centre first.
                            // In the give past the last period the title moves slower than the finger: hand over its own speed.
                            val slope = if (travelPx < 0f && !canShiftForward) rubberBandSlope(travelPx, edgeLimitPx) else 1f
                            travelPx = 0f
                            if (reduceMotion) {
                                dragPx = 0f
                            } else {
                                settleJob = scope.launch {
                                    animate(
                                        initialValue = dragged,
                                        targetValue = 0f,
                                        initialVelocity = velocity * slope,
                                        animationSpec = FinoraMotion.settle(),
                                    ) { value, _ ->
                                        dragPx = value
                                    }
                                }
                            }
                        },
                    )
                    .then(if (inPill) Modifier else moved)
                    .pressScale(interaction)
                    // 24dp corners equal the pill at one line but do not grow when the label wraps to two.
                    .clip(FinoraShape.xl)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.range_title)
                    ) { onOpenPicker() }
                    .then(if (inPill) Modifier.fillMaxWidth() else Modifier)
                    .padding(start = if (compact) 0.dp else if (inPill) FinoraSpacing.lg else FinoraSpacing.md, end = if (compact) 0.dp else if (inPill) FinoraSpacing.xs else FinoraSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (inPill) {
                    Icon(
                        AppIcons.Calendar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(end = FinoraSpacing.md).size(IconSize.Medium),
                    )
                }
                // In a pill the name alone moves, and goes out at the calendar and the arrows.
                Box(if (inPill) Modifier.weight(1f).clipToBounds() else Modifier.weight(1f, fill = false)) {
                    AnimatedContent(
                        targetState = name to shortName,
                        transitionSpec = {
                            val step = lastShift?.takeIf { it.first == initialState.first }?.second ?: 0
                            if (step != 0 && !reduceMotion) {
                                (slideInHorizontally(FinoraMotion.settle()) { step * it } + fadeIn(FinoraMotion.fade())) togetherWith
                                    (slideOutHorizontally(FinoraMotion.settle()) { -step * it } + fadeOut(FinoraMotion.fade())) using
                                    SizeTransform(clip = false) { _, _ -> FinoraMotion.settle() }
                            } else {
                                (fadeIn(FinoraMotion.reducedFade()) togetherWith fadeOut(FinoraMotion.reducedFade())) using
                                    SizeTransform(clip = false) { _, _ -> snap() }
                            }
                        },
                        label = "periodTitle",
                        modifier = if (inPill) moved else Modifier,
                    ) { (full, short) ->
                        Text(
                            if (compact) short else full,
                            style = if (compact) PairedLabelStyle else if (inPill) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = if (inPill) TextAlign.Start else TextAlign.Center,
                            modifier = if (inPill) Modifier.shrinkToFit() else Modifier,
                            maxLines = if (inPill) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!compact && !inPill) {
                    Icon(
                        AppIcons.Dropdown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(IconSize.Medium),
                    )
                }
            }
        }
    }
    if (statsInWidgets) {
        // The calendar says that the name can be tapped; the week, the month and the year are in the sheet it opens.
        Row(modifier.fillMaxWidth().controlSurface().padding(end = FinoraSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            title(false, true, Modifier.weight(1f))
            RoundIconButton(AppIcons.Previous, stringResource(R.string.analytics_period_previous), { shift(-1) }, raised = true)
            RoundIconButton(AppIcons.Next, stringResource(R.string.analytics_period_next), { shift(1) }, enabled = canShiftForward, raised = true)
        }
        return
    }
    PairedControls(
        secondLabel = shortName,
        modifier = modifier,
        first = { compact ->
            val names = listOf(
                stringResource(R.string.period_week),
                stringResource(R.string.period_month),
                stringResource(R.string.period_year),
            )
            SegmentedPill(
                options = if (compact) {
                    listOf(
                        stringResource(R.string.period_week_short),
                        stringResource(R.string.period_month_short),
                        stringResource(R.string.period_year_short),
                    )
                } else {
                    names
                },
                selected = PeriodSegments.indexOf(state.kind),
                onSelect = { onSelect(PeriodSegments[it]) },
                descriptions = names.takeIf { compact },
            )
        },
        second = { compact ->
            Row(Modifier.fillMaxWidth().then(if (compact) Modifier.controlSurface() else Modifier), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(AppIcons.Previous, stringResource(R.string.analytics_period_previous), { shift(-1) }, contained = !compact)
                title(compact, false, Modifier.weight(1f))
                RoundIconButton(
                    AppIcons.Next,
                    stringResource(R.string.analytics_period_next),
                    { shift(1) },
                    enabled = canShiftForward,
                    contained = !compact,
                )
            }
        },
    )
}

/** The period's range wheels with a "Today" quick option and exact dates; lives outside the list so it opens from anywhere. */
@Composable
internal fun StatsPeriodPicker(
    state: PeriodState,
    period: ResolvedPeriod,
    today: LocalDate,
    earliest: LocalDate?,
    onSelect: (PeriodKind) -> Unit,
    onMonths: (YearMonth, YearMonth) -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val quick = buildList {
        add(PeriodKind.TODAY to R.string.period_today)
        if (statsInWidgets) {
            // There is no switcher for them beside the name.
            add(PeriodKind.WEEK to R.string.period_week)
            add(PeriodKind.MONTH to R.string.period_month)
            add(PeriodKind.YEAR to R.string.period_year)
        }
    }
    val firstDayOfWeek = CalendarLogic.firstDayOfWeek(LocalConfiguration.current.locales[0])
    RangeWheelsSheet(
        initial = periodRangeInitial(state, period, today),
        today = today,
        earliest = earliest,
        quickOptions = quick.map { (kind, name) ->
            QuickRange(stringResource(name), quickRange(kind, today, firstDayOfWeek), chosen = state.kind == kind && state.offset == 0) {
                onDismiss()
                onSelect(kind)
            }
        },
        onConfirm = { result ->
            onDismiss()
            when (result) {
                is DateRangeResult.Months -> onMonths(result.from, result.to)
                is DateRangeResult.Days -> onCustom(result.start, result.end)
            }
        },
        onDismiss = onDismiss,
        showExactDates = true,
    )
}

/** The days or the months of the current period of [kind]. */
internal fun quickRange(kind: PeriodKind, today: LocalDate, firstDayOfWeek: DayOfWeek): DateRangeResult {
    val (from, to) = PeriodCalculator.dates(PeriodCalculator.preset(kind, today), firstDayOfWeek)
    return when (kind) {
        PeriodKind.MONTH, PeriodKind.YEAR -> DateRangeResult.Months(YearMonth.from(from), YearMonth.from(to))
        else -> DateRangeResult.Days(from, to)
    }
}

/** Range sheet start value: the exact days of a custom period, otherwise the months it covers. */
internal fun periodRangeInitial(state: PeriodState, period: ResolvedPeriod, today: LocalDate): DateRangeResult {
    val end = minOf(period.toDateInclusive, today)
    return if (state.kind == PeriodKind.CUSTOM) {
        DateRangeResult.Days(period.fromDate, end)
    } else {
        DateRangeResult.Months(YearMonth.from(period.fromDate), YearMonth.from(end))
    }
}

/** The ☰ sheet: the account filter, where it applies the Compare switch and, on Tags, the filter sheet. */
@Composable
internal fun StatsOptionsSheet(
    accounts: List<Account>,
    accountLayout: AccountLayout,
    excludedAccountIds: Set<Long>,
    onAccountsChange: (Set<Long>) -> Unit,
    compare: Boolean,
    previousLabel: String?,
    onCompare: ((Boolean) -> Unit)?,
    onDismiss: () -> Unit,
    onFilter: (() -> Unit)? = null,
) {
    FinoraSheet(onDismiss = onDismiss) {
        StatsOptions(accounts, accountLayout, excludedAccountIds, onAccountsChange, compare, previousLabel, onCompare, onFilter)
    }
}

@Composable
private fun StatsOptions(
    accounts: List<Account>,
    accountLayout: AccountLayout,
    excludedAccountIds: Set<Long>,
    onAccountsChange: (Set<Long>) -> Unit,
    compare: Boolean,
    previousLabel: String?,
    onCompare: ((Boolean) -> Unit)?,
    onFilter: (() -> Unit)?,
) {
    Column(Modifier
        .verticalScroll(rememberScrollState())
        .padding(bottom = FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        if (onFilter != null) {
            PickerGroup {
                ListRow(
                    icon = { RoundIcon(AppIcons.Filter, MaterialTheme.colorScheme.primary) },
                    title = stringResource(R.string.stats_filter),
                    subtitle = stringResource(R.string.stats_tags_filter_hint),
                    trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = onFilter,
                )
            }
        }
        if (onCompare != null) {
            PickerGroup {
                SwitchRow(
                    title = stringResource(R.string.stats_compare),
                    checked = compare,
                    onCheckedChange = onCompare,
                    subtitle = previousLabel?.let { stringResource(R.string.stats_compare_previous, it) },
                )
            }
        }
        if (accounts.isNotEmpty()) {
            TitledSection(stringResource(R.string.stats_tab_accounts)) {
                PickerGroup {
                    AccountChecklist(accounts, accountLayout, excludedAccountIds, onAccountsChange)
                }
            }
        }
    }
}

/** "SPENT IN NOVEMBER", the period total and, with Compare on, "↘ 8% less than October". */
@Composable
internal fun StatsHero(
    measure: Measure,
    state: PeriodState,
    period: ResolvedPeriod,
    previous: ResolvedPeriod?,
    today: LocalDate,
    total: Cell,
    delta: Delta?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    FigureCard(modifier) {
        Overline(heroLabel(measure, state, period, today), Modifier.shrinkToFit(), heading = true)
        StatsFigure(total)
        if (previous != null) {
            // Keeps its line when there is nothing to compare, so stepping through periods never moves the chart.
            val noteHeight = if (statsInWidgets) lineHeight(MaterialTheme.typography.bodyMedium) else lineHeight(MaterialTheme.typography.labelMedium) + FinoraSpacing.xs * 2
            Box(Modifier.padding(top = if (statsInWidgets) 0.dp else FinoraSpacing.sm).heightIn(min = noteHeight)) {
                if (delta != null) {
                    val (text, tint) = comparison(measure, delta, previous, today)
                    if (statsInWidgets) {
                        Text(text.trimStart('↘', '↗', ' '), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    } else Text(
                        text,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.textAccent(tint, scheme.surface, FinoraAlpha.SOFT),
                        modifier = Modifier
                            .background(tint.copy(alpha = FinoraAlpha.SOFT), PillShape)
                            .border(hairline(), PillShape)
                            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.xs),
                    )
                }
            }
        }
    }
}

/** The one figure of a tab as large as it fits, with a mark when some currencies are not in it. */
@Composable
internal fun StatsFigure(total: Cell, signs: AmountSigns = AmountSigns.Minus) {
    Row(Modifier.padding(top = FinoraSpacing.xs).figureAir(), verticalAlignment = Alignment.CenterVertically) {
        val converted = total.estimate?.basis?.usesConversion == true && !total.overflowed
        val shown = total.estimate?.takeIf { !total.overflowed }
        MainFigure(
            shown?.let { shownAmount(it.amountMinor, it.currency, signs, converted = converted, symbol = false) } ?: cellText(total),
            FigureSize.Hero,
            AmountHeroStyle,
            MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false).shrinkToFit(),
            symbol = shown?.currency?.symbol,
            motion = FigureMotion.Value,
        )
        if (total.partial) PartialMark(IconSize.Medium)
    }
}

/** "↘ 8% less than October" and its tint: mint for the good direction, red for the other, grey for no change. */
@Composable
internal fun comparison(measure: Measure, delta: Delta, previous: ResolvedPeriod, today: LocalDate): Pair<String, Color> {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val percent = delta.percentTimesTen
    val previousName = periodShortName(previous, today)
    val down = delta.amount.amountMinor < 0
    val text = when {
        delta.amount.amountMinor == 0L -> stringResource(R.string.stats_same_as, previousName)
        percent == null -> deltaText(delta)
        down -> "↘ " + stringResource(R.string.stats_less_than, wholePercent(percent), previousName)
        else -> "↗ " + stringResource(R.string.stats_more_than, wholePercent(percent), previousName)
    }
    // Spending less, or earning more, is the good direction.
    val good = if (measure == Measure.INCOME) !down else down
    val tint = when {
        delta.amount.amountMinor == 0L -> scheme.onSurfaceVariant
        good -> finance.better
        else -> finance.worse
    }
    return text to tint
}

/** "8%" from tenths of a percent, rounded half up, without a sign. */
internal fun wholePercent(percentTimesTen: Int): String = "${(Math.abs(percentTimesTen.toLong()) + 5) / 10}%"

/** "Spent in November", "Earned in 2026", "Spent · Oct 3 – Nov 18". */
@Composable
private fun heroLabel(measure: Measure, state: PeriodState, period: ResolvedPeriod, today: LocalDate): String {
    val (named, ranged) = when (measure) {
        Measure.EXPENSE -> R.string.stats_spent_in to R.string.stats_spent_range
        Measure.INCOME -> R.string.stats_earned_in to R.string.stats_earned_range
        Measure.TRANSFER -> R.string.stats_moved_in to R.string.stats_moved_range
    }
    return when (state.kind) {
        PeriodKind.MONTH, PeriodKind.YEAR ->
            stringResource(named, periodShortName(period, today))
        else ->
            stringResource(ranged, stepperName(state, period, today))
    }
}

@Preview(widthDp = 360, heightDp = 480, name = "Options of the statistics")
@Composable
private fun StatsOptionsPreview() = DotsSheetPreview(dark = true) {
    val pln = CurrencyRegistry.get("PLN")
    val accounts = listOf("bank", "cash").mapIndexed { i, icon -> Account(i + 1L, icon, pln, AccountType.BANK, icon, null, null, AccountStatus.ACTIVE, 0) }
    StatsOptions(accounts, AccountLayout(), setOf(2L), {}, true, "Nov 2026", {}, {})
}
