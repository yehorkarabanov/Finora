package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.grainyBackground
import com.yehor.finora.designsystem.theme.onAccent

/**
 * Clip, fill and outline of a card, for one that cannot be a [GroupedCard]: a slice of a list, a tile. A selected card has
 * a [ring] in place of the outline.
 */
@Composable
fun Modifier.cardSurface(
    shape: Shape = GroupedCardShape,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    ring: BorderStroke? = null,
): Modifier = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> clip(shape).background(color, shape).border(ring ?: card.outline, shape)
}

/** The account header: [tint] fades into the card under film grain. */
@Composable
fun Modifier.tintedCardSurface(tint: Color, shape: Shape = GroupedCardShape): Modifier {
    val fade = Brush.verticalGradient(listOf(tint.copy(alpha = FinoraAlpha.GRADIENT), MaterialTheme.colorScheme.surfaceContainerLow))
    return when (val card = LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> clip(shape).grainyBackground(fade, shape).border(card.outline, shape)
    }
}

/** A row's own card inside a sheet: one step lighter than the sheet, so it needs no outline. */
@Composable
fun SheetCard(modifier: Modifier = Modifier, shape: Shape = GroupedCardShape, content: @Composable () -> Unit) {
    when (LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> Surface(modifier, shape, MaterialTheme.colorScheme.surfaceContainerHigh, content = content)
    }
}

/** A card in the accent colour: an invitation to do something. Its text and icons are `MaterialTheme.onAccent`. */
@Composable
fun AccentCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, GroupedCardShape, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.onAccent, content = content)
}
