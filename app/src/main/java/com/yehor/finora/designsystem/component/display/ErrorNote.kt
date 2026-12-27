package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Diameter of the red mark before the text. */
private val MarkSize = 6.dp

/** Of small words about something wrong right on the page: red, or on a page of folds, where red is hard to read, that of text. */
@Composable
fun errorOnPage(): Color = when (LocalFinoraStyle.current.backdrop) {
    is Backdrop.Plain -> MaterialTheme.colorScheme.error
    is Backdrop.Folds -> MaterialTheme.colorScheme.onBackground
}

/** What is wrong, right on the page, [centred] or from the start: in the colour of [errorOnPage], after a red mark if that is not red. */
@Composable
fun ErrorNote(text: String, style: TextStyle, modifier: Modifier = Modifier, autoSize: TextAutoSize? = null, centred: Boolean = true) {
    val color = errorOnPage()
    val align = if (centred) TextAlign.Center else null
    when (LocalFinoraStyle.current.backdrop) {
        is Backdrop.Plain -> Text(text, modifier, color, style = style, textAlign = align, autoSize = autoSize)
        is Backdrop.Folds -> Row(
            modifier,
            Arrangement.spacedBy(FinoraSpacing.sm, if (centred) Alignment.CenterHorizontally else Alignment.Start),
            Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(MarkSize).background(MaterialTheme.colorScheme.error, CircleShape))
            Text(text, Modifier.weight(1f, fill = false), color, style = style, textAlign = align, autoSize = autoSize)
        }
    }
}
