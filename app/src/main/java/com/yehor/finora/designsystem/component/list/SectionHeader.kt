package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.button.TextActionInnerPadding
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.OverlineStyle
import com.yehor.finora.designsystem.theme.lineHeight

/**
 * Small caps-style group header with an optional trailing slot (e.g. a day total), or a [HeaderAction]
 * ([actionLabel] + [onAction], such as "See all", with an optional [actionIcon] and a longer [onActionLabel] for
 * accessibility services). The gaps around the title are the same with and without the link.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    onActionLabel: String? = null,
) {
    // Over the bare rows of a sheet only what is chosen has the colour of the text.
    TitleRow(
        title = { Overline(title, it, quiet = LocalBareRows.current) },
        modifier = modifier.padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.sm),
    ) {
        if (actionLabel != null && onAction != null) {
            HeaderAction(actionLabel, onAction, actionIcon, onActionLabel)
        } else {
            trailing?.let { Box(Modifier.countTargetAs(lineHeight(OverlineStyle))) { it() } }
        }
    }
}

/** A titled part of a screen: a [SectionHeader] with its [content] 8dp under it, and as much between the things in it. */
@Composable
fun TitledSection(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier) {
        // The title has its gap already.
        SectionHeader(title, Modifier.semantics { heading() }, actionLabel = actionLabel, onAction = onAction)
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), content = content)
    }
}

/**
 * A title with [end] at the right edge. When a word of the title would not fit beside [end] (a large font scale),
 * [end] moves to its own line instead of breaking the word. [title] must apply the modifier it gets.
 * The row lies over what follows it, so the part of a [HeaderAction]'s target that reaches there takes the tap.
 */
@Composable
fun TitleRow(title: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier.zIndex(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        title(Modifier.weight(1f))
        end()
    }
}

/**
 * The link at the end of a [TitleRow]: a [TextAction] that takes no more room than its text. Its text ends at the row's
 * edge, and its 48dp target reaches into the gaps above and below, so a title is as far from its card as one without a link.
 */
@Composable
internal fun HeaderAction(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    onClickLabel: String? = null,
    /** For one that stands where the title would. */
    atStart: Boolean = false,
) {
    val titleLine = lineHeight(OverlineStyle)
    TextAction(
        label,
        onClick,
        Modifier
            .offset(x = if (atStart) -TextActionInnerPadding else TextActionInnerPadding)
            .layout { measurable, constraints ->
                val target = measurable.measure(constraints)
                // The lowest title's line, and what a label of several lines adds to it.
                val height = titleLine.roundToPx() + target[LastBaseline] - target[FirstBaseline]
                layout(target.width, height) { target.place(0, (height - target.height) / 2) }
            },
        icon = icon,
        onClickLabel = onClickLabel,
    )
}
