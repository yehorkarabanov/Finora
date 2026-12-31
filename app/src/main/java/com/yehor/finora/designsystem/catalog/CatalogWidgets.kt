package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.widget.AccountSquare
import com.yehor.finora.designsystem.component.widget.ActionPill
import com.yehor.finora.designsystem.component.widget.FigureTile
import com.yehor.finora.designsystem.component.widget.HalfPill
import com.yehor.finora.designsystem.component.widget.SquareState
import com.yehor.finora.designsystem.component.widget.SwipeSquare
import com.yehor.finora.designsystem.component.widget.WidgetPage
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.widgetFigure
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.widget.CategoryRing
import com.yehor.finora.designsystem.nothing.widget.SpendingDay
import com.yehor.finora.designsystem.nothing.widget.SpendingDots
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.finance

/** Squares with pages and tiles with a figure, two in a row. */
@Composable
internal fun WidgetsSection(modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Widgets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        ActionPill(AppIcons.Add, "Add account", {})
        ActionPill(AppIcons.Archive, "Restore from backup", {}, primary = false)
        WidgetRow({ HalfPill(AppIcons.Data, "Data", {}) }, { HalfPill(AppIcons.Settings, "Settings", {}) })
        WidgetRow(
            start = {
                Pages(2) { page ->
                    if (page == 0) {
                        WidgetPage("Spending by day", note = { Text("Oct 11, 320 $") }) {
                            SpendingDots(MonthOfSpending, offset = 3, week = listOf("M", "T", "W", "T", "F", "S", "S"), red = 10, description = "Most was spent on October 11")
                        }
                    } else {
                        WidgetPage("Average per day", note = { Text("in October") }) { Figure("177") }
                    }
                }
            },
            end = {
                Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
                    FigureTile("Income", Modifier.fillMaxWidth().weight(1f), dot = finance.income) { Figure("194.67") }
                    FigureTile("Expense", Modifier.fillMaxWidth().weight(1f), dot = finance.negative) { Figure("5490.73") }
                }
            },
        )
        WidgetRow(
            start = { Tiles("vs last month" to "+12%", "Days without spending" to "4") },
            end = {
                Pages(3) { page ->
                    val percent = listOf(38, 23, 1)[page]
                    WidgetPage(listOf("Food", "Home", "Health")[page], note = { Text("2086 $") }) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            CategoryRing(percent, finance.expense)
                            Figure("$percent%")
                        }
                    }
                }
            },
        )
        WidgetRow(
            start = { Account("Main card", "-612.30 $", listOf(9, 8, 8, 5, 6, 4, 3)) },
            end = { Account("A savings account with a long name", "+500.00 $", listOf(2, 2, 3, 3, 6, 7, 7)) },
        )
        WidgetRow(
            start = {
                Pages(1) {
                    WidgetPage("Spending by month") {
                        SpendingDots(YearOfSpending, offset = 0, week = emptyList(), red = 6, description = "Most was spent in July")
                    }
                }
            },
            end = {
                Pages(1) {
                    WidgetPage("Spending by day") {
                        SpendingDots(List(31) { SpendingDay(null, "") }, offset = 6, week = listOf("S", "M", "T", "W", "T", "F", "S"), red = null, description = "No spending yet")
                    }
                }
            },
        )
    }
}

private val MonthOfSpending = List(31) { day -> SpendingDay(if (day == 10) 320L else (day * 37L % 11 * 14).takeIf { day < 24 }, "") }
private val YearOfSpending = "JFMAMJJASOND".mapIndexed { month, letter -> SpendingDay((month * 5L % 7 + 1) * 100 + month, letter.toString()) }

@Composable
private fun Pages(pages: Int, page: @Composable (Int) -> Unit) = SwipeSquare(pages, remember { SquareState() }, page = page)

@Composable
private fun Account(name: String, change: String, line: List<Long>) {
    val tint = MaterialTheme.finance.income
    AccountSquare(
        AppIcons.Account, tint, name, spoken = name, onClick = {},
        change = { Text(change, style = MaterialTheme.typography.bodySmall) },
        thread = { WaveChart(line, it, sparkline = true, color = tint, label = { "" }) },
    ) { AmountText("4218.40", MaterialTheme.typography.titleLarge, MaterialTheme.colorScheme.onSurface, symbol = "$", tail = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun Figure(text: String) = MainFigure(text, FigureSize.Pair, AmountStyle, MaterialTheme.colorScheme.onSurface, Modifier.widgetFigure())

@Composable
private fun Tiles(vararg figures: Pair<String, String>) = Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
    figures.forEach { (label, figure) -> FigureTile(label, Modifier.fillMaxWidth().weight(1f), onClick = {}) { Figure(figure) } }
}
