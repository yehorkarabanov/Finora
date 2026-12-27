package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** One colored segment of a split bar; [key] keeps a segment's animation across data changes. */
data class SplitPart(val key: Any, val weight: Float, val color: Color)

/**
 * [SplitBar] whose segments grow and shrink to new weights: a new segment grows from nothing, a
 * segment that is gone shrinks away. Instant under reduced motion. A hundred dots light up instead, and later take their new
 * colours in place; [memory] is what they start from, shared by splits that follow each other in one place.
 */
@Composable
fun AnimatedSplitBar(parts: List<SplitPart>, modifier: Modifier = Modifier, memory: SplitMemory = rememberSplitMemory()) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> GrowingSplitBar(parts, modifier)
        ChartLook.Dots -> LightingDots(parts.map { it.weight to it.color }, memory, modifier)
    }
}

@Suppress("RememberInComposition") // Animatables are stored in remembered state maps, not recreated per recomposition.
@Composable
private fun GrowingSplitBar(parts: List<SplitPart>, modifier: Modifier) {
    val instant = rememberReduceMotion() || LocalInspectionMode.current
    val weights = remember { mutableStateMapOf<Any, Animatable<Float, AnimationVector1D>>() }
    val colors = remember { mutableStateMapOf<Any, Color>() }
    val order = remember { mutableStateListOf<Any>() }
    if (weights.isEmpty() && parts.isNotEmpty()) {
        // First composition: register the segments now (formed when instant, else growing from nothing).
        parts.forEach { part ->
            weights[part.key] = Animatable(if (instant) part.weight else 0f)
            colors[part.key] = part.color
            order.add(part.key)
        }
    }
    LaunchedEffect(parts, instant) {
        val targets = parts.associate { it.key to it.weight }
        parts.forEach { part ->
            colors[part.key] = part.color
            if (part.key !in weights) weights[part.key] = Animatable(0f)
        }
        val stale = order.filter { it !in targets }
        order.clear()
        order.addAll(parts.map { it.key } + stale)
        coroutineScope {
            order.toList().forEach { key ->
                val animatable = weights[key] ?: return@forEach
                val target = targets[key] ?: 0f
                launch { if (instant) animatable.snapTo(target) else animatable.animateTo(target, FinoraMotion.grow()) }
            }
        }
        stale.forEach { key ->
            weights.remove(key)
            colors.remove(key)
            order.remove(key)
        }
    }
    // Weights are read inside the draw: the 450ms grow redraws the bar without recomposing it.
    SplitBar(
        parts = {
            order.mapNotNull { key ->
                val weight = weights[key]?.value ?: return@mapNotNull null
                val color = colors[key] ?: return@mapNotNull null
                weight to color
            }
        },
        modifier = modifier,
    )
}
