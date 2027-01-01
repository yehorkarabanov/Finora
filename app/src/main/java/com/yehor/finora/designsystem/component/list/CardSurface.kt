package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressable
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.grainyBackground
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.nothing.foldedGlass
import com.yehor.finora.designsystem.theme.onAccent

/**
 * Clip, fill and outline of a card, for one that cannot be a [GroupedCard]: a slice of a list, a tile. A selected card has
 * a [ring] in place of the outline. A slice that is not a [whole] card has no edge of glass, which would run between the rows. [color] is for a card that says something with its fill; without it, the look's own.
 */
@Composable
fun Modifier.cardSurface(
    shape: Shape = GroupedCardShape,
    color: Color = Color.Unspecified,
    ring: BorderStroke? = null,
    whole: Boolean = true,
): Modifier = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> clip(shape)
        .background(color.takeOrElse { MaterialTheme.colorScheme.surfaceContainer }, shape)
        .border(ring ?: card.outline, shape)

    is CardLook.Glass -> {
        val glass = clip(shape).glassFill(card)
        val filled = if (color.isSpecified) glass.background(color) else glass
        if (ring != null) filled.border(ring, shape) else if (whole) filled.glassEdge(card, shape) else filled
    }
}

/** A whole card that is a button, and gives way under the finger as rows do. */
@Composable
fun Modifier.pressableCard(
    onClick: () -> Unit,
    shape: Shape = GroupedCardShape,
    color: Color = Color.Unspecified,
    scale: Float = PressScale.ROW,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier = pressable(
    onClick, scale = scale, surface = Modifier.cardSurface(shape, color), enabled = enabled,
    onClickLabel = onClickLabel, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick,
)

/** The fill of [card] where this is: the page seen through smoked glass, or on one opaque colour a plain light fill. Not cut to any shape. */
@Composable
internal fun Modifier.glassFill(card: CardLook.Glass): Modifier {
    val backdrop = LocalFinoraStyle.current.backdrop
    return if (LocalOnSheet.current || backdrop !is Backdrop.Folds) background(card.onSheet) else foldedGlass(backdrop.look, card.tint, card.lift)
}

/** The light on the rim of a card or a control that lies on the page; on one opaque colour there is none. */
@Composable
internal fun Modifier.glassEdge(card: CardLook.Glass, shape: Shape): Modifier =
    if (card.edge == null || LocalOnSheet.current) this else border(FinoraSize.hairline, card.edge, shape)

/** The account header: [tint] fades into the card under film grain. Glass has no wash: there the icon alone has the colour. */
@Composable
fun Modifier.tintedCardSurface(tint: Color, shape: Shape = GroupedCardShape): Modifier {
    val fade = Brush.verticalGradient(listOf(tint.copy(alpha = FinoraAlpha.GRADIENT), MaterialTheme.colorScheme.surfaceContainerLow))
    return when (val card = LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> clip(shape).grainyBackground(fade, shape).border(card.outline, shape)
        is CardLook.Glass -> cardSurface(shape)
    }
}

/** A row's own card inside a sheet: one step lighter than the sheet, so it needs no outline. Glass is the same on a sheet as on the page. */
@Composable
fun SheetCard(modifier: Modifier = Modifier, shape: Shape = GroupedCardShape, content: @Composable () -> Unit) {
    when (val card = LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> Surface(modifier, shape, MaterialTheme.colorScheme.surfaceContainerHigh, content = content)
        is CardLook.Glass -> Surface(modifier.cardSurface(shape), shape, Color.Transparent, MaterialTheme.colorScheme.onSurface) {
            CompositionLocalProvider(LocalOnSheet provides true, content = content)
        }
    }
}

/** A card in the accent colour: an invitation to do something. Its text and icons are `MaterialTheme.onAccent`. */
@Composable
fun AccentCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, GroupedCardShape, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.onAccent, content = content)
}
