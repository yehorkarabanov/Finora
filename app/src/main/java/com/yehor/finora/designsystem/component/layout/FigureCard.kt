package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/**
 * The main figure of a screen with its label and what follows it: in the middle of the page, or at the left of
 * its own card. [atStart] is for a page that has it at the left without a card too.
 */
@Composable
fun FigureCard(modifier: Modifier = Modifier, atStart: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (LocalFinoraStyle.current.traits.figureOnCard) {
        GroupedCard(modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg), content = content)
        }
    } else if (atStart) {
        Column(modifier.fillMaxWidth(), content = content)
    } else {
        Column(modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/**
 * The [FigureCard] of a page with a [chart] of the same figure. A look that has figures on cards draws the chart under the
 * figure; for any other the page has a [ChartApart] at a later place.
 */
@Composable
fun FigureAndChart(chart: (@Composable () -> Unit)?, modifier: Modifier = Modifier, figure: @Composable ColumnScope.() -> Unit) =
    FigureCard(modifier, atStart = true) {
        figure()
        if (chart != null && LocalFinoraStyle.current.traits.figureOnCard) Box(Modifier.padding(top = FinoraSpacing.lg)) { chart() }
    }

/** The place of a chart that a [FigureAndChart] has not drawn. */
@Composable
fun ChartApart(section: @Composable () -> Unit) {
    if (!LocalFinoraStyle.current.traits.figureOnCard) section()
}
