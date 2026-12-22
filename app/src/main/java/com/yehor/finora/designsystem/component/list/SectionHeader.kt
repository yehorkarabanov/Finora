package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * Small caps-style group header with an optional trailing slot (e.g. a day total), or a link action
 * ([actionLabel] + [onAction], such as "See all"). The link is a [TextAction] shifted right by its own
 * inner padding, so its text ends as far from the card edge as the title starts.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    TitleRow(
        title = { Overline(title, it) },
        modifier = modifier.padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.sm),
    ) {
        if (actionLabel != null && onAction != null) {
            TextAction(actionLabel, onAction, Modifier.offset(x = TextActionInnerPadding))
        } else {
            trailing?.invoke()
        }
    }
}

/**
 * A title with [end] at the right edge. When a word of the title would not fit beside [end] (a large font scale),
 * [end] moves to its own line instead of breaking the word. [title] must apply the modifier it gets.
 */
@Composable
fun TitleRow(title: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        title(Modifier.weight(1f))
        end()
    }
}

/** The horizontal padding inside a [TextAction]'s pill; a row that ends with one shifts it by this, so its text meets the edge. */
internal val TextActionInnerPadding = FinoraSpacing.lg
