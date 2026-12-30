package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.dots.DotCloud
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.finance

/**
 * What a form is about: its [icon] on a full circle of its [color], in a cloud of dots. With [onClick] a small pencil on the
 * edge says that both can be changed; the caller names the button.
 */
@Composable
fun CloudEmblem(color: Color, icon: ImageVector, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) = CloudEmblem(color, modifier, onClick) {
    Icon(icon, contentDescription = null, Modifier.size(Dimens.Categories.FaceIcon), tint = it)
}

/** With a letter or a [sign] for the icon. It is a picture: it does not grow with the text and a screen reader passes it by. */
@Composable
fun CloudEmblem(color: Color, sign: String, modifier: Modifier = Modifier) = CloudEmblem(color, modifier, null) {
    val size = with(LocalDensity.current) { Dimens.Categories.FaceIcon.toSp() }
    Text(sign, Modifier.clearAndSetSemantics {}, it, style = MaterialTheme.typography.headlineLarge.copy(fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold))
}

@Composable
private fun CloudEmblem(color: Color, modifier: Modifier, onClick: (() -> Unit)?, content: @Composable (Color) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    DotCloud(color) {
        Box(
            modifier
                .size(Dimens.Categories.FaceSize)
                .pressScale(interaction)
                .then(if (onClick != null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier),
        ) {
            Box(Modifier.matchParentSize().background(color, CircleShape), Alignment.Center) {
                content(MaterialTheme.finance.inkOn(color))
            }
            if (onClick != null) {
                Box(Modifier.align(Alignment.BottomEnd).size(Dimens.Common.EditMark).background(scheme.onSurface, CircleShape), Alignment.Center) {
                    Icon(AppIcons.Edit, contentDescription = null, Modifier.size(IconSize.Small), tint = scheme.surface)
                }
            }
        }
    }
}
