package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.yehor.finora.designsystem.component.layout.roundAtEdge
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.selection

/**
 * Fill and outline of a neutral control: a pill, a round button, a search field. A [chosen] one is in the colour of the
 * choice and has no outline. [color] is the fill of a look with plain cards; glass is the same for every control.
 * On a receipt a control is filled like the choice, or it would be paper on paper; one of several choices ([oneOf]) that is
 * not the chosen one stays plain there.
 * [fillShape] is for a control that cuts itself to [shape] already and must not be cut twice.
 */
@Composable
fun Modifier.controlSurface(
    shape: Shape = PillShape,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    chosen: Boolean = false,
    fillShape: Shape = shape,
    oneOf: Boolean = false,
): Modifier = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> if (chosen) {
        background(MaterialTheme.selection.soft, fillShape)
    } else {
        background(color, fillShape).border(card.outline, shape)
    }

    // Without glass under it: on light glass the grey of the choice comes out as the colour of the page.
    is CardLook.Glass -> if (chosen || (LocalOnReceipt.current && !oneOf)) clip(shape).background(MaterialTheme.selection.soft) else roundAtEdge().clip(shape).glassFill(card).glassEdge(card, shape)
}

/** Around a chosen tile, together with the colour of the choice. Glass has no borders: there the colour alone says it. */
@Composable
internal fun choiceRing(): BorderStroke? = when (LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> BorderStroke(FinoraSize.ring, MaterialTheme.colorScheme.primary)
    is CardLook.Glass -> null
}
