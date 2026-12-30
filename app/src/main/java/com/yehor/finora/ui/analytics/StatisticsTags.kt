package com.yehor.finora.ui.analytics

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.ChartValues
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.widget.DatedFigureTile
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Delta
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.analytics.TrendPoint
import com.yehor.finora.domain.analytics.delta
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.AmountDecimals
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.TransactionRow
import java.time.LocalDate
import java.util.Locale

// The Tags tab with tags picked: their figures, wave, categories, accounts and recent transactions.

internal fun LazyListScope.tagDetailItems(
    tab: TagsTab,
    state: StatisticsUiState,
    vm: StatisticsViewModel,
    actions: StatisticsActions,
    inWidgets: Boolean,
) {
    val env = state.env ?: return
    val controls = state.controls
    val report = tab.report
    val figures = report.figures
    val measureEnabled = controls.tagFilter.types.size != 1
    item(key = "tag_chips") {
        TagChips(env.tags, controls.tagFilter.tagIds, controls.tagFilter.tagMode, vm::toggleTag, vm::setTagMode)
    }
    if (inWidgets) {
        item(key = "tag_measure") { MeasurePill(Measure.entries, report.measure, vm::setTagMeasure, measureEnabled, Modifier.fillMaxWidth()) }
    }
    item(key = "tag_figures") {
        val current = figures.of(report.measure)
        val before = report.previous?.of(report.measure)
        TagFigures(
            figures = figures,
            measure = report.measure,
            delta = if (current != null && before != null) delta(current.estimate, before.estimate) else null,
            state = env.periodState,
            period = env.period,
            previous = state.previousPeriod,
            today = env.today,
            onOpen = { types -> actions.onOpenTransactions(tab.filter.copy(types = types)) },
        )
    }
    if (report.byDate.isNotEmpty()) {
        item(key = "tag_over_time") {
            OverTimeCard(
                points = report.byDate,
                unit = report.dateUnit,
                measure = report.measure,
                measureEnabled = measureEnabled,
                today = env.today,
                onMeasure = vm::setTagMeasure,
                onOpenBucket = { bucket ->
                    actions.onOpenTransactions(
                        tab.filter.copy(
                            types = setOf(report.measure.operationType()),
                            from = bucket.from,
                            toExclusive = bucket.toExclusive,
                        ),
                    )
                },
            )
        }
    }
    if (inWidgets) {
        item(key = "tag_tiles") {
            TagTiles(figures, report.measure, controls.tagFilter.tagIds.size) { types -> actions.onOpenTransactions(tab.filter.copy(types = types)) }
        }
    }
    item(key = "tag_categories") {
        CategoryCard(
            report = report.category,
            measure = report.measure,
            base = tab.filter,
            compare = controls.compare,
            categories = env.categories,
            onEnter = vm::enter,
            onBack = { vm.back(it) },
            onOpen = actions.onOpenTransactions,
            brief = inWidgets,
        )
    }
    if (report.byAccount.isNotEmpty()) {
        item(key = "tag_accounts") {
            BreakdownCard(
                title = stringResource(R.string.stats_by_account),
                items = accountBreakdown(report.byAccount, env.allAccounts) { id ->
                    actions.onOpenTransactions(tab.filter.copy(types = setOf(report.measure.operationType()), accountIds = setOf(id)))
                },
            )
        }
    }
    if (tab.recent.isNotEmpty()) {
        item(key = "tag_recent") {
            Column {
                StatsSectionTitle(
                    stringResource(R.string.stats_recent),
                    link = stringResource(R.string.stats_all_n, figures.operationCount),
                    onLink = { actions.onOpenTransactions(tab.filter) },
                )
                GroupedCard(Modifier.fillMaxWidth()) {
                    tab.recent.forEach { item -> TransactionRow(item, onClick = { actions.onOpenTransaction(item) }, accountIds = tab.filter.accountIds) }
                }
            }
        }
    }
}

/**
 * The picked tags first, as mint chips with ✕, then the others to add; with two or more picked, the
 * Any / All switch. Removing the last picked tag returns to the ranking.
 */
@Composable
internal fun TagChips(
    tags: List<Tag>,
    picked: Set<Long>,
    mode: TagMatchMode,
    onToggle: (Long) -> Unit,
    onMode: (TagMatchMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        val (on, off) = tags.partition { it.id in picked }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            on.forEach { tag ->
                FilterPill(label = "# ${tag.name}", active = true, onClick = { onToggle(tag.id) }, onClear = { onToggle(tag.id) })
            }
            off.forEach { tag ->
                FilterPill(label = "# ${tag.name}", active = false, onClick = { onToggle(tag.id) })
            }
        }
        val modes = listOf(stringResource(R.string.filter_tag_mode_any_short), stringResource(R.string.filter_tag_mode_all_short))
        val chosen = TagMatchMode.entries.indexOf(mode)
        if (on.size >= 2 && statsInWidgets) {
            SegmentedPill(modes, chosen, { onMode(TagMatchMode.entries[it]) }, Modifier.fillMaxWidth().padding(top = WidgetGap))
        } else if (on.size >= 2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                Text(
                    stringResource(R.string.stats_tags_match),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SegmentedPill(
                    options = modes,
                    selected = chosen,
                    onSelect = { onMode(TagMatchMode.entries[it]) },
                    modifier = Modifier.width(Dimens.Analytics.MatchModeWidth),
                )
            }
        }
    }
}

