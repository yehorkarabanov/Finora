package com.yehor.finora.designsystem.component.display

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.yehor.finora.designsystem.gesture.rubberBand
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Time to read a line and decide. Android lengthens it for people who asked for more time. */
const val POPUP_MS = 8_000L

/** A flick down this fast closes the popup whatever the distance. */
private val FlingVelocity = 400.dp

/** How far the popup can be pulled up, where there is nothing to reach. */
private val PullLimit = 24.dp

/**
 * A small card over the screen that asks for nothing: no scrim, everything around it still works, and it goes away by
 * itself after [timeoutMs] (null: it stays), by a swipe down, or by whatever [content] offers. Looks like [FinoraSnackbar], but [content]
 * is a row with an icon and actions. The time stops while a finger holds it or the app is not in front, and starts
 * again for a new [contentKey].
 */
@Composable
fun FinoraPopup(
    visible: Boolean,
    contentKey: Any?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    timeoutMs: Long? = POPUP_MS,
    content: @Composable () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var held by remember { mutableStateOf(false) }
    val accessibility = LocalAccessibilityManager.current
    val timeout = timeoutMs?.let {
        accessibility?.calculateRecommendedTimeoutMillis(it, containsIcons = true, containsText = true, containsControls = true) ?: it
    }

    if (timeout != null && visible && !held && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
        LaunchedEffect(contentKey, timeout) {
            delay(timeout)
            currentOnDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduceMotion) fadeIn(FinoraMotion.reducedFade()) else slideInVertically(FinoraMotion.settle()) { it / 2 } + fadeIn(FinoraMotion.fade()),
        exit = if (reduceMotion) fadeOut(FinoraMotion.reducedFade()) else slideOutVertically(FinoraMotion.settle()) { it / 2 } + fadeOut(FinoraMotion.reducedFade()),
    ) {
        PopupCard(onHeld = { held = it }, onSwipedAway = { currentOnDismiss() }, content = content)
    }
}

@Composable
private fun PopupCard(onHeld: (Boolean) -> Unit, onSwipedAway: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val back = remember { Animatable(0f) }
    var travel by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    val pullLimit = with(density) { PullLimit.toPx() }
    val fling = with(density) { FlingVelocity.toPx() }
    PopupSurface(
        Modifier
            .offset { IntOffset(0, back.value.roundToInt()) }
            .padding(FinoraSpacing.md)
            .fillMaxWidth()
            .onSizeChanged { height = it.height }
            .draggable(
                state = rememberDraggableState { delta ->
                    travel += delta
                    scope.launch { back.snapTo(if (travel >= 0f) travel else rubberBand(travel, pullLimit)) }
                },
                orientation = Orientation.Vertical,
                // Caught on its way back, it goes on from where it is.
                onDragStarted = {
                    travel = back.value
                    onHeld(true)
                },
                onDragStopped = { velocity ->
                    onHeld(false)
                    if (travel > height / 3f || (velocity > fling && travel > 0f)) onSwipedAway() else back.animateTo(0f, FinoraMotion.settle(), velocity)
                },
            )
            .semantics { liveRegion = LiveRegionMode.Polite },
        content,
    )
}

/** The card of a popup, without what it does. The guide's drawn phone shows its popups with it. */
@Composable
internal fun PopupSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = FinoraShape.lg
    Surface(
        modifier = modifier.border(hairline(MaterialTheme.finance.isDark), shape),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = FinoraSpacing.sm,
        content = content,
    )
}
