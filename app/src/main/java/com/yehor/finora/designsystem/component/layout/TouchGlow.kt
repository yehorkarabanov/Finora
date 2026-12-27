package com.yehor.finora.designsystem.component.layout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.Touches
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.motion.watchDowns
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.LocalTouchGlow
import com.yehor.finora.designsystem.theme.TouchGlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Around a page and what lies on it: a soft light follows the finger under the cards and goes out slowly. It only watches
 * the touches, so every control inside works as without it. No light while not [enabled]. Dots that are lighting up inside are
 * all lit once a finger comes down ([LocalTouches]). Nothing at all in a look with a plain backdrop or with reduced motion.
 */
@Composable
fun TouchGlowArea(enabled: Boolean, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val light = remember { FollowingLight(scope) }
    val shines = LocalFinoraStyle.current.backdrop is Backdrop.Folds && !rememberReduceMotion()
    val touches = remember { Touches() }
    val follows by rememberUpdatedState(enabled)
    // Another screen opened under the finger: its lift will not be seen.
    LaunchedEffect(enabled) { if (!enabled) light.goOut() }
    Box(
        if (shines) Modifier.onGloballyPositioned { light.origin = it.positionInWindow() }.watchDowns(touches::onDown).watchTouches(light) { follows } else Modifier,
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalTouchGlow provides light.takeIf { shines }, LocalTouches provides touches.takeIf { shines }, content = content)
    }
}

private fun Modifier.watchTouches(light: FollowingLight, follows: () -> Boolean): Modifier = pointerInput(light) {
    awaitPointerEventScope {
        var following = false
        while (true) {
            // Seen on the way down to the controls, and never consumed.
            val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed && follows() }
            when {
                finger == null -> if (following) light.goOut()
                following -> light.follow(finger.position)
                else -> light.comeOn(finger.position)
            }
            following = finger != null
        }
    }
}

/** The light: springs after the finger, and fades once the finger is gone. */
internal class FollowingLight(private val scope: CoroutineScope) : TouchGlow {
    /** Where the area begins in the window. */
    var origin = Offset.Zero

    private val place = Animatable(Offset.Zero, Offset.VectorConverter)
    private val power = Animatable(0f)

    /** Asked to shine, even if its first frame has yet to come. */
    private var on = false

    override val at: Offset get() = place.value
    override val strength: Float get() = power.value

    fun comeOn(finger: Offset) {
        on = true
        scope.launch {
            // A light still on its way out glides over; a dark one starts under the finger.
            if (power.value == 0f) place.snapTo(origin + finger) else place.animateTo(origin + finger, FinoraMotion.settle())
        }
        scope.launch { power.animateTo(1f, FinoraMotion.fade()) }
    }

    fun follow(finger: Offset) {
        scope.launch { place.animateTo(origin + finger, FinoraMotion.settle()) }
    }

    fun goOut() {
        if (!on) return
        on = false
        scope.launch { power.animateTo(0f, FinoraMotion.glowOut()) }
    }
}
