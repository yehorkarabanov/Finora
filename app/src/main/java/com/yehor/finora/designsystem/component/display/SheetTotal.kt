package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.hasDots

/** The two places in a sheet or on a page where its total may stand. */
enum class TotalPlace { Top, Bottom }

/**
 * What the list of a sheet comes to. A sheet has one at the [place] over the list and one under it, and the look draws one of
 * them: the figure of the sheet at its top, or a last line. The place that is not drawn under the list keeps the air to what follows.
 */
@Composable
fun SheetTotal(label: String, amount: String, place: TotalPlace, modifier: Modifier = Modifier) {
    FigureOrRow(place, figure = { TopTotal(label, amount, modifier) }) { TotalRow(label, amount, modifier) }
    if (place == TotalPlace.Bottom && hasDots()) Spacer(Modifier.height(FinoraSpacing.sm))
}

/**
 * The same choice for anything that says what a page or a list comes to: [figure] at its top in a look that has a figure on
 * every page, or [row] where it otherwise stands.
 */
@Composable
fun FigureOrRow(place: TotalPlace, figure: @Composable () -> Unit, row: @Composable () -> Unit) {
    if (hasDots()) {
        if (place == TotalPlace.Top) figure()
    } else if (place == TotalPlace.Bottom) {
        row()
    }
}

@Composable
private fun TopTotal(label: String, amount: String, modifier: Modifier) {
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

/**
 * The last line of a card that reads as a sum: what it comes to. Only a look that has figures on cards shows it, where the
 * card is a page of a ledger; in any other the figure of the page says it.
 */
@Composable
fun LedgerTotal(label: String, amount: String, color: Color = Color.Unspecified) {
    if (!LocalFinoraStyle.current.traits.figureOnCard) return
    FinoraDivider()
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = ListRowInset, vertical = FinoraSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        AmountText(amount, AmountStyle, color.takeOrElse { MaterialTheme.colorScheme.onSurface }, animate = false)
    }
}
