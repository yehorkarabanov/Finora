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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Diameter of the red mark before the text. */
private val MarkSize = 6.dp

/**
 * What is wrong, centred, right on the page: red text, or on a page of folds, where red is hard to read, text in its own
 * colour after a red mark.
 */
@Composable
fun ErrorNote(text: String, style: TextStyle, modifier: Modifier = Modifier, autoSize: TextAutoSize? = null) {
    val scheme = MaterialTheme.colorScheme
    when (LocalFinoraStyle.current.backdrop) {
        is Backdrop.Plain -> Text(text, modifier, scheme.error, style = style, textAlign = TextAlign.Center, autoSize = autoSize)
        is Backdrop.Folds -> Row(modifier, Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Spacer(Modifier.size(MarkSize).background(scheme.error, CircleShape))
            Text(text, Modifier.weight(1f, fill = false), scheme.onBackground, style = style, textAlign = TextAlign.Center, autoSize = autoSize)
        }
    }
}
