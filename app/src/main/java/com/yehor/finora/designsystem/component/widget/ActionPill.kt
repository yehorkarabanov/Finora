package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.nothing.Squares
import com.yehor.finora.designsystem.theme.onAccent

/**
 * What to do on a page that has nothing yet: an [icon] and a [label], one line, on a pill as wide as the page. The [primary]
 * one is filled, another way to begin is of the card's glass.
 */
@Composable
fun ActionPill(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) =
    ActionPill({ RoundIcon(icon, pillContent(primary)) }, label, onClick, modifier, primary)

/** The same with any [picture] of 36dp in place of an icon. */
@Composable
fun ActionPill(picture: @Composable () -> Unit, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) =
    PillFrame(onClick, modifier, primary, FinoraSpacing.md) {
        picture()
        Text(label, style = MaterialTheme.typography.titleMedium, color = pillContent(primary))
    }

/** Where to go, as half of a [WidgetRow]: a bare [icon] and one or two words on a pill of the card's glass. */
@Composable
fun HalfPill(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    PillFrame(onClick, modifier, primary = false, FinoraSpacing.sm) {
        Icon(icon, contentDescription = null, Modifier.size(IconSize.Medium), tint = pillContent(primary = false))
        Text(label, style = MaterialTheme.typography.labelLarge, color = pillContent(primary = false))
    }

@Composable
private fun pillContent(primary: Boolean): Color = if (primary) MaterialTheme.onAccent else MaterialTheme.colorScheme.onSurface

@Composable
private fun PillFrame(onClick: () -> Unit, modifier: Modifier, primary: Boolean, gap: Dp, content: @Composable RowScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(touch, PressScale.ROW)
            .cardSurface(PillShape, if (primary) MaterialTheme.colorScheme.primaryContainer else Color.Unspecified)
            .clickable(touch, ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = Squares.ActionPill)
            // A third of the height, as on every pill.
            .padding(horizontal = FinoraSpacing.xxl, vertical = FinoraSpacing.lg),
        Arrangement.spacedBy(gap),
        Alignment.CenterVertically,
        content,
    )
}
