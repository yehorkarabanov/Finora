package com.yehor.finora.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Counts the fingers that came down on the page: whatever plays when one does is finished at once. */
class Touches {
    internal var count by mutableIntStateOf(0)
        private set

    internal fun onDown() {
        count++
    }
}

/** The touches of the page around, null where nothing ends with a touch. */
internal val LocalTouches: ProvidableCompositionLocal<Touches?> = staticCompositionLocalOf { null }

/** Goes to [target] on [spec], or right there when a finger comes down meanwhile. */
internal suspend fun Animatable<Float, AnimationVector1D>.playUntilTouch(target: Float, spec: FiniteAnimationSpec<Float>, touches: Touches?) {
    if (touches == null) {
        animateTo(target, spec)
        return
    }
    val before = touches.count
    coroutineScope {
        val play = launch { animateTo(target, spec) }
        val touch = launch {
            snapshotFlow { touches.count }.first { it != before }
            play.cancelAndJoin()
            snapTo(target)
        }
        play.join()
        if (!play.isCancelled) touch.cancel()
    }
}

/** Tells [onDown] of every finger that comes down here. Neither the content nor what lies under it loses the touch. */
internal fun Modifier.watchDowns(onDown: () -> Unit): Modifier = this then WatchDownsElement(onDown)

private data class WatchDownsElement(val onDown: () -> Unit) : ModifierNodeElement<WatchDownsNode>() {
    override fun create() = WatchDownsNode(onDown)

    override fun update(node: WatchDownsNode) {
        node.onDown = onDown
    }
}

private class WatchDownsNode(var onDown: () -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Initial && pointerEvent.changes.any { it.changedToDownIgnoreConsumed() }) onDown()
    }

    override fun onCancelPointerInput() = Unit

    override fun sharePointerInputWithSiblings() = true
}
