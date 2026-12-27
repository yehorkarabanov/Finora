package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What the tab bar is doing: folding. The page and what stands on the bar follow it. */
@Stable
class BarState internal constructor(internal val fold: BarFold) {
    val folded: Boolean get() = fold.folded

    /** Another screen came. */
    fun startOver() = fold.startOver()
}

@Composable
fun rememberBarState(): BarState {
    val fold = rememberBarFold()
    return remember(fold) { BarState(fold) }
}

/** A list begins to melt so far over the circles, and is gone [MeltBelow] under their upper edge. */
internal val MeltAbove = 12.dp

/** Where nothing of the list is left. */
private val MeltBelow = 10.dp

/**
 * A page that the bar stands on, on the backdrop of the shell. Under circles its list folds the bar and melts before it
 * reaches them. A pill has everything pass behind it, so nothing happens there.
 */
@Composable
fun Modifier.underBar(bar: BarState, shown: Boolean): Modifier {
    if (LocalFinoraStyle.current.bar !is BarLook.Circles) return this
    val under by rememberUpdatedState(shown)
    val top by rememberUpdatedState(MaterialTheme.barRoom.top + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    return nestedScroll(bar.fold.connection)
        .drawWithCache {
            val page = obtainGraphicsLayer()
            onDrawWithContent {
                if (!under) {
                    drawContent()
                    return@onDrawWithContent
                }
                val down = FoldedDrop.toPx() * bar.fold.part
                val circles = size.height - top.toPx() + down
                val from = circles - MeltAbove.toPx()
                val gone = circles + MeltBelow.toPx()
                page.record { this@onDrawWithContent.drawContent() }
                clipRect(bottom = from) { drawLayer(page) }
                drawIntoCanvas { canvas ->
                    // Only the strip needs a layer of its own.
                    canvas.saveLayer(Rect(0f, from, size.width, gone), Paint())
                    clipRect(top = from, bottom = gone) { drawLayer(page) }
                    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, gone), Offset(0f, from), Size(size.width, gone - from), blendMode = BlendMode.DstIn)
                    canvas.restore()
                }
            }
        }
}
