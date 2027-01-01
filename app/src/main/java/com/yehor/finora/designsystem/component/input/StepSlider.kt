package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import kotlin.math.roundToInt

/** A number from 0 to [max] in steps of [step], on a thin line with a round handle; each step ticks. A screen reader says [spoken]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepSlider(
    value: Int,
    onValue: (Int) -> Unit,
    max: Int,
    step: Int,
    spoken: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val ink = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = FinoraAlpha.DISABLED)
    val colors = SliderDefaults.colors(
        activeTrackColor = ink, inactiveTrackColor = scheme.surfaceContainerHighest,
        disabledActiveTrackColor = ink, disabledInactiveTrackColor = scheme.surfaceContainerHighest,
    )
    val state = remember(max, step) { SliderState(value = value.toFloat(), steps = max / step - 1, trackRange = 0f..max.toFloat()) }
    SideEffect { state.value = value.toFloat() }
    Slider(
        state = state,
        onValueChange = {
            val next = (it / step).roundToInt() * step
            if (next != value) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onValue(next)
            }
        },
        modifier = modifier.fillMaxWidth().semantics { stateDescription = spoken },
        enabled = enabled,
        thumb = { Box(Modifier.size(Dimens.Slider.Handle).background(ink, CircleShape)) },
        track = {
            SliderDefaults.Track(
                it, Modifier.height(Dimens.Slider.Line), enabled = enabled, colors = colors,
                drawStopIndicator = null, drawTick = { _, _ -> }, thumbTrackGapSize = 0.dp,
            )
        },
    )
}
