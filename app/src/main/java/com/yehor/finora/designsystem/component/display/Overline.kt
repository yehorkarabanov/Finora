package com.yehor.finora.designsystem.component.display

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.theme.OverlineStyle

/** Small caps label on one line: [text] is uppercased with the app's locale. [heading] marks a section title. */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier, heading: Boolean = false) {
    Text(
        text.uppercase(LocalConfiguration.current.locales[0]),
        style = OverlineStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (heading) modifier.semantics { heading() } else modifier,
    )
}
