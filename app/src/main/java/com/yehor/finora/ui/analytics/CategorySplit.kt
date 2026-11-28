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
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.category.Category

/** The first [top] legend lines of a split and how many more there are. */
data class SplitLegend(val top: List<CategoryLine>, val more: Int)

/** The non-empty lines of [report] in report order: the first [max] and the count of the rest. */
fun splitLegend(report: CategoryReport, max: Int = 3): SplitLegend {
    val lines = report.lines.filterNot { it.row.cell.isEmpty }
    return SplitLegend(lines.take(max), (lines.size - max).coerceAtLeast(0))
}

/**
 * The split bar of a category report: one segment per non-empty line, in the line's tint. With
 * [legend] > 0, up to that many "dot name share" entries below it and a "+N" badge for the rest.
 * Draws nothing when the report has no non-empty lines.
 */
@Composable
internal fun CategorySplit(
    report: CategoryReport,
    measure: Measure,
    categories: List<Category>,
    modifier: Modifier = Modifier,
    legend: Int = 0,
) {
    val byId = remember(categories) { categories.associateBy { it.id } }
    val type = measure.categoryType
    val parts = report.lines.mapIndexedNotNull { index, line ->
        val row = line.row
        if (row.cell.isEmpty) null else SplitPart(row.key(), splitWeight(row.cell), rowTint(row, index, type, byId))
    }
    if (parts.isEmpty()) return
    Column(modifier) {
        AnimatedSplitBar(parts)
        if (legend > 0) {
            val entries = splitLegend(report, legend)
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                entries.top.forEach { line ->
                    val index = report.lines.indexOf(line)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).background(rowTint(line.row, index, type, byId), CircleShape))
                        val share = line.share?.let { " " + percentLabel(it) }.orEmpty()
                        Text(
                            rowLabel(line.row) + share,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (entries.more > 0) FinoraBadge("+${entries.more}")
            }
        }
    }
}
