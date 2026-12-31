package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.nothing.dots.ShareRing
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.hasDots

/**
 * The [icon] of a row with work in it: a [RoundIcon] in [tint], or the icon in a ring of dots that says how much is done,
 * [done] of [all]. Silent: the row says the same in words.
 */
@Composable
fun ProgressIcon(done: Int, all: Int, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    if (!hasDots()) {
        RoundIcon(icon, tint, modifier)
        return
    }
    // The ring is a little larger than other icons; the title stays in line with the other rows.
    Box(modifier.size(FinoraSize.badge).wrapContentSize(Alignment.Center, unbounded = true)) {
        ShareRing(done, all) {
            Icon(icon, contentDescription = null, Modifier.size(IconSize.Medium), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}
