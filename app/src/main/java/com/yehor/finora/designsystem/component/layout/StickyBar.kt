package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** The pill of a header in a look of glass cards. */
private val StickyPillHeight = 34.dp

/**
 * The header of a group that stays at the top of a list while its rows (`ListSlice`) pass under it: the page itself, or a
 * glass pill as wide as the cards. Put the list in a [BlurScope].
 */
@Composable
fun StickyBar(content: @Composable RowScope.() -> Unit) {
    val bar = when (LocalFinoraStyle.current.card) {
        is CardLook.Outlined -> Modifier
            .fillMaxWidth()
            .pageBackground()
            .padding(start = FinoraSpacing.xxl, end = FinoraSpacing.xxl, top = FinoraSpacing.lg, bottom = FinoraSpacing.sm)

        is CardLook.Glass -> Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.sm)
            .barSurface()
            .heightIn(min = StickyPillHeight)
            .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs)
    }
    Row(bar, verticalAlignment = Alignment.CenterVertically, content = content)
}
