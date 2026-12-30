package com.yehor.finora.designsystem.nothing.bar

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens

/**
 * Whether the bar is folded. It folds after [slack] px down in one go, once a list is more than [start] px from its top, and
 * opens after as much up, or at the top.
 */
internal class BarFoldLogic(private val slack: Float, private val start: Float) {
    private var way = 0f

    /** A list came to [offset] px from its top by moving [delta] px, down being positive. */
    fun next(folded: Boolean, offset: Float, delta: Float): Boolean {
        way = if (way * delta < 0f) delta else way + delta
        return when {
            offset <= 0f -> false
            way >= slack && offset > start -> true
            way <= -slack -> false
            else -> folded
        }
    }

    fun forget() {
        way = 0f
    }
}

/**
 * Folds the bar while a list is scrolled. It watches [connection], so no screen has to tell about its list; a list too short
 * to scroll moves nothing, and never folds it.
 */
@Stable
class BarFold internal constructor(slack: Float, start: Float) {
    private val logic = BarFoldLogic(slack, start)
    private var offset = 0f
    private val motion = Animatable(0f)

    var folded by mutableStateOf(false)
        private set

    /** Open for good: a screen reader finds its way by the names. */
    internal var fixed = false
        set(value) {
            field = value
            if (value) unfold()
        }

    /** While a tab is held a list that is still moving does not fold the bar: the menu would narrow under the finger. */
    internal var held: () -> Boolean = { false }

    /** From open (0) to folded (1). Read it only while laying out or drawing: it changes on every frame. */
    internal val part: Float get() = motion.value

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // Scrolling on although nothing moves is how a list says that it is at its top.
            offset = if (available.y > 0f) 0f else (offset - consumed.y).coerceAtLeast(0f)
            if (!fixed && !held() && (consumed.y != 0f || offset == 0f)) folded = logic.next(folded, offset, -consumed.y)
            return Offset.Zero
        }
    }

    fun unfold() {
        logic.forget()
        folded = false
    }

    /** Another screen came: nothing is known about how far its list is. */
    internal fun startOver() {
        offset = 0f
        unfold()
    }

    internal suspend fun follow(folded: Boolean, reduceMotion: Boolean) {
        val target = if (folded) 1f else 0f
        if (reduceMotion) motion.snapTo(target) else motion.animateTo(target, FinoraMotion.barFold())
    }
}

@Composable
internal fun rememberBarFold(): BarFold {
    val density = LocalDensity.current
    val fold = remember(density) { with(density) { BarFold(Dimens.Navigation.FoldSlack.toPx(), Dimens.Navigation.FoldStart.toPx()) } }
    val reduce = rememberReduceMotion()
    LaunchedEffect(fold, fold.folded, reduce) { fold.follow(fold.folded, reduce) }
    val context = LocalContext.current
    DisposableEffect(fold, context) {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { fold.fixed = it }
        fold.fixed = manager?.isTouchExplorationEnabled == true
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return fold
}
