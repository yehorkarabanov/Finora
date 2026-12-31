package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp

/** How the main button and the add button stand out. */
sealed interface Emphasis {
    /** A coloured glow under the button. */
    data object Glow : Emphasis

    /** The fill alone. */
    data object None : Emphasis
}

/** The glow under the main button and the add button. [color] is the palette's glow unless the button is destructive. */
@Composable
fun Modifier.emphasis(elevation: Dp, shape: Shape, color: Color = Color.Unspecified): Modifier {
    val style = LocalFinoraStyle.current
    return when (style.emphasis) {
        Emphasis.Glow -> shadow(elevation, shape, spotColor = color.takeOrElse { style.palette.glow })
        Emphasis.None -> this
    }
}
