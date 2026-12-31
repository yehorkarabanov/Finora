package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.onAccent

/** A [ListRow] with a trailing switch; the whole row toggles [checked] (`Role.Switch`). An [icon] is lit while it is on. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    ListRow(
        icon = {
            if (icon != null) {
                RoundIcon(
                    icon,
                    if (checked) MaterialTheme.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    container = if (checked) MaterialTheme.colorScheme.primaryContainer else Color.Unspecified,
                )
            }
        },
        title = title,
        subtitle = subtitle,
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        modifier = modifier
            .pressScale(interaction, PressScale.ROW)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    )
}
