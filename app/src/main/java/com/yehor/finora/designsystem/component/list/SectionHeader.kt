package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.TextAction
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
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            TextAction(actionLabel, onAction, Modifier.offset(x = TextActionInnerPadding))
        } else {
            trailing?.invoke()
        }
    }
}

/** The horizontal padding inside a [TextAction]'s pill. */
private val TextActionInnerPadding = 16.dp
