package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartPick
import com.yehor.finora.designsystem.chart.PickPartsLine
import com.yehor.finora.designsystem.chart.ShadedPart
import com.yehor.finora.designsystem.chart.partDot
import com.yehor.finora.designsystem.chart.shades
import com.yehor.finora.designsystem.component.display.color
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.list.PartIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.dots.DotArch
import com.yehor.finora.designsystem.nothing.dots.DotArrow
import com.yehor.finora.designsystem.nothing.dots.DotBalance
import com.yehor.finora.designsystem.nothing.dots.DotCloud
import com.yehor.finora.designsystem.nothing.dots.DotLine
import com.yehor.finora.designsystem.nothing.dots.Salute
import com.yehor.finora.designsystem.nothing.dots.ShareRing
import com.yehor.finora.designsystem.theme.finance

/** The small drawings of dots. */
@Composable
internal fun DotsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dots", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        FigureCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DotLine(listOf(LinePart("me", 1.0, scheme.onSurface), LinePart("Anna", 1.0, finance.income), LinePart("Denys", 1.0, finance.expense)))
                DotLine(listOf(LinePart("card", 998.0, finance.income), LinePart("cash", 1.0, finance.expense), LinePart("jar", 1.0, scheme.onSurface)))
                PickedPart(null)
                PickedPart("b")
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
        Salute(Modifier.align(Alignment.CenterHorizontally))
        DotCloud(finance.expense, Modifier.align(Alignment.CenterHorizontally)) {
            Box(Modifier.size(74.dp).background(finance.expense, CircleShape))
        }
        DotArch(Modifier.align(Alignment.CenterHorizontally).size(234.dp, 176.dp))
    }
}

/** The shares of one colour with their rows, [picked] or none. */
@Composable
private fun PickedPart(picked: Any?) {
    val scheme = MaterialTheme.colorScheme
    val expense = MaterialTheme.finance.expense
    val pick = remember { PartPick(picked) }
    val weights = listOf("a" to 29.0, "b" to 16.0)
    val parts = shades(weights.map { expense }, scheme.onSurface).mapIndexed { at, shade -> ShadedPart(weights[at].first, weights[at].second, expense, shade) } +
        ShadedPart("c", 2.0, scheme.outline, scheme.outline, ring = true)
    PickPartsLine(parts, pick)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.bodySmall
        parts.forEach { part ->
            PartIcon(AppIcons.Event, part, pick, "Show ${part.key}")
            Text("${part.key}", Modifier.partDot(part, pick, style), style = style, color = scheme.onSurfaceVariant)
        }
    }
}
