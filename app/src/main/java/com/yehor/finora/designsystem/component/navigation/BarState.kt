package com.yehor.finora.designsystem.component.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.nothing.bar.BarFold
import com.yehor.finora.designsystem.nothing.bar.rememberBarFold
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.CapsuleBar

/** What the tab bar is doing: folding, or held by a finger. The page and what stands on the bar follow it. */
@Stable
class BarState internal constructor(internal val fold: BarFold, internal val hold: BarHold) {
    val folded: Boolean get() = fold.folded

    /** Another screen came. */
    fun startOver() = fold.startOver()
}

@Composable
fun rememberBarState(): BarState {
    val fold = rememberBarFold()
    val hold = remember { BarHold() }
    val reduce = rememberReduceMotion()
    val held = hold.tab != null
    LaunchedEffect(hold, held, reduce) { hold.follow(held, reduce) }
    return remember(fold, hold) {
        fold.held = { hold.tab != null }
        BarState(fold, hold)
    }
}

/**
 * A page that the bar stands on. Under a capsule its list folds the bar, and it steps back while a tab is held. A pill has
 * nothing of this. A source of blur goes before it, so that the glass of the menu sees the page as it has stepped back.
 */
@Composable
fun Modifier.underBar(bar: BarState): Modifier {
    if (LocalFinoraStyle.current.bar !is BarLook.Capsule) return this
    return nestedScroll(bar.fold.connection)
        .graphicsLayer {
            val part = bar.hold.part
            alpha = 1f - (1f - CapsuleBar.HELD_PAGE) * part
            val blur = CapsuleBar.HeldBlur.toPx() * part
            renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Clamp) else null
        }
}

/**
 * Ends the page where a capsule ends, with the corners of the capsule, so that no content is seen between the bar and the edge of
 * the screen. Only while the bar is there. A pill has nothing of this: content goes on under it.
 */
@Composable
fun Modifier.endsAtBar(): Modifier {
    if (LocalFinoraStyle.current.bar !is BarLook.Capsule) return this
    val under = systemBar() + barGap()
    return drawWithCache {
        val side = FinoraSpacing.lg.toPx()
        val corner = CapsuleBar.Height.toPx() / 2
        val end = size.height - under.toPx()
        val seen = Path().apply {
            addRect(Rect(0f, 0f, size.width, end - corner))
            addRoundRect(RoundRect(side, end - corner * 2, size.width - side, end, CornerRadius(corner)))
        }
        onDrawWithContent { clipPath(seen) { this@onDrawWithContent.drawContent() } }
    }
}

/** Something that stands on the bar and leaves while a tab is held. */
fun Modifier.leavesHeldBar(bar: BarState): Modifier = graphicsLayer { alpha = 1f - bar.hold.part }

/**
 * For what has the whole screen: a held tab sees only the fingers on itself, so this tells the bar of one anywhere else,
 * and the menu closes.
 */
fun Modifier.watchesFingers(bar: BarState): Modifier = pointerInput(bar) {
    awaitPointerEventScope {
        while (true) bar.hold.crowded = awaitPointerEvent(PointerEventPass.Initial).changes.count { it.pressed } > 1
    }
}
