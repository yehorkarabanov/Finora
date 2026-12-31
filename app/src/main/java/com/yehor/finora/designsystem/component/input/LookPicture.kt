package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.LocalLookChange
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.ProvideStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.domain.model.StyleId

/** Any figure. */
private const val SAMPLE = "128"

/**
 * One of the looks to choose from: a page of the app in small, drawn in [style] and in the theme that is on, over its [name]. The
 * chosen one has an outline. A choice spreads from the finger ([LocalLookChange]). A screen reader says [spoken] and leaves
 * out the [note].
 */
@Composable
fun LookPicture(
    style: StyleId,
    name: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    spoken: String = name,
    note: SegmentNote? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val lookChange = LocalLookChange.current
    val touch = remember { MutableInteractionSource() }
    val place = remember { SegmentPlace() }
    LaunchedEffect(touch) { place.follow(touch) }
    Column(
        modifier
            .onGloballyPositioned { place.bounds = it.boundsInRoot() }
            .pressScale(touch)
            .selectable(selected, touch, indication = null, role = Role.RadioButton) {
                if (lookChange == null || selected) onSelect() else lookChange.start(place.touched(), onSelect)
            },
    ) {
        val shape = FinoraShape.lg
        Box(
            Modifier
                .border(Dimens.Input.LookRing, if (selected) scheme.onSurface else Color.Transparent, FinoraShape.xl)
                .padding(FinoraSpacing.xs)
                .clip(shape)
                .clearAndSetSemantics {},
        ) {
            ProvideStyle(FinoraStyle.of(style, MaterialTheme.finance.isDark)) { Sketch() }
        }
        Column(Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.sm)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.clearAndSetSemantics { contentDescription = spoken }, scheme.onSurface, style = MaterialTheme.typography.titleSmall)
                note?.badge?.let { Box(Modifier.clearAndSetSemantics {}) { it() } }
            }
            note?.credit?.let { Text(it, Modifier.clearAndSetSemantics {}, scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

/** A figure, three cards and a button, in the look around it. A drawing, so it does not grow with the text. */
@Composable
private fun Sketch() = CompositionLocalProvider(LocalOnSheet provides true, LocalDensity provides Density(LocalDensity.current.density)) {
    val scheme = MaterialTheme.colorScheme
    val card = Modifier.height(Dimens.Input.LookSketchCard).cardSurface(FinoraShape.sm)
    Column(
        Modifier.fillMaxWidth().height(Dimens.Input.LookSketch).background(scheme.background).padding(FinoraSpacing.md),
        Arrangement.SpaceBetween,
    ) {
        MainFigure(SAMPLE, FigureSize.Pair, AmountStyle, scheme.onSurface)
        Spacer(card.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) { repeat(2) { Spacer(card.weight(1f)) } }
        Spacer(Modifier.fillMaxWidth().height(Dimens.Input.LookSketchButton).background(scheme.primaryContainer, PillShape))
    }
}
