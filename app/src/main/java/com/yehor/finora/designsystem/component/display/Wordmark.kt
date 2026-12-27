package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.dots.DotFigure
import com.yehor.finora.designsystem.dots.figureParts
import com.yehor.finora.designsystem.dots.hasDots
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.WordmarkStyle

/** The distance between the dots of the wordmark, in sp. */
private const val WORDMARK_PITCH = 2.5f

/** The same on a receipt, where it is print and smaller. */
private const val PRINTED_PITCH = 2.1f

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

/** The name at the top of a receipt, weaker than on a page. */
@Composable
internal fun PrintedWordmark(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.app_name)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    figureParts(name.uppercase(), symbol = null)?.let { DotFigure(it, read = name, PRINTED_PITCH, PRINTED_PITCH, color, WordmarkStyle, modifier) }
}

/** The red dot after the name stands this far from it. */
private val AfterName = 7.dp

/** The name with a red dot after it, over the first words the app says. Silent, and only in a look with dots. */
@Composable
fun MarkedWordmark(modifier: Modifier = Modifier) {
    if (!hasDots()) return
    Row(
        modifier.clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(AfterName),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark()
        NewMark()
    }
}
