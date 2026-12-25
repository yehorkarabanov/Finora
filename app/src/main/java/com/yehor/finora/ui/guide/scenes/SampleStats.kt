package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.analytics.delta
import com.yehor.finora.domain.analytics.share
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.analytics.CategoryCard
import com.yehor.finora.ui.analytics.CategoryLine
import com.yehor.finora.ui.analytics.CategoryReport
import com.yehor.finora.ui.guide.stage.GuideScene

/** What went on [category]: [amount] in [operations] entries, [before] in the period before it, and what is [inside]. */
internal class Spent(
    val category: Category,
    val amount: String,
    val operations: Int = 1,
    val before: String? = null,
    val inside: List<Spent> = emptyList(),
) {
    val cell: Cell get() = sampleCell(money(amount).amountMinor, operations)
    val cellBefore: Cell? get() = before?.let { sampleCell(money(it).amountMinor) }
}

/** The sum of the lines, as the report shows it. */
internal fun List<Spent>.total(): Cell = sampleCell(sumOf { it.cell.minor }, sumOf { it.operations })

internal val Cell.minor: Long get() = estimate?.amountMinor ?: 0L

/** The anchor of line [index] of a [SpentCard]. */
internal fun spentAnchor(index: Int): String = "spent:$index"

/** Height of a line with its amount and share. */
private val SpentLineHeight = 72.dp

/**
 * The category report of Stats over [lines], the biggest first, or [open]'s subcategories with the way back above them.
 * With [compare] each line says what has changed.
 */
@Composable
internal fun GuideScene.SpentCard(lines: List<Spent>, open: Spent? = null, compare: Boolean = false) {
    val level = open?.inside ?: lines
    val total = lines.total()
    val levelTotal = level.total()
    val report = CategoryReport(
        total = total,
        previousTotal = null,
        totalDelta = null,
        levelTotal = levelTotal,
        breadcrumb = listOfNotNull(open?.category),
        lines = level.map { line ->
            CategoryLine(
                line.row(),
                line.cell.partOf(levelTotal),
                line.cellBefore.takeIf { compare },
                line.cellBefore?.takeIf { compare }?.let { delta(line.cell.estimate, it.estimate) },
            )
        },
        split = TopSplit(level.map { it.row() }, null, null),
        emptyChildren = emptyList(),
        allDirect = false,
        drillShare = if (open == null) null else levelTotal.partOf(total),
    )
    // The card counts a category's children by their parent.
    val categories = lines.flatMap { line -> listOf(line.category) + line.inside.map { it.category.copy(parentId = line.category.id) } }
    Box {
        CategoryCard(report, Measure.EXPENSE, TransactionFilter(), compare, categories, {}, {}, {})
        // The lines cannot be marked one by one: these stand where they are.
        Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.Bottom) {
            level.indices.forEach { Spacer(Modifier.fillMaxWidth().height(SpentLineHeight).anchor(spentAnchor(it))) }
        }
    }
}

private fun Spent.row() = DrillRow(category.id, category, cell, isDirect = false, hasChildren = inside.isNotEmpty())

/** The share of this in [whole], for the badge of its line. */
internal fun Cell.partOf(whole: Cell): Share? = estimate?.let { part -> whole.estimate?.let { share(part, it) } }
