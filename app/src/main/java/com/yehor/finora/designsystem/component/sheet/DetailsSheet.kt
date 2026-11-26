package com.yehor.finora.designsystem.component.sheet

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import kotlinx.coroutines.launch

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val DragDismissDistance = 80.dp
private const val DRAG_DISMISS_VELOCITY = 1200f
private const val SCRIM_ALPHA = 0.45f

/**
 * Bottom sheet with a drag handle, a [header] that is also a drag-to-dismiss zone, a scrolling [content] and a
 * pinned [footer]. Handle tap and dragging the header down (80dp or a 1200 px/s fling) ask [confirmDismiss]
 * first: true calls [onDismiss]; false keeps the sheet open and a drag springs back to place (reduce motion: snaps).
 * [handleLabel] is the accessibility label of the handle tap.
 */
@Composable
fun DetailsSheet(
    onDismiss: () -> Unit,
    handleLabel: String,
    maxHeight: Dp,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    confirmDismiss: () -> Boolean = { true },
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val reduceMotionDrag = rememberReduceMotion()
    val dismissDistance = with(density) { DragDismissDistance.toPx() }
    suspend fun springBack() {
        if (reduceMotionDrag) dragOffset.snapTo(0f) else dragOffset.animateTo(0f, FinoraMotion.settle())
    }
    val dragState = rememberDraggableState { delta ->
        scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
    }

    Surface(
        shape = SheetShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = hairline(MaterialTheme.finance.isDark),
        shadowElevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .graphicsLayer { translationY = dragOffset.value },
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = FinoraSpacing.screen),
        ) {
            // Handle + header: tap or drag down to dismiss.
            Column(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (dragOffset.value > dismissDistance || velocity > DRAG_DISMISS_VELOCITY) {
                                if (confirmDismiss()) {
                                    onDismiss()
                                } else {
                                    springBack()
                                }
                            } else {
                                springBack()
                            }
                        },
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clickable(role = Role.Button, onClickLabel = handleLabel, onClick = { if (confirmDismiss()) onDismiss() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50)),
                    )
                }
                header()
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(scroll)
                    .padding(top = 8.dp),
                content = content,
            )
            Column(Modifier.padding(top = 8.dp, bottom = 16.dp), content = footer)
        }
    }
}

/** Dimmed full-size layer behind a [DetailsSheet]; a tap calls [onClick]. Callers add their own top padding. */
@Composable
fun SheetScrim(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    )
}
