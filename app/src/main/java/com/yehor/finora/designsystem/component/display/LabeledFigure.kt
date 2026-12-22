package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics

/** A figure centered under its small caps [label] ("SPENT" over an amount), read as one node by screen readers. */
@Composable
fun LabeledFigure(label: String, value: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Overline(label)
        value()
    }
}
