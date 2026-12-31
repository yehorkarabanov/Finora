package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.mark

/** A small red dot that stands alone or after a word; before a text it is `Modifier.newMark`. Silent, the text says it; there is none in a look without dots. */
@Composable
fun NewMark(modifier: Modifier = Modifier) {
    if (!hasDots()) return
    val color = MaterialTheme.mark
    Canvas(modifier.size(FinoraSize.dot)) { drawCircle(color) }
}
