package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.nothing.MorphingButton
import com.yehor.finora.designsystem.theme.onAccent
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The add button as one thing that changes its shape: a circle with a plus, which opens into a pill with words. Everything runs
 * on one spring and turns around wherever it is, so quick taps on the tabs never make it jump. Another [label]: the words melt
 * into each other and the plus makes a quarter turn. It leaves by folding into the circle first, and comes back the other way.
 */
@Composable
internal fun MorphingFab(
    mode: FabMode,
    /** The list of actions is open over it: the plus is a cross. */
    open: Boolean,
    label: String,
    height: Dp,
    onLongClick: (() -> Unit)?,
    longClickLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduce = rememberReduceMotion()
    val still = LocalInspectionMode.current
    val move: AnimationSpec<Float> = if (reduce) snap() else FinoraMotion.settle()
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val words = remember(measurer, label, style) { measurer.measure(label, style, maxLines = 1).size.width }

    // A button that has just come begins as nothing, or it would pop up.
    var here by remember { mutableStateOf(still) }
    LaunchedEffect(Unit) { here = true }
    val shown = here && mode != FabMode.HIDDEN

    // How much of the pill is open, and how much of the circle is there. Each waits for a part of the other.
    val openness = remember { mutableFloatStateOf(if (still && mode == FabMode.EXTENDED) 1f else 0f) }
    val presence = animateFloatAsState(
        if (shown || (here && !reduce && openness.floatValue > MorphingButton.FOLDED)) 1f else 0f,
        if (reduce) FinoraMotion.reducedFade() else FinoraMotion.settle(), label = "fabPresence",
    )
    val circleIsHere by remember { derivedStateOf { presence.value > MorphingButton.ARRIVED } }
    // Without motion it goes out as it is: nothing folds.
    val lastShape = remember { arrayOf(mode) }
    if (mode != FabMode.HIDDEN) lastShape[0] = mode
    val opens = if (reduce) lastShape[0] == FabMode.EXTENDED else mode == FabMode.EXTENDED && shown && circleIsHere
    val extended = with(LocalDensity.current) { words + (FinoraSpacing.sm + FinoraSpacing.xs).toPx() }
    // The room of the words, in px: one spring for opening, folding and words of another length.
    val room = animateFloatAsState(if (opens) extended else 0f, move, label = "fabRoom")
    LaunchedEffect(extended) {
        snapshotFlow { (room.value / extended).coerceIn(0f, 1f) }.collect { openness.floatValue = it }
    }

    // A quarter turn for another button; a cross while the list of actions is open.
    var turns by remember { mutableIntStateOf(0) }
    val before = remember { arrayOf(label) }
    LaunchedEffect(label) {
        if (before[0] != label) {
            before[0] = label
            if (!reduce) turns++
        }
    }
    val turn = animateFloatAsState(
        90f * turns + if (open) 135f else 0f,
        if (reduce) snap() else if (open) FinoraMotion.bouncy else FinoraMotion.settle(), label = "fabTurn",
    )

    val ink = MaterialTheme.onAccent
    val interaction = remember { MutableInteractionSource() }
    Layout(
        content = {
            Box(Modifier.size(IconSize.Default).graphicsLayer { rotationZ = turn.value }) { Icon(AppIcons.Add, contentDescription = null, tint = ink) }
            Words(label, room, extended, reduce, ink)
        },
        modifier
            .pressScale(interaction)
            .graphicsLayer {
                val part = presence.value.coerceIn(0f, 1f)
                alpha = part
                if (!reduce) {
                    scaleX = MorphingButton.LEAVING_SCALE + (1f - MorphingButton.LEAVING_SCALE) * part
                    scaleY = scaleX
                }
                // The circle that stays is the end of the pill.
                transformOrigin = TransformOrigin(1f - size.height / 2 / size.width.coerceAtLeast(1f), 0.5f)
            }
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .semantics { contentDescription = label }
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
                        // While the list is open a long press is just a tap (closes it).
                        onLongClick = onLongClick.takeIf { !open },
                        onClick = onClick,
                    )
                },
            ),
    ) { (plus, text), constraints ->
        val free = Constraints()
        val icon = plus.measure(free)
        val side = maxOf(height.roundToPx(), icon.height + FinoraSpacing.md.roundToPx() * 2)
        val inset = (side - icon.width) / 2
        val wide = room.value.roundToInt().coerceIn(0, (constraints.maxWidth - side).coerceAtLeast(0))
        val said = text.measure(Constraints.fixedWidth(wide))
        val high = maxOf(side, said.height + FinoraSpacing.md.roundToPx())
        layout(side + wide, high) {
            icon.place(inset, (high - icon.height) / 2)
            said.place(inset + icon.width, (high - said.height) / 2)
        }
    }
}

/** The label, and the ones before it that are still going out. What does not fit yet is cut softly, and only while it moves. */
@Composable
private fun Words(label: String, room: State<Float>, whole: Float, reduce: Boolean, ink: Color) {
    val scope = rememberCoroutineScope()
    val words = remember { mutableStateListOf(Word(label, Animatable(1f))) }
    LaunchedEffect(label, reduce) {
        val spec: AnimationSpec<Float> = if (reduce) FinoraMotion.reducedFade() else FinoraMotion.settle()
        // Nobody has seen the words of a closed button: they do not go out, they are just others.
        if (room.value < 1f && words.none { it.text == label }) {
            words.clear()
            words += Word(label, Animatable(1f))
        }
        val own = words.find { it.text == label } ?: Word(label, Animatable(0f)).also { words += it }
        scope.launch { own.light.animateTo(1f, spec) }
        words.filter { it !== own }.forEach { old ->
            scope.launch {
                old.light.animateTo(0f, spec)
                words -= old
            }
        }
    }
    Box(
        Modifier
            .graphicsLayer {
                alpha = (room.value / whole.coerceAtLeast(1f)).coerceIn(0f, 1f)
                clip = true
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                val edge = MorphingButton.SoftEdge.toPx()
                val moving = (abs(whole - room.value) / edge).coerceIn(0f, 1f)
                if (moving > 0f && size.width > 0f) {
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - moving)), startX = size.width - edge, endX = size.width),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        words.forEach { word ->
            key(word.text) {
                Text(
                    word.text,
                    Modifier
                        .clearAndSetSemantics {}
                        .layout { measurable, constraints ->
                            // As wide as it is, whatever room there is now; only at rest does it have to fit.
                            val start = FinoraSpacing.sm.roundToPx()
                            val rests = room.value >= whole - 0.5f
                            val text = measurable.measure(Constraints(maxWidth = if (rests) (constraints.maxWidth - start).coerceAtLeast(0) else Constraints.Infinity))
                            layout(constraints.maxWidth, text.height) { text.place(start, 0) }
                        }
                        .graphicsLayer {
                            val light = word.light.value.coerceIn(0f, 1f)
                            alpha = light
                            val blur = MorphingButton.Blur.toPx() * (1f - light)
                            renderEffect = if (reduce || blur < 0.1f) null else BlurEffect(blur, blur, TileMode.Decal)
                        },
                    color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private class Word(val text: String, val light: Animatable<Float, AnimationVector1D>)