/**
 * In / Out / Net, each opening its transactions, then Transferred, the count and the comparison. In a look with widgets the
 * [measure] alone, as on Expenses: the rest is in [TagTiles].
 */
@Composable
internal fun TagFigures(
    figures: Figures,
    measure: Measure,
    delta: Delta?,
    state: PeriodState,
    period: ResolvedPeriod,
    previous: ResolvedPeriod?,
    today: LocalDate,
    onOpen: (Set<OperationType>) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (statsInWidgets) {
        StatsHero(measure, state, period, previous, today, figures.of(measure) ?: Cell.NONE, delta, modifier)
        return
    }
    val finance = MaterialTheme.finance
    val scheme = MaterialTheme.colorScheme
    Column(modifier
        .fillMaxWidth()
        .padding(top = FinoraSpacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        GroupedCard(Modifier.fillMaxWidth()) {
            Row(Modifier
                .fillMaxWidth()
                .padding(vertical = FinoraSpacing.sm)) {
                Figure(R.string.stats_total_income, figures.income, finance.income, signed = false) { onOpen(setOf(OperationType.INCOME)) }
                FinoraVerticalDivider(Modifier.align(Alignment.CenterVertically))
                Figure(R.string.stats_total_expense, figures.expense, scheme.onSurface, signed = false) { onOpen(setOf(OperationType.EXPENSE)) }
                FinoraVerticalDivider(Modifier.align(Alignment.CenterVertically))
                val net = figures.net?.estimate?.amountMinor ?: 0L
                val netTint = when {
                    net > 0 -> finance.income
                    net < 0 -> finance.negative
                    else -> scheme.onSurface
                }
                Figure(R.string.stats_total_net, figures.net, netTint, signed = true) {
                    onOpen(setOf(OperationType.INCOME, OperationType.EXPENSE))
                }
            }
            val transferred = figures.transferred
            if (transferred != null) {
                val interaction = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressScale(interaction, PressScale.ROW)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current
                        ) { onOpen(setOf(OperationType.TRANSFER)) }
                        .heightIn(min = FinoraSize.touch)
                        .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.stats_total_transferred),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    CellAmount(transferred, color = scheme.onSurface)
                }
            }
        }
        val count = figures.operationCount
        val compare = if (delta != null && previous != null) comparison(measure, delta, previous, today) else null
        Row(Modifier.padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(pluralStringResource(R.plurals.analytics_operations, count, count), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            if (compare != null) {
                Text(
                    " · " + compare.first,
                    style = MaterialTheme.typography.labelMedium,
                    color = compare.second,
                )
            }
        }
    }
}

private fun Figures.of(measure: Measure): Cell? = when (measure) {
    Measure.EXPENSE -> expense
    Measure.INCOME -> income
    Measure.TRANSFER -> transferred
}

/** The other side of the picked tags with what is left, and how many transactions have them. What was moved is said when there is any. */
@Composable
internal fun TagTiles(figures: Figures, measure: Measure, tagCount: Int, onOpen: (Set<OperationType>) -> Unit) = WidgetRow(
    start = {
        val other = if (measure == Measure.INCOME) Measure.EXPENSE else Measure.INCOME
        val label = stringResource(if (other == Measure.INCOME) R.string.stats_total_income else R.string.stats_total_expense)
        val amount = wholeCell(figures.of(other))
        val net = stringResource(R.string.stats_total_net) + " " + wholeCell(figures.net, AmountSigns.LongMinus)
        DatedFigureTile(label, amount, net, spoken = "$label, $amount, $net") { onOpen(setOf(other.operationType())) }
    },
    end = {
        val label = stringResource(R.string.transactions_title)
        val moved = figures.transferred?.takeIf { measure != Measure.TRANSFER && it.estimate?.amountMinor != 0L && !it.isEmpty }
        val below = if (moved != null) {
            stringResource(R.string.stats_total_transferred) + " " + wholeCell(moved)
        } else {
            pluralStringResource(R.plurals.stats_with_tags, tagCount, tagCount)
        }
        val count = figures.operationCount.toString()
        DatedFigureTile(label, count, below, spoken = "$label, $count, $below") { onOpen(emptySet()) }
    },
)

/** A cell without the part after the point, as tiles show amounts. */
@Composable
private fun wholeCell(cell: Cell?, signs: AmountSigns = AmountSigns.Minus): String {
    val shown = cell?.estimate?.takeIf { !cell.overflowed } ?: return cellText(cell)
    return shownAmount(shown.amountMinor, shown.currency, signs, AmountDecimals.None, converted = shown.basis.usesConversion)
}

