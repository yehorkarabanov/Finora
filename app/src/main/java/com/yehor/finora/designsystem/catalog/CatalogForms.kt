package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.DayToCome
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.FigureOrRow
import com.yehor.finora.designsystem.component.display.LedgerTotal
import com.yehor.finora.designsystem.component.display.TotalPlace
import com.yehor.finora.designsystem.component.display.newTitle
import com.yehor.finora.designsystem.component.input.HeadlineField
import com.yehor.finora.designsystem.component.input.PickerStrip
import com.yehor.finora.designsystem.component.layout.ChartApart
import com.yehor.finora.designsystem.component.layout.FigureAndChart
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.ThreadedRow
import com.yehor.finora.designsystem.component.list.threadsOf
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.component.widget.SwitchTile
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.chart.MonthColumns
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.finance
import java.time.LocalDate

/** The colours that the strip offers. */
private val Offered = listOf(0xFFDC2626L, 0xFFD97706L, 0xFF16A34AL, 0xFF1E88E5L, 0xFF7C3AEDL, 0xFFDB2777L, 0xFF8D5B3AL, 0xFF64748BL)

/** The pieces of forms, trees and pages about data. */
@Composable
internal fun FormsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Forms", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        GroupedCard {
            val levels = listOf(0, 1, 2, 1)
            val threads = threadsOf(levels)
            levels.forEachIndexed { index, level ->
                ThreadedRow(
                    threads[index],
                    open = levels.getOrElse(index + 1) { 0 } > level,
                    badge = { if (it == 0) FinoraSize.badgeLg else FinoraSize.badge },
                ) {
                    ListRow({ RoundIcon(AppIcons.Tag, scheme.primary, size = if (level == 0) FinoraSize.badgeLg else FinoraSize.badge) }, "Level $level", null, {})
                }
            }
        }
        HeadlineField("Coffee", {}, "Name")
        GroupedCard {
            PickerStrip(Offered, selected = Offered[2], key = { it }) { color, _ ->
                Box(Modifier.size(40.dp).background(finance.swatch(color), CircleShape))
            }
        }
        FigureCard { MonthColumns(List(28) { 6 + it * 7 % 23 }, mapOf(0 to "Sep 2024", 27 to "Dec"), "Transactions by month") }
        WidgetRow(
            { ActionSquare(AppIcons.Export, "Back up now", "A file for you to keep", scheme.primary, {}) },
            { ActionSquare(AppIcons.Delete, "Delete", "Asks first", scheme.error, {}, enabled = false) },
        )
        GroupedCard { SwitchTile(AppIcons.Cloud, "Google copy", "Every night", scheme.primary, checked = true, {}) }
        TotalPlace.entries.forEach { place ->
            FigureOrRow(place, figure = { Text("A figure at the top", color = scheme.onSurface) }) { Text("A row at the bottom", color = scheme.onSurface) }
        }
        SecondaryButton("Delete all data", {}, destructive = true)
        val day = LocalDate.of(2026, 11, 5)
        DayToCome("Next: 5 Nov", "in 3 days", day, today = day.minusDays(3)) { Text("Next: 5 Nov", color = scheme.onSurface) }
        FigureAndChart(chart = { Text("The chart", color = scheme.onSurfaceVariant) }) { Text("The figure", color = scheme.onSurface) }
        ChartApart { Text("The chart apart", color = scheme.onSurfaceVariant) }
        GroupedCard {
            ListRow({ RoundIcon(AppIcons.Tag, scheme.primary) }, "Zara", null, {}, titleContent = newTitle("Zara", new = true))
            LedgerTotal("Balance now", "4218.40 $")
        }
    }
}
