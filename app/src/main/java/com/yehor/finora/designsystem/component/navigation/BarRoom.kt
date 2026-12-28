package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.lineHeight
import com.yehor.finora.designsystem.theme.nothing.CircleBar

/** How much of the bottom the tab bar and what stands on it need, all above the system's own bar. */
@Immutable
data class BarRoom(
    /** The upper edge of the bar. */
    val top: Dp,
    /** The lower edge of the add button. */
    val buttonBottom: Dp,
    val buttonHeight: Dp,
    /** Between the bar, or the button on it, and a message over it. */
    val above: Dp,
    /** What a screen leaves free under its last row. */
    val content: Dp,
) {
    /** Where a message stands: over the button when there is one. */
    fun message(overButton: Boolean): Dp = (if (overButton) buttonBottom + buttonHeight else top) + above
}

internal val PillRoom = BarRoom(Dimens.Navigation.PillTop, buttonBottom = Dimens.Navigation.AddFabBottom, buttonHeight = Dimens.Navigation.AddFabHeight, above = FinoraSpacing.sm, content = Dimens.Navigation.PillTop + FinoraSpacing.lg)

/** [labelLine] is null when the names are left out; [gap] lies between the bar and the system's own. */
internal fun circlesRoom(labelLine: Dp?, gap: Dp): BarRoom {
    val top = gap + circlesHeight(labelLine)
    return BarRoom(top, buttonBottom = top + FinoraSpacing.lg, buttonHeight = CircleBar.Circle, above = FinoraSpacing.lg, content = top + FinoraSpacing.lg)
}

internal fun circlesHeight(labelLine: Dp?): Dp = CircleBar.Circle + FinoraSpacing.xs + (labelLine ?: CircleBar.NameLine)

/** Room between the bar of circles and the system's own bar, which can be thin or missing. */
@Composable
internal fun barGap(): Dp = (FinoraSpacing.xl - systemBar()).coerceAtLeast(0.dp)

/** The height of the system's own bar. */
@Composable
internal fun systemBar(): Dp = if (LocalOnDrawnPhone.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** True on the guide's drawn phone: the bars of the phone in the hand are not on it. */
internal val LocalOnDrawnPhone = staticCompositionLocalOf { false }

/** The height of a name's line under a circle, or null when the text is too large for one. */
@Composable
internal fun barLabelLine(): Dp? = lineHeight(MaterialTheme.typography.labelMedium).coerceAtLeast(CircleBar.NameLine).takeIf { it <= CircleBar.TallestNameLine }

@Suppress("UnusedReceiverParameter")
val MaterialTheme.barRoom: BarRoom
    @Composable
    get() = when (LocalFinoraStyle.current.bar) {
        BarLook.Pill -> PillRoom
        is BarLook.Circles -> circlesRoom(barLabelLine(), barGap())
    }
