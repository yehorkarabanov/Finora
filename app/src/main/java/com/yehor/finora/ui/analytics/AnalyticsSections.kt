package com.yehor.finora.ui.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.SpaceGrotesk
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.orZero
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.common.ColorPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Sections of the Statistics screen: the category drill-down and the by-account / by-tag breakdowns.

/** "Food", "No subcategory" (the opened category's own amount) or "Uncategorized". */
@Composable
fun rowLabel(row: DrillRow): String = when {
    row.isDirect -> stringResource(R.string.stats_no_subcategory)
    else -> row.category?.name ?: stringResource(R.string.picker_uncategorized)
}

private const val UNCATEGORIZED_COLOR = 0xFF52525BL

/** Palette colors for rows that have none of their own, distinct from one row to the next. */
internal fun fallbackColor(index: Int): Long = ColorPalette.colors[(index * 11) % ColorPalette.colors.size]

/**
 * A category's own color, else its nearest ancestor's, else the type default for the first row
 * and distinct palette colors after it.
 */
internal fun categoryColor(category: Category, byId: Map<Long, Category>, index: Int, type: CategoryType): Long {
    var current: Category? = category
    var depth = 0
    while (current != null && depth < MAX_DEPTH) {
        current.color?.let { return it }
        current = current.parentId?.let(byId::get)
        depth++
    }
    return if (index == 0) ColorPalette.defaultFor(type) else fallbackColor(index)
}

private const val MAX_DEPTH = 4

/** The color of a drill row: muted for a "Directly in" row and for Uncategorized. */
@Composable
internal fun rowTint(row: DrillRow, index: Int, type: CategoryType, byId: Map<Long, Category>): Color {
    val category = row.category
    return when {
        row.isDirect -> MaterialTheme.colorScheme.outline
        category == null -> MaterialTheme.finance.accent(UNCATEGORIZED_COLOR)
        else -> MaterialTheme.finance.accent(categoryColor(category, byId, index, type))
    }
}

// ---- Split bar ----

/** One colored segment of a split bar; [key] keeps a segment's animation across data changes. */
data class SplitPart(val key: Any, val weight: Float, val color: Color)

/** The weight of an amount in a split bar: nothing for a missing, negative or overflowed amount. */
internal fun splitWeight(cell: Cell): Float =
    if (cell.overflowed) 0f else (cell.estimate?.amountMinor ?: 0L).coerceAtLeast(0L).toFloat()

/**
 * [SplitBar] whose segments grow and shrink to new weights: a new segment grows from nothing, a
 * segment that is gone shrinks away. Instant under reduced motion.
 */
@Suppress("RememberInComposition") // Animatables are stored in remembered state maps, not recreated per recomposition.
@Composable
fun AnimatedSplitBar(parts: List<SplitPart>, modifier: Modifier = Modifier) {
    val instant = rememberReduceMotion() || LocalInspectionMode.current
    val weights = remember { mutableStateMapOf<Any, Animatable<Float, AnimationVector1D>>() }
    val colors = remember { mutableStateMapOf<Any, Color>() }
    val order = remember { mutableStateListOf<Any>() }
    if (weights.isEmpty() && parts.isNotEmpty()) {
        // First composition: register the segments now (formed when instant, else growing from nothing).
        parts.forEach { part ->
            weights[part.key] = Animatable(if (instant) part.weight else 0f)
            colors[part.key] = part.color
            order.add(part.key)
        }
    }
    LaunchedEffect(parts, instant) {
        val targets = parts.associate { it.key to it.weight }
        parts.forEach { part ->
            colors[part.key] = part.color
            if (part.key !in weights) weights[part.key] = Animatable(0f)
        }
        val stale = order.filter { it !in targets }
        order.clear()
        order.addAll(parts.map { it.key } + stale)
        coroutineScope {
            order.toList().forEach { key ->
                val animatable = weights[key] ?: return@forEach
                val target = targets[key] ?: 0f
                launch { if (instant) animatable.snapTo(target) else animatable.animateTo(target, FinoraMotion.grow()) }
            }
        }
        stale.forEach { key ->
            weights.remove(key)
            colors.remove(key)
            order.remove(key)
        }
    }
    // Weights are read inside the draw: the 450ms grow redraws the bar without recomposing it.
    SplitBar(
        parts = {
            order.mapNotNull { key ->
                val weight = weights[key]?.value ?: return@mapNotNull null
                val color = colors[key] ?: return@mapNotNull null
                weight to color
            }
        },
        modifier = modifier,
    )
}


