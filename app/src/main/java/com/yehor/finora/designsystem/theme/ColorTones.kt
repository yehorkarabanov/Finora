package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** How a style draws a stored category or account colour. The stored value never changes. */
@Immutable
fun interface ColorTones {
    fun of(argb: Long): Color
}

/** The colour itself. */
internal val StoredTones = ColorTones { Color(it) }
