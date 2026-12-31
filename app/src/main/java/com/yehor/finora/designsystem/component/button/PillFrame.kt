package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/**
 * What every small pill is made of: a pill [height] tall in the middle of a 48dp target. [modifier] is for the target,
 * [surface] fills the pill. The pills themselves (`LabelPill`, `SmallPill`, `AmountPill`, `RemovableChip`) say only what is
 * their own; a new one begins here.
 */
@Composable
internal fun PillFrame(
    onClick: () -> Unit,
    surface: Modifier,
    modifier: Modifier = Modifier,
    height: Dp = FinoraSize.pill,
    padding: PaddingValues = PaddingValues(horizontal = FinoraSpacing.md),
    gap: Dp = 0.dp,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    /** The pill fills the width it is given, for buttons side by side. */
    wide: Boolean = false,
    /** A pill whose text is long enough by itself has no least width. */
    minWidth: Dp = FinoraSize.touch,
    content: @Composable RowScope.() -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    Box(modifier.pillTarget(touch, onClick, enabled, onClickLabel).widthIn(min = minWidth), contentAlignment = Alignment.Center) {
        Row(
            (if (wide) Modifier.fillMaxWidth() else Modifier).pillBody(touch, height, surface).padding(padding),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The part of a pill that is touched: 48dp tall, and nothing of it is drawn. */
internal fun Modifier.pillTarget(touch: MutableInteractionSource, onClick: () -> Unit, enabled: Boolean = true, onClickLabel: String? = null): Modifier =
    heightIn(min = FinoraSize.touch)
        .clickable(interactionSource = touch, indication = null, enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)

/** The part of a pill that is seen, filled by [surface]: press scale and ripple are here, not on the whole target. */
@Composable
internal fun Modifier.pillBody(touch: MutableInteractionSource, height: Dp, surface: Modifier): Modifier =
    drawnPart()
        .heightIn(min = height)
        .pressScale(touch)
        .clip(PillShape)
        .then(surface)
        .indication(touch, ripple())