// ---- Rows ----

/** A section title ("Categories") with an optional trailing link ("Show transactions"). */
@Composable
internal fun StatsSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    onLink: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier
        .fillMaxWidth()
        .padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (link != null && onLink != null) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onLink
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    link,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .pressScale(interaction)
                        .clip(PillShape)
                        .indication(interaction, LocalIndication.current)
                        .padding(horizontal = FinoraSpacing.xs),
                )
            }
        }
        trailing?.invoke()
    }
}

/** "57%"; "<1%" for a sliver. */
internal fun percentLabel(share: Share): String =
    if (share.permille in 1..4) "<1%" else "${(share.permille + 5) / 10}%"

/**
 * One row of a statistics list: icon, name and details, the amount and its share as a badge in
 * [tint]. [dimTitle] greys the name (a "Directly in" row); [muted] fades the whole row.
 */
@Composable
internal fun StatRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    cell: Cell?,
    share: Share?,
    tint: Color,
    modifier: Modifier = Modifier,
    dimTitle: Boolean = false,
    muted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .alpha(if (muted) FinoraAlpha.MUTED else 1f)
            .then(
                if (onClick != null) {
                    Modifier
                        .pressScale(interaction, PressScale.ROW)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClick = onClick
                        )
                } else {
                    Modifier
                },
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (dimTitle) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            CellAmount(cell, color = scheme.onSurface)
            if (share != null) TintedBadge(percentLabel(share), if (dimTitle) scheme.onSurfaceVariant else tint)
        }
    }
}

// ---- Categories ----

/**
 * Categories of the period. At the top level: a split bar and the root rows. In an opened category:
 * a back pill ("All categories" or the parent's name), the category header (icon, name, share of
 * the period, level total), the split bar and the rows, then a fold row that expands the
 * subcategories with nothing in the period. When everything is booked on the category itself, a
 * note with "Show transactions" replaces the bar and the rows. Tapping a parent drills in (the list
 * slides left, the bar re-forms); leaf rows, the header and "Show transactions" open filtered Transactions.
 */
