package com.yehor.finora.designsystem.motion

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role

/**
 * A button of any content: it gives way under the finger by [scale] and has a ripple, cut to [shape] when there is one.
 * [surface] is what it is filled with, under the ripple. Rows take `PressScale.ROW`. A [role] of null is for a row that is
 * read as its content.
 */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    shape: Shape? = null,
    scale: Float = PressScale.BUTTON,
    surface: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val touch = remember { MutableInteractionSource() }
    val shown = pressScale(touch, scale).then(if (shape != null) Modifier.clip(shape) else Modifier).then(surface)
    val ripple = LocalIndication.current
    return if (onLongClick == null) {
        shown.clickable(touch, ripple, enabled, onClickLabel, role, onClick = onClick)
    } else {
        shown.combinedClickable(touch, ripple, enabled, onClickLabel, role, onLongClickLabel, onLongClick, onClick = onClick)
    }
}
