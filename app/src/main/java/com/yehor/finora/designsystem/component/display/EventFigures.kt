package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.yehor.finora.designsystem.chart.ProgressLine
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** A [label] with an amount per currency: they are never added together. */
@Immutable
data class LabeledAmounts(val label: String, val amounts: List<String>)

/**
 * What several people spent together and how far it is divided, on the card it belongs to: [total], what of it is the user's
 * ([share], when anything is), [done] of [all] and the same in words, [progress]. Two figures side by side over a bar, or, where a
 * main figure has a card of its own, the total alone and the rest in the line under it. A [progress] of a few words can stand there
 * [beside] the label of the total instead.
 */
@Composable
fun EventFigures(total: LabeledAmounts, share: LabeledAmounts?, done: Int, all: Int, progress: String, modifier: Modifier = Modifier, beside: Boolean = false) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        if (LocalFinoraStyle.current.traits.figureOnCard) {
            OneFigure(total, progress.takeIf { beside })
            ProgressLine(done, all)
            if (!beside || share != null) ProgressText(progress.takeIf { !beside }, share)
        } else {
            if (share == null) {
                SideFigure(total)
            } else {
                EqualColumns(FinoraSpacing.lg, Modifier.fillMaxWidth()) {
                    SideFigure(total)
                    SideFigure(share)
                }
            }
            ProgressLine(done, all)
            Text(progress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SideFigure(figure: LabeledAmounts) = LabeledFigure(
    figure.label,
    value = {
        Column {
            figure.amounts.forEach { AmountText(it, MaterialTheme.typography.headlineMedium, MaterialTheme.colorScheme.onSurface, Modifier.shrinkToFit()) }
        }
    },
    alignment = Alignment.Start,
)

/** The first currency is the figure of the screen, the others stand under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OneFigure(figure: LabeledAmounts, aside: String?) {
    val color = MaterialTheme.colorScheme.onSurface
    Column {
        if (aside == null) {
            Overline(figure.label)
        } else {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Overline(figure.label, quiet = true)
                Overline(aside, quiet = true)
            }
        }
        figure.amounts.forEachIndexed { i, amount ->
            if (i == 0) {
                MainFigure(amount, FigureSize.Hero, MaterialTheme.typography.headlineMedium, color, Modifier.figureAir(), motion = FigureMotion.Value)
            } else {
                AmountText(amount, MaterialTheme.typography.titleLarge, color, Modifier.shrinkToFit(), animate = false)
            }
        }
    }
}

/** Both at the two ends of a line, or one under the other. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressText(progress: String?, share: LabeledAmounts?) {
    val style = MaterialTheme.typography.bodySmall
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        // A gap that stays when the two only just fit.
        if (progress != null) Text("$progress  ", style = style, color = quiet)
        if (share != null) {
            Text(
                buildAnnotatedString {
                    append(share.label)
                    append(" ")
                    withStyle(SpanStyle(MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)) { append(share.amounts.joinToString(" + ")) }
                },
                style = style,
                color = quiet,
            )
        }
    }
}