@Composable
internal fun CategoryCard(
    report: CategoryReport,
    measure: Measure,
    base: TransactionFilter,
    compare: Boolean,
    categories: List<Category>,
    onEnter: (Long) -> Unit,
    onBack: (Int) -> Unit,
    onOpen: (TransactionFilter) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    val byId = remember(categories) { categories.associateBy { it.id } }
    val childCount = remember(categories) { categories.groupingBy { it.parentId }.eachCount() }
    val type = measure.categoryType
    val income = measure == Measure.INCOME
    val reduceMotion = rememberReduceMotion()
    val current = report.breadcrumb.lastOrNull()
    val openLevel = {
        onOpen(
            if (current == null) {
                base.copy(types = setOf(measure.operationType()))
            } else {
                AnalyticsFilters.drill(base, measure, DrillRow(current.id, current, report.total, isDirect = false, hasChildren = true))
            },
        )
    }
    Column(modifier.fillMaxWidth()) {
        if (showTitle) {
            StatsSectionTitle(
                stringResource(R.string.stats_categories),
                link = stringResource(R.string.stats_show_transactions),
                onLink = openLevel,
            )
        }
        // A short shift with the fade: a level change, not a page turn.
        val drillShift = with(LocalDensity.current) { FinoraMotion.DrillShift.roundToPx() }
        AnimatedContent(
            targetState = report,
            contentKey = { level -> level.breadcrumb.map { it.id } },
            transitionSpec = {
                if (reduceMotion) {
                    (fadeIn(FinoraMotion.reducedFade()) togetherWith fadeOut(FinoraMotion.reducedFade())) using
                        SizeTransform(clip = false) { _, _ -> snap() }
                } else {
                    // Deeper: the new level comes in from the right; back: from the left.
                    val dir = if (targetState.breadcrumb.size > initialState.breadcrumb.size) 1 else -1
                    (slideInHorizontally(FinoraMotion.drill()) { drillShift * dir } + fadeIn(
                        FinoraMotion.drill()
                    )) togetherWith
                            (slideOutHorizontally(FinoraMotion.drill()) { -drillShift * dir } + fadeOut(
                                FinoraMotion.drillOut()
                            )) using
                        SizeTransform(clip = false) { _, _ -> FinoraMotion.settle() }
                }
            },
            label = "categoryLevel",
        ) { level ->
            val owner = level.breadcrumb.lastOrNull()
            // The back pill, the level's header and its split change level with the rows, as one block.
            Column(Modifier.fillMaxWidth()) {
                if (owner != null) {
                    val depth = level.breadcrumb.size
                    FilterPill(
                        label = if (depth == 1) stringResource(R.string.stats_back_all) else level.breadcrumb[depth - 2].name,
                        active = false,
                        onClick = { onBack(depth - 1) },
                        leadingIcon = AppIcons.Previous,
                    )
                    DrillHeader(
                        category = owner,
                        tint = MaterialTheme.finance.accent(categoryColor(owner, byId, 0, type)),
                        report = level,
                        income = income,
                        onClick = openLevel,
                    )
                }
                if (!level.showsAllDirect()) {
                    CategorySplit(level, measure, categories, Modifier.padding(top = FinoraSpacing.md))
                }
                when {
                    owner != null && level.showsAllDirect() ->
                        AllDirectNote(owner, level.emptyChildren, income, onShow = openLevel)
                    level.lines.isEmpty() -> Text(
                        stringResource(R.string.stats_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = FinoraSpacing.lg),
                    )
                    else -> GroupedCard(Modifier
                        .fillMaxWidth()
                        .padding(top = FinoraSpacing.md)) {
                        val openRow = { row: DrillRow ->
                            if (row.categoryId != null && row.hasChildren && !row.isDirect) {
                                onEnter(row.categoryId)
                            } else {
                                onOpen(AnalyticsFilters.drill(base, measure, row))
                            }
                        }
                        level.lines.forEachIndexed { index, line ->
                            val previousOnly = compare && line.previous != null && line.row.cell.isEmpty
                            CategoryRow(
                                line = line,
                                tint = rowTint(line.row, index, type, byId),
                                children = line.row.categoryId?.let { childCount[it] } ?: 0,
                                compare = compare,
                                onOpen = if (previousOnly) null else ({ openRow(line.row) }),
                            )
                        }
                        if (level.levelKnown() && level.emptyChildren.isNotEmpty()) {
                            EmptyChildrenFold(
                                rows = level.emptyChildren,
                                trail = level.breadcrumb.map { it.id },
                                zero = level.total.estimate?.currency?.let { Cell.NONE.orZero(it) } ?: Cell.NONE,
                                firstIndex = level.lines.size,
                                type = type,
                                byId = byId,
                                childCount = childCount,
                                income = income,
                                onOpen = openRow,
                            )
                        }
                    }
                }
            }
        }
        if (!showTitle) TextAction(stringResource(R.string.stats_show_transactions), onClick = openLevel)
    }
}

/**
 * False when the level total reads "Unavailable" (overflowed, or nothing converted while some currencies
 * have no rate): then every child looks empty, so neither the fold row nor the all-direct note is shown.
 */
private fun CategoryReport.levelKnown(): Boolean =
    !levelTotal.overflowed && !(levelTotal.estimate == null && levelTotal.partial)

/** Variant C: the opened category has rows, all booked on the category itself, and the total is known. */
private fun CategoryReport.showsAllDirect(): Boolean = allDirect && levelKnown()

internal fun DrillRow.key(): Any = (categoryId ?: -1L) to isDirect

