package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.button.PillFrame
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.selection

/**
 * An amount that a tap opens for editing: a 36dp pill in a 48dp target. While it is the one being edited ([selected]) it
 * has a `primary` ring and a soft fill. [onClickLabel] says what the tap does.
 */
@Composable
fun AmountPill(
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    PillFrame(
        onClick,
        Modifier
            .background(if (selected) MaterialTheme.selection.soft else scheme.surfaceContainerHighest)
            .border(if (selected) BorderStroke(FinoraSize.ring, scheme.primary) else hairline(), PillShape),
        modifier.semantics { this.selected = selected },
        height = FinoraSize.buttonSm,
        padding = PaddingValues(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.xs),
        onClickLabel = onClickLabel,
    ) {
        AmountText(amount, AmountSmallStyle, scheme.onSurface, animate = false)
    }
}
