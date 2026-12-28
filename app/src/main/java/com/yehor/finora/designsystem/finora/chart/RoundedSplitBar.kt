package com.yehor.finora.designsystem.finora.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.chart.SplitPart
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The parts of a split, rounded, with a gap between them. */
@Composable
internal fun RoundedSplitBar(parts: () -> List<Pair<Float, Color>>, modifier: Modifier, height: Dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val visible = parts().filter { it.first > 0f }
        val total = visible.sumOf { it.first.toDouble() }.toFloat()
        if (visible.isEmpty() || total <= 0f) return@Canvas
        val gap = FinoraSpacing.xs.toPx()
        val usable = (size.width - gap * (visible.size - 1)).coerceAtLeast(0f)
        val radius = CornerRadius(size.height / 2f)
        var x = 0f
        visible.forEach { (weight, color) ->
            val w = usable * weight / total
            drawRoundRect(color, Offset(x, 0f), Size(w, size.height), radius)
            x += w + gap
        }
    }
}

/** [RoundedSplitBar] whose parts grow from nothing, and shrink away when they are gone. */
@Suppress("RememberInComposition") // Animatables are stored in remembered state maps, not recreated per recomposition.
@Composable
internal fun GrowingSplitBar(parts: List<SplitPart>, modifier: Modifier) {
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
    RoundedSplitBar(
        parts = {
            order.mapNotNull { key ->
                val weight = weights[key]?.value ?: return@mapNotNull null
                val color = colors[key] ?: return@mapNotNull null
                weight to color
            }
        },
        modifier = modifier,
        height = Dimens.Chart.SplitHeight,
    )
}