/** The opened category: icon, name, "62% of expenses · 9 transactions" and the level total (tappable). */
@Composable
private fun DrillHeader(category: Category, tint: Color, report: CategoryReport, income: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val count = report.levelTotal.operationCount
    val operations = pluralStringResource(R.plurals.analytics_operations, count, count)
    val subtitle = report.drillShare?.let { share ->
        stringResource(if (income) R.string.stats_drill_share_income else R.string.stats_drill_share, percentLabel(share), operations)
    } ?: operations
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(top = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(IconCatalog.get(category.icon), tint, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                category.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CellAmount(
            report.levelTotal,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = SpaceGrotesk),
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun CategoryRow(line: CategoryLine, tint: Color, children: Int, compare: Boolean, onOpen: (() -> Unit)?) {
    val row = line.row
    val previousOnly = compare && line.previous != null && row.cell.isEmpty
    val category = row.category
    val count = row.cell.operationCount
    val operations = pluralStringResource(R.plurals.analytics_operations, count, count)
    val subtitle = buildList {
        when {
            row.isDirect && category != null -> add(stringResource(R.string.stats_direct_subtitle, operations, category.name))
            row.hasChildren && children > 0 -> add(pluralStringResource(R.plurals.stats_subcategories, children, children) + " ›")
            count > 0 -> add(operations)
        }
        deltaText(line.delta).takeIf { it.isNotEmpty() }?.let(::add)
    }.joinToString(" · ")
    StatRow(
        // A direct row shows the opened category's own icon, muted: rowTint gives it the outline color.
        icon = { RoundIcon(if (category == null) AppIcons.Help else IconCatalog.get(category.icon), tint) },
        title = rowLabel(row),
        subtitle = subtitle,
        cell = if (previousOnly) null else row.cell,
        share = line.share,
        tint = tint,
        dimTitle = row.isDirect,
        muted = previousOnly,
        onClick = onOpen,
    )
}

/**
 * The last row of an opened category: "3 more with no spending". Tapping it expands those subcategories
 * in place (amount [zero], no share); a parent among them drills in, a leaf opens its (empty) operations.
 * The open state survives recreation and is kept per opened category ([trail]).
 */
@Composable
private fun EmptyChildrenFold(
    rows: List<DrillRow>,
    trail: List<Long>,
    zero: Cell,
    firstIndex: Int,
    type: CategoryType,
    byId: Map<Long, Category>,
    childCount: Map<Long?, Int>,
    income: Boolean,
    onOpen: (DrillRow) -> Unit,
) {
    var expanded by rememberSaveable(trail) { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else FinoraMotion.rotate(),
        label = "foldChevron",
    )
    AnimatedVisibility(
        visible = expanded,
        enter = FinoraMotion.expandIn(reduceMotion),
        exit = FinoraMotion.collapseOut(reduceMotion),
    ) {
        Column {
            rows.forEachIndexed { offset, row ->
                CategoryRow(
                    line = CategoryLine(row.copy(cell = zero), share = null, previous = null, delta = null),
                    tint = rowTint(row, firstIndex + offset, type, byId),
                    children = row.categoryId?.let { childCount[it] } ?: 0,
                    compare = false,
                    onOpen = { onOpen(row) },
                )
            }
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val label = pluralStringResource(if (income) R.plurals.stats_more_empty_income else R.plurals.stats_more_empty, rows.size, rows.size)
    val state = stringResource(if (expanded) R.string.account_list_archived_expanded else R.string.account_list_archived_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button
            ) { expanded = !expanded }
            .semantics { stateDescription = state }
            .heightIn(min = 48.dp)
            .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Icon(AppIcons.Dropdown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.rotate(rotation))
    }
}

/** Variant C: everything in the period is booked on [owner] itself; one note and one action. */
@Composable
private fun AllDirectNote(owner: Category, children: List<DrillRow>, income: Boolean, onShow: () -> Unit) {
    val names = children.mapNotNull { it.category?.name }
    val text = buildString {
        append(stringResource(if (income) R.string.stats_all_direct_income else R.string.stats_all_direct, owner.name))
        if (names.isNotEmpty()) append(stringResource(R.string.stats_all_direct_children, names.joinToString(", "))) else append(".")
    }
    EmptyCard(
        text = text,
        modifier = Modifier.padding(top = FinoraSpacing.md),
        icon = AppIcons.Info,
        actionLabel = stringResource(R.string.stats_show_transactions),
        onAction = onShow,
    )
}

// ---- Breakdowns ----

/** One row of a by-account or by-tag breakdown. */
data class BreakdownItem(
    val key: Any,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val cell: Cell,
    val share: Share?,
    val onClick: (() -> Unit)?,
)

/** A titled breakdown: split bar over a grouped card of rows with amounts and shares. */
@Composable
internal fun BreakdownCard(title: String, items: List<BreakdownItem>, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier.fillMaxWidth()) {
        StatsSectionTitle(title)
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedSplitBar(items.map { SplitPart(it.key, splitWeight(it.cell), it.tint) }, Modifier.padding(top = FinoraSpacing.md))
        GroupedCard(Modifier
            .fillMaxWidth()
            .padding(top = FinoraSpacing.md)) {
            items.forEach { item ->
                StatRow(
                    icon = { RoundIcon(item.icon, item.tint) },
                    title = item.label,
                    subtitle = item.cell.operationCount.takeIf { it > 0 }
                        ?.let { pluralStringResource(R.plurals.analytics_operations, it, it) },
                    cell = item.cell,
                    share = item.share,
                    tint = item.tint,
                    onClick = item.onClick,
                )
            }
        }
    }
}
