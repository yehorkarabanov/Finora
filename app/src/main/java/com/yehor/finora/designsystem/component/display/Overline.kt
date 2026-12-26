package com.yehor.finora.designsystem.component.display

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.OverlineStyle

/**
 * Label on one line, in small capitals (with the app's locale) or, in a style without them, in ordinary letters. There it
 * has the colour of the text, unless it is [quiet]: the label of a figure that matters more than it. [heading] marks a
 * section title.
 */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier, heading: Boolean = false, quiet: Boolean = false) {
    val caps = LocalFinoraStyle.current.traits.capsTitles
    val scheme = MaterialTheme.colorScheme
    Text(
        if (caps) text.uppercase(LocalConfiguration.current.locales[0]) else text,
        style = OverlineStyle,
        color = if (caps || quiet) scheme.onSurfaceVariant else scheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (heading) modifier.semantics { heading() } else modifier,
    )
}
