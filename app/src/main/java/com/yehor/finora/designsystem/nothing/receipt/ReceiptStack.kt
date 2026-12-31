package com.yehor.finora.designsystem.nothing.receipt

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.layoutId as idOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.Receipt
import kotlin.math.roundToInt

/** How many papers are seen behind the first one. */
private const val MOST_BEHIND = 2

/** How many of [behind] slips, each [slip] px high, there is room for over a receipt of [front] px in [room] px. */
internal fun slipsThatFit(room: Int, front: Int, slip: Int, behind: Int): Int =
    if (slip <= 0) 0 else ((room - front) / slip).coerceIn(0, minOf(behind, MOST_BEHIND))

/** What lies in the stack: whether a paper was there before tells where it comes from and where it goes. Equal ones are no change. */
private data class Stacked<T>(val front: T, val keys: Set<Any>)

/** A slip in the layout; how far behind it is changes while it moves. */
private class SlipPlace(val depth: () -> Float)

/**
 * The first of [items] as a whole [receipt], and the next two as slips that look out behind it, narrower and darker; a tap on
 * one calls [onPick]. In less than [room] the slips are the first to go. A receipt whose item is gone from [items] leaves
 * to the side, one that is new in front comes from there, and any other comes down to its place. A screen reader hears [said] in one
 * go, and goes on to the next receipt.
 */
@Composable
internal fun <T : Any> ReceiptStack(
    items: List<T>,
    key: (T) -> Any,
    room: Dp,
    said: @Composable (T) -> String,
    pickLabel: String,
    onPick: (T) -> Unit,
    slip: @Composable RowScope.(T) -> Unit,
    modifier: Modifier = Modifier,
    receipt: @Composable (T) -> Unit,
) {
    val behind = items.drop(1).take(MOST_BEHIND)
    val slots by animateFloatAsState(behind.size.toFloat(), FinoraMotion.drill(), label = "slips")
    var opening by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { opening = false }
    Layout(
        content = {
            // The furthest is drawn and read first, as they stand.
            behind.indices.reversed().forEach { index ->
                val item = behind[index]
                key(key(item)) {
                    val depth = animateFloatAsState(index + 1f, FinoraMotion.drill(), label = "depth")
                    val solid = remember { Animatable(if (opening) 1f else 0f) }
                    LaunchedEffect(Unit) { solid.animateTo(1f, FinoraMotion.fade()) }
                    Slip(depth.value, pickLabel, { onPick(item) }, Modifier.layoutId(SlipPlace { depth.value }).graphicsLayer { alpha = solid.value }) { slip(item) }
                }
            }
            Front(Stacked(items.first(), items.mapTo(HashSet(), key)), key, said, opening, receipt)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val front = measurables.last().measure(Constraints(minWidth = width, maxWidth = width))
        val slips = measurables.dropLast(1).map { measurable ->
            val depth = (measurable.idOf as SlipPlace).depth()
            val inset = (FinoraSpacing.md.toPx() * depth).roundToInt()
            depth to measurable.measure(Constraints.fixedWidth((width - 2 * inset).coerceAtLeast(0)))
        }
        val height = slips.maxOfOrNull { it.second.height } ?: 0
        val fit = slipsThatFit(room.roundToPx(), front.height, height, MOST_BEHIND)
        val over = (minOf(slots, fit.toFloat()) * height).roundToInt()
        layout(width, over + front.height) {
            slips.forEach { (depth, slip) -> if (depth.roundToInt() <= fit) slip.place((width - slip.width) / 2, over - (depth * height).roundToInt()) }
            front.place(0, over)
        }
    }
}

@Composable
private fun <T : Any> Front(stack: Stacked<T>, key: (T) -> Any, said: @Composable (T) -> String, opening: Boolean, receipt: @Composable (T) -> Unit) {
    val reduce = rememberReduceMotion()
    AnimatedContent(
        targetState = stack,
        transitionSpec = { if (reduce) FinoraMotion.fadeThrough(reduceMotion = true) else change(key) },
        contentKey = { key(it.front) },
        label = "receipt",
    ) { shown ->
        val focus = remember { FocusRequester() }
        // Asked while it is composed: the page does not take the focus when it opens.
        val takesFocus = remember { !opening }
        LaunchedEffect(focus) { if (takesFocus) focus.requestFocus() }
        val spoken = said(shown.front)
        Box(Modifier.focusRequester(focus).focusable().clearAndSetSemantics { contentDescription = spoken }) { receipt(shown.front) }
    }
}

private fun <T : Any> AnimatedContentTransitionScope<Stacked<T>>.change(key: (T) -> Any): ContentTransform {
    val isBack = key(targetState.front) !in initialState.keys
    val isDecided = key(initialState.front) !in targetState.keys
    val enter = if (isBack) slideInHorizontally(FinoraMotion.drill()) { -it } else slideInVertically(FinoraMotion.drill()) { -it / SLIP_PART }
    val fadeOut = fadeOut(FinoraMotion.drill())
    val exit = if (isDecided) slideOutHorizontally(FinoraMotion.drill()) { -it } + fadeOut else fadeOut
    return (enter + fadeIn(FinoraMotion.drill()) togetherWith exit).apply { targetContentZIndex = if (isDecided) -1f else 1f } using
        SizeTransform(clip = false) { _, _ -> FinoraMotion.drill() }
}

/** About what part of a receipt a slip is high: the next one begins where its slip was. */
private const val SLIP_PART = 5

@Composable
private fun Slip(depth: Float, pickLabel: String, onPick: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val darker = depth * if (LocalFinoraStyle.current.isDark) Receipt.BEHIND_DARKER_DARK else Receipt.BEHIND_DARKER_LIGHT
    val interaction = remember { MutableInteractionSource() }
    ReceiptPaper(
        listOf {
            CompositionLocalProvider(LocalContentColor provides lerp(scheme.onSurface, Color.Black, darker)) {
                Row(
                    Modifier.heightIn(min = FinoraSize.touch),
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        },
        // The holes stay as they are: the paper only gets smaller under a finger.
        modifier.pressScale(interaction, PressScale.ROW)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = pickLabel, role = Role.Button, onClick = onPick),
        fill = lerp(scheme.surfaceContainerHigh, Color.Black, darker),
        inset = PaddingValues(horizontal = FinoraSpacing.lg),
    )
}
