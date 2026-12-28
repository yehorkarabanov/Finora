package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.AnimatedSplitBar
import com.yehor.finora.designsystem.chart.DifferenceLine
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.chart.ProgressLine
import com.yehor.finora.designsystem.chart.SplitPart
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.EventFigures
import com.yehor.finora.designsystem.component.display.LabeledAmounts
import com.yehor.finora.designsystem.component.display.NewMark
import com.yehor.finora.designsystem.component.display.NoteTone
import com.yehor.finora.designsystem.component.display.OwesText
import com.yehor.finora.designsystem.component.display.ProgressIcon
import com.yehor.finora.designsystem.component.display.SheetTotal
import com.yehor.finora.designsystem.component.display.TotalPlace
import com.yehor.finora.designsystem.component.display.TotalRow
import com.yehor.finora.designsystem.component.display.color
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MenuCard
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance

/** Small signs of a state. A look without dots draws some of them its own way and leaves out others. */
@Composable
internal fun StatesSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("States", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        GroupedCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EventFigures(LabeledAmounts("Spent together", listOf("366.00 $", "24.00 €")), LabeledAmounts("My share so far", listOf("78.00 $")), 1, 3, "1 of 3 split")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProgressIcon(1, 3, AppIcons.Event, scheme.primary)
                    NewMark()
                    NoteTone.entries.forEach { Text(it.name, style = MaterialTheme.typography.bodySmall, color = it.color) }
                }
                PartsLine(listOf(LinePart(1, 80.0, scheme.onSurface), LinePart(2, 40.0, finance.expense), LinePart(3, 40.0, finance.income)))
                DifferenceLine(-4_200, largest = 16_200, finance.expense)
                TotalPlace.entries.forEach { SheetTotal("Left", "45.00 $", it) }
                TotalRow("My share", "80.00 $")
                MenuCard(
                    listOf(
                        MenuAction("Transactions", AppIcons.Receipt, {}),
                        MenuAction("Edit", AppIcons.Edit, {}),
                        MenuAction("Delete", AppIcons.Delete, {}, destructive = true),
                    ),
                )
                ProgressLine(done = 2, all = 5)
                AnimatedSplitBar(listOf(SplitPart(1, 5f, finance.expense), SplitPart(2, 3f, scheme.primary), SplitPart(3, 2f, finance.income)))
                OwesText("Anna", "me", "Anna → me", style = MaterialTheme.typography.bodyLarge)
                PillFlow {
                    FilterPill("Anna", active = true, {}, person = AvatarPerson("Anna", finance.expense))
                    FilterPill("Denys", active = false, {}, person = AvatarPerson("Denys", finance.income), absent = true)
                }
            }
        }
        TitledSection("Titled section", actionLabel = "See all", onAction = {}) {
            GroupedCard { TotalRow("My share", "80.00 $", Modifier.padding(16.dp)) }
        }
    }
}
