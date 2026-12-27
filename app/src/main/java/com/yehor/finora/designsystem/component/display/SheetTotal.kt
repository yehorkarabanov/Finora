package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.dots.hasDots
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** The two places in a sheet where its total may stand. */
enum class TotalPlace { Top, Bottom }

/**
 * What the list of a sheet comes to. A sheet has one at the [place] over the list and one under it, and the look draws one of
 * them: the figure of the sheet at its top, or a last line.
 */
@Composable
fun SheetTotal(label: String, amount: String, place: TotalPlace, modifier: Modifier = Modifier) {
    if (place != (if (hasDots()) TotalPlace.Top else TotalPlace.Bottom)) return
    if (place == TotalPlace.Bottom) {
        TotalRow(label, amount, modifier)
        return
    }
    Column(modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs).semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainFigure(amount, FigureSize.Hero, MaterialTheme.typography.headlineMedium, MaterialTheme.colorScheme.onSurface, Modifier.figureAir())
    }
}

/** The last line of a list in a sheet: a [label] and an [amount]. */
@Composable
fun TotalRow(label: String, amount: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.md, bottom = FinoraSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(amount, AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}
