package com.yehor.finora.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.AnimatedSplitBar
import com.yehor.finora.designsystem.chart.SplitMemory
import com.yehor.finora.designsystem.chart.SplitPart
import com.yehor.finora.designsystem.chart.rememberSplitMemory
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.category.Category

/** Color dot before a legend entry. */
private val LegendDotSize = 8.dp

/** The first [top] legend lines of a split and how many more there are. */
data class SplitLegend(val top: List<CategoryLine>, val more: Int, val indices: List<Int> = emptyList())

/** The non-empty lines of [report] in report order: the first [max] and the count of the rest. */
fun splitLegend(report: CategoryReport, max: Int = 3): SplitLegend {
    val entries = report.lines.withIndex().filterNot { it.value.row.cell.isEmpty }
    val top = entries.take(max)
    return SplitLegend(top.map { it.value }, (entries.size - max).coerceAtLeast(0), top.map { it.index })
}

/**
 * The split bar of a category report: one segment per non-empty line, in the line's tint. With
 * [legend] > 0, up to that many "dot name share" entries below it and a "+N" badge for the rest.
 * The bar stays composed when empty (it draws nothing) so a level that empties still animates out.
 */
@Composable
internal fun CategorySplit(
    report: CategoryReport,
    measure: Measure,
    categories: List<Category>,
    modifier: Modifier = Modifier,
    legend: Int = 0,
    memory: SplitMemory = rememberSplitMemory(),
) {
    val byId = remember(categories) { categories.associateBy { it.id } }
    val type = measure.categoryType
    val parts = report.lines.mapIndexedNotNull { index, line ->
        val row = line.row
        if (row.cell.isEmpty) null else SplitPart(row.key(), splitWeight(row.cell), rowTint(row, index, type, byId))
    }
    Column(modifier) {
        AnimatedSplitBar(parts, memory = memory)
        val entries = if (legend > 0) splitLegend(report, legend) else null
        if (entries != null && entries.top.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = FinoraSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                entries.top.forEachIndexed { at, line ->
                    val index = entries.indices[at]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                        Box(Modifier.size(LegendDotSize).background(rowTint(line.row, index, type, byId), CircleShape))
                        val share = line.share?.let { " " + percentLabel(it) }.orEmpty()
                        Text(
                            rowLabel(line.row) + share,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (entries.more > 0) FinoraBadge("+${entries.more}")
            }
        }
    }
}
