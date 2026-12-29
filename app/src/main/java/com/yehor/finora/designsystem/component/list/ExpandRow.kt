package com.yehor.finora.designsystem.component.list

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * A quiet grey row that opens a section in place: [icon], [title], [subtitle] and a chevron that turns. The section
 * itself is the caller's (`FinoraMotion.expandIn` / `collapseOut`). [outlined] gives a row that stands alone, not in a
 * card, its own hairline outline. A row that is no aside, but one of the things to set, isn't [quiet]: it reads like any
 * other row, with a [subtitleColor] once it was set.
 */
@Composable
fun ExpandRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    quiet: Boolean = true,
    /** Unspecified is `onSurfaceVariant`. */
    subtitleColor: Color = Color.Unspecified,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (rememberReduceMotion()) snap() else FinoraMotion.rotate(),
        label = "expandChevron",
    )
    val state = stringResource(
        if (expanded) R.string.account_list_archived_expanded else R.string.account_list_archived_collapsed,
    )
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val interaction = remember { MutableInteractionSource() }
    val outline = if (outlined) {
        Modifier.clip(FinoraShape.xl).border(hairline(MaterialTheme.finance.isDark), FinoraShape.xl)
    } else {
        Modifier
    }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .then(outline)
            .semantics(mergeDescendants = true) { stateDescription = state }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onToggle,
            )
            .heightIn(min = FinoraSize.row)
            .padding(horizontal = ListRowInset, vertical = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            if (quiet) Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = grey)
            else Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor.takeOrElse { grey })
        }
        Icon(
            AppIcons.Expand,
            contentDescription = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
            tint = grey,
            modifier = Modifier.rotate(rotation),
        )
    }
}
