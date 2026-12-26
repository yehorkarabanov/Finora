package com.yehor.finora.designsystem.component.display

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.dots.DotFigure
import com.yehor.finora.designsystem.dots.figureParts
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.WordmarkStyle

/** The distance between the dots of the wordmark, in sp. */
private const val WORDMARK_PITCH = 2.5f

/** "FINORA" in capitals, or in dots where the figures are. A heading. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.app_name)
    val word = name.uppercase()
    val color = MaterialTheme.colorScheme.onSurface
    val parts = if (LocalFinoraStyle.current.figures == FigureLook.Dots) figureParts(word, symbol = null) else null
    if (parts != null) {
        DotFigure(parts, read = name, WORDMARK_PITCH, WORDMARK_PITCH, color, WordmarkStyle, modifier.semantics { heading() })
    } else {
        Text(word, style = WordmarkStyle, color = color, modifier = modifier.semantics { heading() })
    }
}
