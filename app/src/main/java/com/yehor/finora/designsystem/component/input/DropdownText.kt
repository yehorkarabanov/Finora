package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressable
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * What is chosen, with an arrow after it, on nothing of its own: it stands in a card or on a pill. A tap opens the choice, and
 * [onClickLabel] says which. A long [label] takes a second line. `PickerPill` is the one with a pill.
 */
@Composable
fun DropdownText(
    label: String,
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.End,
    arrow: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    gap: Dp = FinoraSpacing.xs,
    padding: PaddingValues = PaddingValues(horizontal = FinoraSpacing.sm),
) = Row(
    modifier
        .pressable(onClick, FinoraShape.xl, onClickLabel = onClickLabel)
        .heightIn(min = FinoraSize.touch)
        .padding(padding),
    Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    Text(
        label,
        Modifier.weight(1f, fill = false),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = textAlign,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Icon(AppIcons.Dropdown, contentDescription = null, Modifier.size(IconSize.Medium), tint = arrow)
}
