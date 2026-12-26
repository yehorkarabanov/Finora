package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** The parts of a whole and the rows that name them: [split] over a card of [rows], or on the same card. Without a [split], the rows alone. */
@Composable
fun SplitCard(modifier: Modifier = Modifier, split: (@Composable () -> Unit)?, rows: @Composable ColumnScope.() -> Unit) {
    val together = split != null && LocalFinoraStyle.current.traits.figureOnCard
    Column(modifier.fillMaxWidth()) {
        if (split != null && !together) split()
        GroupedCard(Modifier.fillMaxWidth().padding(top = if (together) 0.dp else FinoraSpacing.md)) {
            if (split != null && together) {
                Column(Modifier.fillMaxWidth().padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, top = FinoraSpacing.lg, bottom = FinoraSpacing.xs)) { split() }
            }
            rows()
        }
    }
}