@Composable
private fun RowScope.Figure(label: Int, cell: Cell?, color: Color, signed: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    LabeledFigure(
        stringResource(label),
        value = { CellAmount(cell, color = color, signed = signed) },
        modifier = Modifier
            .weight(1f)
            .pressScale(interaction)
            .clip(FinoraShape.lg)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = cell != null,
                onClick = onClick
            )
            .heightIn(min = FinoraSize.touch)
            .padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.sm),
    )
}

/** "Over time" with the Spent / Earned / Moved switch, and a wave of the period's buckets. */
@Composable
internal fun OverTimeCard(
    points: List<TrendPoint>,
    unit: BucketUnit,
    measure: Measure,
    measureEnabled: Boolean,
    today: LocalDate,
    onMeasure: (Measure) -> Unit,
    onOpenBucket: (Bucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    var selected by rememberSaveable(points.size) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        val inWidgets = statsInWidgets
        if (!inWidgets) StatsSectionTitle(stringResource(R.string.stats_over_time)) {
            MeasurePill(Measure.entries, measure, onMeasure, measureEnabled, Modifier.width(Dimens.Analytics.ThreeMeasuresWidth))
        }
        val values = trendValues(points, today)
        val amounts = points.map { cellText(it.cell) }
        GroupedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = FinoraSpacing.md)) {
                if (inWidgets) {
                    BriefTitle(stringResource(R.string.stats_over_time), link = null, Modifier.padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, bottom = FinoraSpacing.md)) {}
                }
                // The 16dp padding leaves room for the wave's glow, which the card clips.
                Box(Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FinoraSpacing.lg)
                    .height(Dimens.Analytics.OverTimeChartHeight)) {
                    WaveChart(
                        values = values,
                        modifier = Modifier.fillMaxSize(),
                        selectedIndex = selected?.takeIf { it in values.indices },
                        onSelect = { selected = it },
                        label = { i -> "${dateBucketName(points[i].bucket, unit, today, locale)} · ${amounts[i]}" },
                        live = rememberScreenLive(),
                        kind = when {
                            !inWidgets -> ChartValues.Balance
                            measure == Measure.EXPENSE -> ChartValues.Spending
                            else -> ChartValues.Income
                        },
                    )
                }
                val picks = listOf(0, points.lastIndex / 2, points.lastIndex).distinct()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs),
                    horizontalArrangement = if (picks.size == 1) Arrangement.Center else Arrangement.SpaceBetween,
                ) {
                    picks.forEach { i ->
                        Text(
                            dateBucketName(points[i].bucket, unit, today, locale),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val pick = selected?.let { points.getOrNull(it) }
                if (pick != null) {
                    FilterPill(
                        label = stringResource(R.string.stats_open_bucket, dateBucketName(pick.bucket, unit, today, locale)),
                        active = false,
                        onClick = { onOpenBucket(pick.bucket) },
                        modifier = Modifier.padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs),
                    )
                }
            }
        }
    }
}

/** "Nov 18", "Nov 2026" or "2026". */
private fun dateBucketName(bucket: Bucket, unit: BucketUnit, today: LocalDate, locale: Locale): String = when (unit) {
    BucketUnit.DAY -> shortDate(bucket.fromDate, today, locale)
    BucketUnit.MONTH -> bucket.fromDate.format(bestPattern(locale, if (bucket.fromDate.year == today.year) "LLL" else "MMMyy"))
    BucketUnit.YEAR -> bucket.fromDate.year.toString()
}

/** By-account rows of a breakdown; a row with an account opens its transactions through [onOpen]. */
@Composable
internal fun accountBreakdown(
    lines: List<BreakdownLine>,
    accounts: List<Account>,
    onOpen: (Long) -> Unit,
): List<BreakdownItem> = lines.mapIndexed { index, line ->
    val account = accounts.firstOrNull { it.id == line.id }
    BreakdownItem(
        key = line.id ?: -1L,
        label = account?.name.orEmpty(),
        icon = IconCatalog.get(account?.icon),
        tint = MaterialTheme.finance.accent(account?.color ?: if (index == 0) ColorPalette.ACCOUNT_DEFAULT else fallbackColor(index)),
        cell = line.cell,
        share = line.share,
        onClick = line.id?.let { id -> { onOpen(id) } },
    )
}

/** By-tag rows of a breakdown; a line without a tag is skipped, so colours go to tags only. */
@Composable
internal fun tagBreakdown(lines: List<BreakdownLine>, tags: List<Tag>, onOpen: (Long) -> Unit): List<BreakdownItem> =
    lines.mapNotNull { line -> tags.firstOrNull { it.id == line.id }?.let { line to it } }
        .mapIndexed { index, (line, tag) ->
            BreakdownItem(
                key = tag.id,
                label = tag.name,
                icon = AppIcons.Tag,
                tint = if (tag.color != null) MaterialTheme.finance.accent(tag.color) else MaterialTheme.finance.accent(fallbackColor(index + 1)),
                cell = line.cell,
                share = line.share,
                onClick = { onOpen(tag.id) },
            )
        }
