package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.DifferenceLine
import com.yehor.finora.designsystem.chart.PartsLine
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
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MenuCard
import com.yehor.finora.designsystem.dots.DotArch
import com.yehor.finora.designsystem.dots.DotArrow
import com.yehor.finora.designsystem.dots.DotBalance
import com.yehor.finora.designsystem.dots.DotCloud
import com.yehor.finora.designsystem.dots.DotLine
import com.yehor.finora.designsystem.dots.LinePart
import com.yehor.finora.designsystem.dots.Salute
import com.yehor.finora.designsystem.dots.ShareRing
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance

/** The small drawings of dots. Those that belong to one look only are empty in the other. */
@Composable
internal fun DotsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dots", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        FigureCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DotLine(listOf(LinePart("me", 1.0, scheme.onSurface), LinePart("Anna", 1.0, finance.income), LinePart("Denis", 1.0, finance.expense)))
                DotLine(listOf(LinePart("card", 998.0, finance.income), LinePart("cash", 1.0, finance.expense), LinePart("jar", 1.0, scheme.onSurface)))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    listOf(0 to 3, 1 to 3, 39 to 40, 3 to 3).forEach { (done, all) ->
                        ShareRing(done, all) { Icon(AppIcons.Event, contentDescription = null, Modifier.size(18.dp), tint = scheme.onSurface) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Anna", color = scheme.onSurface)
                    DotArrow()
                    Text("me", color = scheme.onSurface)
                }
                listOf(16_200L, -4_200L, 1L, 0L).forEach { DotBalance(it, largest = 16_200, scheme.onSurface) }
                DotBalance(-16_200, largest = 16_200, finance.expense)
            }
        }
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
                OwesText("Anna", "me", "Anna → me", style = MaterialTheme.typography.bodyLarge)
                PillFlow {
                    FilterPill("Anna", active = true, {}, person = AvatarPerson("Anna", finance.expense))
                    FilterPill("Denys", active = false, {}, person = AvatarPerson("Denys", finance.income), absent = true)
                }
            }
        }
        Salute(Modifier.align(Alignment.CenterHorizontally))
        DotCloud(finance.expense, Modifier.align(Alignment.CenterHorizontally)) {
            Box(Modifier.size(74.dp).background(finance.expense, CircleShape))
        }
        DotArch(Modifier.align(Alignment.CenterHorizontally).size(234.dp, 176.dp))
    }
}
