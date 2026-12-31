package com.yehor.finora.ui.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.AnimatedSplitBar
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartPick
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.chart.PickPartsLine
import com.yehor.finora.designsystem.chart.ShadedPart
import com.yehor.finora.designsystem.chart.SplitPart
import com.yehor.finora.designsystem.chart.letsGo
import com.yehor.finora.designsystem.chart.partDot
import com.yehor.finora.designsystem.chart.rememberPartPick
import com.yehor.finora.designsystem.chart.rememberSplitMemory
import com.yehor.finora.designsystem.chart.shades
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.ShareLabel
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.SplitCard
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.component.list.HeaderAction
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.PartIcon
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.TitleRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.pressable
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.Palette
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

// Sections of the Statistics screen: the category drill-down and the by-account / by-tag breakdowns.

/** "Food", "No subcategory" (the opened category's own amount) or "Uncategorized". */
@Composable
fun rowLabel(row: DrillRow): String = when {
    row.isDirect -> stringResource(R.string.stats_no_subcategory)
    else -> row.category?.name ?: stringResource(R.string.picker_uncategorized)
}

private val UncategorizedColor = Palette.Tones.charcoal.stored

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
        category == null -> MaterialTheme.finance.accent(UncategorizedColor)
        else -> MaterialTheme.finance.accent(categoryColor(category, byId, index, type))
    }
}

// ---- Split bar ----

/** The lines of an opened category as parts of one line. What is booked on the category itself is a ring. */
@Composable
private fun shadedParts(level: CategoryReport, type: CategoryType, byId: Map<Long, Category>): List<ShadedPart> {
    val shown = level.lines.withIndex().filterNot { it.value.row.cell.isEmpty }
    val tints = shown.map { (index, line) -> rowTint(line.row, index, type, byId) }
    val ink = MaterialTheme.colorScheme.onSurface
    return remember(level, tints, ink) {
        shades(tints, ink).mapIndexed { at, shade ->
            val row = shown[at].value.row
            ShadedPart(row.key(), splitWeight(row.cell).toDouble(), tints[at], shade, ring = row.isDirect)
        }
    }
}

/** The weight of an amount in a split bar: nothing for a missing, negative or overflowed amount. */
internal fun splitWeight(cell: Cell): Float =
    if (cell.overflowed) 0f else (cell.estimate?.amountMinor ?: 0L).coerceAtLeast(0L).toFloat()

// ---- Rows ----

/**
 * A section title ("Categories") with an optional trailing link ("Show transactions"). It owns the gaps around it: 24dp to
 * the section above in the 12dp list, 8dp to its content.
 */
@Composable
internal fun StatsSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    onLink: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    TitleRow(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = it.semantics { heading() },
            )
        },
        modifier = modifier.padding(top = FinoraSpacing.md, bottom = FinoraSpacing.sm),
    ) {
        if (link != null && onLink != null) {
            HeaderAction(link, onLink)
        }
        trailing?.invoke()
    }
}

/** "57%"; "<1%" for a sliver. */
internal fun percentLabel(share: Share): String =
    if (share.permille in 1..4) "<1%" else "${(share.permille + 5) / 10}%"

