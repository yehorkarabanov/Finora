package com.yehor.finora.designsystem.component.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.emphasis
import com.yehor.finora.designsystem.theme.onAccent
import kotlinx.coroutines.delay

data class SpeedDialItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

private const val STAGGER_MS = 50L

/** The FAB sits this far above the system nav inset: the nav bar (16dp margin + 56dp) and a 12dp gap. */
const val AddFabBottomOffsetDp = 84

/** Minimum height of the FAB pill. */
const val AddFabHeightDp = 52

/**
 * Floating add button above the nav bar. Fills its parent so the scrim can dim the whole screen;
 * place it as the last child of the shell Box (it never consumes touches while collapsed).
 * [speedDial] is listed top to bottom; the last item sits nearest the button and appears first.
 * [onLongClick] (labelled [longClickLabel] for accessibility) fires on a long press while closed; null or open acts as a tap.
 */
@Composable
fun AddFab(
    mode: FabMode,
    expanded: Boolean,
    onToggle: () -> Unit,
    label: String,
    speedDial: List<SpeedDialItem>?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    /** The bar under the button: it goes down with a bar that folds, and leaves while a tab is held. */
    bar: BarState? = null,
) {
    val room = MaterialTheme.barRoom
    val reduce = rememberReduceMotion()
    val haptics = LocalHapticFeedback.current
    val hasDial = !speedDial.isNullOrEmpty()
    val open = expanded && hasDial

    LaunchedEffect(open) { if (open) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    BackHandler(enabled = open, onBack = onToggle)

    Box(modifier.fillMaxSize()) {
        val scrim = animateFloatAsState(
            if (open) 1f else 0f,
            animationSpec = if (reduce) snap() else FinoraMotion.settle(),
            label = "fabScrim",
        )
        // Composition only sees the shown/gone flip; the fade itself is read in the layer.
        val scrimShown by remember { derivedStateOf { scrim.value > 0f } }
        if (scrimShown) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrim.value }
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = FinoraAlpha.SCRIM))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggle
                    ),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = FinoraSpacing.xl, bottom = room.buttonBottom)
                .followsBar(bar),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            speedDial?.forEachIndexed { index, item ->
                DialRow(item, visible = open, delayMs = (speedDial.lastIndex - index) * STAGGER_MS, reduce = reduce) {
                    item.onClick()
                }
            }
            Fab(
                mode = if (open) FabMode.COLLAPSED else mode,
                open = open,
                label = label,
                reduce = reduce,
                height = room.buttonHeight,
                onLongClick = onLongClick,
                longClickLabel = longClickLabel,
                onClick = onToggle,
            )
        }
    }
}

@Composable
private fun Fab(
    mode: FabMode,
    open: Boolean,
    label: String,
    reduce: Boolean,
    height: Dp,
    onLongClick: (() -> Unit)?,
    longClickLabel: String?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Hide/rotate are read only in layer blocks: a scroll-driven hide never recomposes the FAB.
    val hidden = animateFloatAsState(
        if (mode == FabMode.HIDDEN) 1f else 0f,
        animationSpec = if (reduce) snap() else FinoraMotion.settle(),
        label = "fabHidden",
    )
    val rotation = animateFloatAsState(
        if (open) 135f else 0f,
        animationSpec = if (reduce) snap() else if (open) FinoraMotion.bouncy else FinoraMotion.settle(),
        label = "fabRotation",
    )
    // Stays mint while open: the X is the selected, active control of the dial.
    val container = scheme.primaryContainer
    val content = MaterialTheme.onAccent
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScale(interaction)
            .graphicsLayer {
                val coerced = hidden.value.coerceIn(0f, 1f)
                translationY = coerced * HideDistance.toPx()
                alpha = 1f - coerced
                scaleX = 1f - 0.1f * coerced
                scaleY = 1f - 0.1f * coerced
            }
            .emphasis(if (open) 0.dp else FabElevation, PillShape)
            .heightIn(min = height)
            // The glow stops clipping at 0.dp elevation (open state), so clip explicitly to keep the ripple round.
            .clip(PillShape)
            .background(container)
            // Gone, not only disabled: what lies under a hidden button takes the taps.
            .then(
                if (mode == FabMode.HIDDEN) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onLongClickLabel = longClickLabel,
                        // While the dial is open a long press is just a tap (closes it).
                        onLongClick = onLongClick.takeIf { !open },
                        onClick = onClick,
                    )
                },
            )
            .padding(horizontal = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Add,
            contentDescription = if (mode == FabMode.EXTENDED) null else label,
            tint = content,
            modifier = Modifier
                .size(IconSize.Default)
                .graphicsLayer { rotationZ = rotation.value },
        )
        AnimatedVisibility(
            visible = mode == FabMode.EXTENDED,
            enter = if (reduce) EnterTransition.None else fadeIn(FinoraMotion.fade()) + expandHorizontally(
                FinoraMotion.settle()
            ),
            exit = if (reduce) ExitTransition.None else fadeOut(FinoraMotion.reducedFade()) + shrinkHorizontally(
                FinoraMotion.settle()
            ),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = content, modifier = Modifier.padding(start = FinoraSpacing.sm, end = FinoraSpacing.xs))
        }
    }
}

@Composable
private fun DialRow(item: SpeedDialItem, visible: Boolean, delayMs: Long, reduce: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(visible) {
        if (visible) {
            if (!reduce) delay(delayMs)
            shown = true
        } else {
            shown = false
        }
    }
    val animated = animateFloatAsState(
        if (shown) 1f else 0f,
        animationSpec = if (reduce) snap() else if (shown) FinoraMotion.bouncy else FinoraMotion.settle(),
        label = "dialItem",
    )
    // Composition only sees the row leaving; the spring itself is read in the layer.
    val gone by remember { derivedStateOf { !shown && animated.value <= 0.001f } }
    if (gone) return
    Row(
        modifier = Modifier
            .pressScale(interaction)
            .graphicsLayer {
                val progress = animated.value
                translationY = (1f - progress) * DialRise.toPx()
                alpha = progress.coerceIn(0f, 1f)
                scaleX = 0.9f + 0.1f * progress
                scaleY = 0.9f + 0.1f * progress
                // Grows out of the FAB below it, at the row's bottom-end corner.
                transformOrigin = TransformOrigin(1f, 1f)
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Text(
            item.label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
            modifier = Modifier
                .background(scheme.surfaceContainerHigh, PillShape)
                .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.sm),
        )
        Box(
            modifier = Modifier
                .size(DialCircle)
                .background(scheme.surfaceContainerHighest, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                item.icon,
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.size(IconSize.Medium),
            )
        }
    }
}

private fun Modifier.followsBar(bar: BarState?): Modifier = if (bar == null) this else graphicsLayer {
    translationY = FoldedButtonDrop.toPx() * bar.fold.part
    alpha = 1f - bar.hold.part
}

/** The button comes down with a folded bar, a little further than the circles: their names no longer need room. */
private val FoldedButtonDrop = 20.dp

/** How far the button slides down while it hides. */
private val HideDistance = 80.dp

/** Shadow of the closed button. */
private val FabElevation = 8.dp

/** How far a speed dial row rises into place. */
private val DialRise = 20.dp

/** Circle of a speed dial row: a little smaller than the button it grows from. */
private val DialCircle = 46.dp
