package com.yehor.finora.designsystem.component.receipt

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.SheetDragState
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion

private const val AMOUNT_SHRINK = 0.85f

/** How far the amount block rises while a sheet covers the keypad. */
private val AmountLift = 24.dp

/** The details of an operation over its keypad: where they are. */
@Stable
class DetailsState {
    val drag = SheetDragState()
}

@Composable
fun rememberDetailsState(): DetailsState = remember { DetailsState() }

/**
 * How far the details have come, from 0 to 1, for what is behind them ([behindDetails]); dragging them down takes it back in
 * step with the finger. Read it in a layer: it changes with every frame. Opening puts a dragged [state] back to its place.
 */
@Composable
fun rememberDetailsProgress(state: DetailsState, open: Boolean): () -> Float {
    LaunchedEffect(open) { if (open) state.drag.reset() }
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        // The same length and curve as the slide of the details each way, so that both move as one.
        animationSpec = when {
            rememberReduceMotion() -> snap()
            open -> FinoraMotion.editorEnter()
            else -> FinoraMotion.editorExit()
        },
        label = "detailsProgress",
    )
    return { progress * (1f - state.drag.dismissFraction) }
}

/**
 * The details over the keypad, with the scrim they need: a press on it, or dragging them down, asks [confirmClose] and calls
 * [onClose]. They come and go with the visibility this stands in, which needs no transition of its own. [topClearance] stays
 * free of the scrim; [header] and [sheetMaxHeight] are a sheet's.
 */
@Composable
fun AnimatedVisibilityScope.DetailsLayer(
    state: DetailsState,
    onClose: () -> Unit,
    closeLabel: String,
    topClearance: Dp,
    sheetMaxHeight: Dp,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    confirmClose: () -> Boolean = { true },
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    Box(Modifier.fillMaxSize()) {
        DetailsScrim(state, Modifier.padding(top = topClearance)) { if (confirmClose()) onClose() }
        DetailsSheet(
            onDismiss = onClose,
            confirmDismiss = confirmClose,
            drag = state.drag,
            handleLabel = closeLabel,
            maxHeight = sheetMaxHeight,
            scroll = scroll,
            header = header,
            footer = footer,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .animateEnterExit(
                    enter = if (reduceMotion) fadeIn(FinoraMotion.reducedFade()) else slideInVertically(FinoraMotion.editorEnter()) { it },
                    exit = if (reduceMotion) fadeOut(FinoraMotion.reducedFade()) else slideOutVertically(FinoraMotion.editorExit()) { it },
                ),
            content = content,
        )
    }
}

/** The part of the scrim behind the keypad's top bar, whose controls stay bright. */
@Composable
fun AnimatedVisibilityScope.DetailsBarScrim(state: DetailsState, height: Dp, onClick: () -> Unit) =
    DetailsScrim(state, Modifier.height(height), onClick)

@Composable
private fun AnimatedVisibilityScope.DetailsScrim(state: DetailsState, modifier: Modifier, onClick: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    SheetScrim(
        onClick = onClick,
        drag = state.drag,
        modifier = modifier.animateEnterExit(
            enter = fadeIn(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.scrimIn()),
            exit = fadeOut(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.fade()),
        ),
    )
}

/** What of the keypad screen is behind the details. */
enum class BehindDetails { AMOUNT, KEYS }

/** What the keypad screen does as the details come ([progress] from 0 to 1): the amount gets smaller and stays in sight over a sheet. */
@Composable
fun Modifier.behindDetails(part: BehindDetails, progress: () -> Float): Modifier = when (part) {
    BehindDetails.KEYS -> this
    BehindDetails.AMOUNT -> graphicsLayer {
        val come = progress()
        val scale = 1f - (1f - AMOUNT_SHRINK) * come
        scaleX = scale
        scaleY = scale
        translationY = -AmountLift.toPx() * come
        transformOrigin = TransformOrigin(0.5f, 0f)
    }
}