/**
 * One row of a statistics list: a [ListRow] with the amount and its share as a badge in [tint].
 * [dimTitle] greys the name (a "Directly in" row); [muted] also fades the icon and greys the amount.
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
    subtitleModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        icon = { Box(if (muted) Modifier.alpha(FinoraAlpha.MUTED) else Modifier) { icon() } },
        title = title,
        subtitle = subtitle?.ifEmpty { null },
        trailing = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                CellAmount(cell, color = if (muted) scheme.onSurfaceVariant else scheme.onSurface)
                if (share != null) ShareLabel(percentLabel(share), if (dimTitle) scheme.onSurfaceVariant else tint)
            }
        },
        modifier = modifier,
        onClick = onClick,
        titleWeight = FontWeight.SemiBold,
        titleColor = if (dimTitle || muted) scheme.onSurfaceVariant else Color.Unspecified,
        subtitleModifier = subtitleModifier,
    )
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
    /** One widget of a page of them: the title on the card, one line of shares and the [BRIEF_LINES] largest, until all are asked for. */
    brief: Boolean = false,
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
    var allShown by rememberSaveable(measure) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (showTitle && !brief) {
            StatsSectionTitle(
                stringResource(R.string.stats_categories),
                link = stringResource(R.string.stats_show_transactions),
                onLink = openLevel,
            )
        }
        // Over the levels: the split of the next one starts from the colours of this one.
        val splitMemory = rememberSplitMemory()
        // A short shift with the fade: a level change, not a page turn.
        val drillShift = with(LocalDensity.current) { Dimens.Motion.DrillShift.roundToPx() }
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
                        modifier = Modifier.trimTarget(),
                    )
                    DrillHeader(
                        category = owner,
                        tint = MaterialTheme.finance.accent(categoryColor(owner, byId, 0, type)),
                        report = level,
                        income = income,
                        onClick = openLevel,
                    )
                }
                // Inside a category the parts are told apart by shades, and one can be picked.
                val pick = if (owner != null) rememberPartPick() else null
                val parts = if (pick != null) shadedParts(level, type, byId) else emptyList()
                val folded = brief && owner == null && !allShown && level.lines.size > BRIEF_LINES
                val split: (@Composable () -> Unit)? = when {
                    level.showsAllDirect() -> null
                    pick != null -> {
                        { PickPartsLine(parts, pick) }
                    }
                    brief -> {
                        {
                            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                                if (owner == null) {
                                    BriefTitle(
                                        stringResource(if (income) R.string.stats_came_from else R.string.stats_went_to),
                                        stringResource(if (folded) R.string.stats_back_all else R.string.stats_show_transactions),
                                        onLink = { if (folded) allShown = true else openLevel() },
                                    )
                                }
                                PartsLine(
                                    level.lines.mapIndexedNotNull { index, line ->
                                        line.row.takeIf { !it.cell.isEmpty }?.let { LinePart(it.key(), splitWeight(it.cell).toDouble(), rowTint(it, index, type, byId)) }
                                    },
                                    play = true,
                                )
                            }
                        }
                    }
                    else -> {
                        { CategorySplit(level, measure, categories, memory = splitMemory) }
                    }
                }
                val belowHeader = if (owner != null) Modifier.padding(top = FinoraSpacing.md) else Modifier
                when {
                    owner != null && level.showsAllDirect() ->
                        AllDirectNote(owner, level.emptyChildren, income, onShow = openLevel)
                    level.lines.isEmpty() -> {
                        if (split != null) Box(belowHeader) { split() }
                        EmptyCard(stringResource(R.string.stats_no_data), belowHeader)
                    }
                    else -> SplitCard((if (split != null) belowHeader else Modifier).letsGo(pick), split) {
                        val openRow = { row: DrillRow ->
                            if (row.categoryId != null && row.hasChildren && !row.isDirect) {
                                onEnter(row.categoryId)
                            } else {
                                onOpen(AnalyticsFilters.drill(base, measure, row))
                            }
                        }
                        val lineRow = @Composable { index: Int, line: CategoryLine ->
                            val previousOnly = compare && line.previous != null && line.row.cell.isEmpty
                            CategoryRow(
                                line = line,
                                tint = rowTint(line.row, index, type, byId),
                                children = line.row.categoryId?.let { childCount[it] } ?: 0,
                                compare = compare,
                                part = parts.find { it.key == line.row.key() },
                                pick = pick,
                                onOpen = if (previousOnly) null else ({ openRow(line.row) }),
                            )
                        }
                        val first = if (brief && owner == null) BRIEF_LINES else level.lines.size
                        level.lines.take(first).forEachIndexed { index, line -> lineRow(index, line) }
                        AnimatedVisibility(
                            visible = !folded,
                            enter = FinoraMotion.expandIn(reduceMotion),
                            exit = FinoraMotion.collapseOut(reduceMotion),
                        ) {
                            Column { level.lines.drop(first).forEachIndexed { index, line -> lineRow(first + index, line) } }
                        }
                        if (!folded && level.levelKnown() && level.emptyChildren.isNotEmpty()) {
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

/** How many categories a brief card names before all of them are asked for. */
internal const val BRIEF_LINES = 3

/** "Where it went" and the link beside it, on the card itself. */
@Composable
internal fun BriefTitle(title: String, link: String?, modifier: Modifier = Modifier, onLink: () -> Unit) = TitleRow(
    modifier = modifier,
    title = {
        Text(title, it.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    },
) { if (link != null) HeaderAction(link, onLink) }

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
            .padding(top = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(IconCatalog.get(category.icon), tint, size = FinoraSize.badgeLg)
        Column(Modifier.weight(1f)) {
            Text(
                category.name,
                style = MaterialTheme.typography.titleMedium,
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
            style = MaterialTheme.typography.titleLarge,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun CategoryRow(
    line: CategoryLine,
    tint: Color,
    children: Int,
    compare: Boolean,
    /** Its place on the line over the rows, when a part of it can be picked with [pick]. */
    part: ShadedPart? = null,
    pick: PartPick? = null,
    onOpen: (() -> Unit)?,
) {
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
        icon = {
            val icon = if (category == null) AppIcons.Help else IconCatalog.get(category.icon)
            if (part != null && pick != null) PartIcon(icon, part, pick, stringResource(R.string.stats_show_part, rowLabel(row))) else RoundIcon(icon, tint)
        },
        title = rowLabel(row),
        subtitle = subtitle,
        cell = if (previousOnly) null else row.cell,
        share = line.share,
        tint = tint,
        dimTitle = row.isDirect,
        muted = previousOnly,
        subtitleModifier = if (part != null && pick != null) Modifier.partDot(part, pick, MaterialTheme.typography.bodySmall) else Modifier,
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
    val scheme = MaterialTheme.colorScheme
    val label = pluralStringResource(if (income) R.plurals.stats_more_empty_income else R.plurals.stats_more_empty, rows.size, rows.size)
    val state = stringResource(if (expanded) R.string.account_list_archived_expanded else R.string.account_list_archived_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .pressable({ expanded = !expanded }, scale = PressScale.ROW)
            .semantics { stateDescription = state }
            .heightIn(min = FinoraSize.touch)
            .padding(horizontal = ListRowInset, vertical = FinoraSpacing.md),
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

/** A titled breakdown: split bar and rows with amounts and shares. */
@Composable
internal fun BreakdownCard(title: String, items: List<BreakdownItem>, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier.fillMaxWidth()) {
        StatsSectionTitle(title)
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SplitCard(
            if (note != null) Modifier.padding(top = FinoraSpacing.md) else Modifier,
            split = { AnimatedSplitBar(items.map { SplitPart(it.key, splitWeight(it.cell), it.tint) }) },
        ) {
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
