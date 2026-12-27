package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.ChartValues
import com.yehor.finora.designsystem.chart.CompareLegend
import com.yehor.finora.designsystem.chart.ShareBar
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.chart.chartHeight
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.ErrorNote
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.LockNotice
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.ShareLabel
import com.yehor.finora.designsystem.component.display.Wordmark
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.input.KeypadCard
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.PairedControls
import com.yehor.finora.designsystem.component.layout.PairedLabelStyle
import com.yehor.finora.designsystem.component.layout.SplitCard
import com.yehor.finora.designsystem.component.layout.StickyBar
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.KeypadNumStyle
import com.yehor.finora.designsystem.theme.finance

/** The main figure of a screen and what stands around it. */
@Composable
internal fun FiguresSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Figures", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Wordmark()
        FigureCard {
            Overline("Spent in November", heading = true)
            MainFigure("1420.50", FigureSize.Hero, AmountHeroStyle, scheme.onSurface, Modifier.figureAir(), symbol = "$")
            FinoraBadge("8% less than October")
        }
        PairedControls(
            secondLabel = "November",
            first = { compact ->
                val names = listOf("Week", "Month", "Year")
                SegmentedPill(if (compact) listOf("Wk", "Mo", "Yr") else names, selected = 1, onSelect = {}, descriptions = names)
            },
            second = {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    RoundIconButton(AppIcons.Previous, "Previous", onClick = {}, contained = false)
                    Text("November", style = PairedLabelStyle, color = scheme.onSurface)
                    RoundIconButton(AppIcons.Next, "Next", onClick = {}, contained = false)
                }
            },
        )
        Text("Spending per day", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        WaveChart(
            values = listOf(120L, 0L, 340L, 80L, 910L, 260L, 40L, 0L, 510L, 300L),
            kind = ChartValues.Spending,
            label = { "" },
            modifier = Modifier.fillMaxWidth().height(chartHeight(150.dp, 112.dp)),
        )
        CompareLegend("November", "October")
        SplitCard(split = { SplitBar(listOf(6f to MaterialTheme.finance.income, 4f to MaterialTheme.finance.expense)) }) {
            ListRow({ RoundIcon(AppIcons.Category, scheme.primary) }, "Food", null, { ShareLabel("60%", MaterialTheme.finance.income) })
            ListRow({ RoundIcon(AppIcons.Tag, scheme.primary) }, "Transport", null, { ShareLabel("40%", MaterialTheme.finance.expense) })
        }
        ShareBar({ 1f }, MaterialTheme.finance.income)
        ShareBar({ 0.35f }, MaterialTheme.finance.expense)
        ErrorNote("Enter an amount", MaterialTheme.typography.bodySmall, Modifier.fillMaxWidth())
        StickyBar { Text("Today · Dec 26", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant) }
        KeypadCard {
            listOf("7 8 9", "4 5 6").forEach { keys ->
                Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    keys.split(" ").forEach { Text(it, style = KeypadNumStyle, color = scheme.onSurface) }
                }
            }
        }
        Box(Modifier.height(480.dp)) { LockNotice("Finora is locked", "Use your fingerprint to open it.", "Unlock", onAction = {}) }
    }
}
