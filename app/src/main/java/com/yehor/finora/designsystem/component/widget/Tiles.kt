package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * One thing to do, as a square of a [WidgetRow]: its icon in [tint], and at the bottom a [title] with a [note]. It says by
 * itself what it does, so it needs no title over it; a square whose [title] is what is chosen has a [label] that says of what. [mark] stands in the corner across from the icon.
 */
@Composable
fun ActionSquare(
    icon: ImageVector,
    title: String,
    note: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    label: String? = null,
    mark: @Composable () -> Unit = {},
) = ActionSquare({ RoundIcon(icon, tint) }, title, note, onClick, modifier, enabled, onClickLabel, label, mark)

/** The same with any [picture] in place of an icon. */
@Composable
fun ActionSquare(
    picture: @Composable () -> Unit,
    title: String,
    note: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    label: String? = null,
    mark: @Composable () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
            .pressScale(interaction)
            .cardSurface()
            .clickable(interaction, ripple(), enabled, onClickLabel, Role.Button, onClick)
            .padding(FinoraSpacing.lg),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            picture()
            mark()
        }
        TileText(title, note, Modifier.padding(top = FinoraSpacing.xl), label)
    }
}

/** The upper part of a card that is a switch: an icon in [tint] and the switch, and under them a [title] with a [note]. All of it switches. */
@Composable
fun SwitchTile(
    icon: ImageVector,
    title: String,
    note: String,
    tint: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(FinoraSpacing.lg)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        RoundIcon(icon, tint)
        Switch(checked = checked, onCheckedChange = null)
    }
    TileText(title, note, Modifier.padding(top = FinoraSpacing.lg))
}

@Composable
private fun TileText(title: String, note: String, modifier: Modifier, label: String? = null) = Column(modifier) {
    if (label != null) Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(title, style = if (label != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall)
    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
