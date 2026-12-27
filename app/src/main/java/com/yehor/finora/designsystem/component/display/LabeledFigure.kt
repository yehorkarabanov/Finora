package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.layout.shrinkToFit

/**
 * A figure under its [label] ("SPENT" over an amount), centered unless [alignment] says otherwise, read as one
 * node by screen readers. Both
 * are scaled down when their column is too narrow, so an amount never loses its last digits.
 */
@Composable
fun LabeledFigure(
    label: String,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = alignment) {
        Overline(label, Modifier.shrinkToFit(), quiet = true)
        Box(Modifier.shrinkToFit()) { value() }
    }
}
