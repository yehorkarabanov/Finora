package com.yehor.finora.designsystem.icon

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** Draws the icons that [MaterialSymbols] name. It answers with the same object each time, so an icon is not drawn anew. */
@Immutable
fun interface IconSet {
    fun vector(symbol: MaterialSymbol): ImageVector
}

/** The symbols as Google drew them. */
val MaterialSymbolSet = IconSet { it.vector }
