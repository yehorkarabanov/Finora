package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.hasDots
import com.yehor.finora.designsystem.theme.mark

/** The whole dot. */
private val MarkSize = 7.dp

/** A small red dot before a text that waits for the user. Silent, the text says it; there is none in a look without dots. */
@Composable
fun NewMark(modifier: Modifier = Modifier) {
    if (!hasDots()) return
    val color = MaterialTheme.mark
    Canvas(modifier.size(MarkSize)) { drawCircle(color) }
}
