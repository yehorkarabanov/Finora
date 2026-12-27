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
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.lineHeight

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

/** The pill, 56dp, and the room under it. */
private val PillTop = 72.dp

/** Between the pill, or the button over it, and a message. */
private val AbovePill = 8.dp

/** The pill and 16dp of air over it. */
private val PillContent = 88.dp

internal val PillRoom = BarRoom(PillTop, buttonBottom = AddFabBottomOffsetDp.dp, buttonHeight = AddFabHeightDp.dp, above = AbovePill, content = PillContent)

/** A circle of the bar, and the button on it. */
internal val BarCircle = 48.dp

/** Between a circle and its name. */
internal val BarLabelGap = 4.dp

/** The line of a name at the usual text size; without names its room stays. */
private val LabelLine = 16.dp

/** A name in a taller line than this does not fit above the system's bar and is left out. */
private val TallestLabelLine = 22.dp

/** The bar never comes closer to the edge of the screen, also without a system bar there. */
private val EdgeGap = 20.dp

/** Between the circles and what stands on them. */
private val AboveCircles = 14.dp

/** Between the circles and the last row, which melts [MeltAbove] over them. */
private val ContentAbove = 16.dp

/** [labelLine] is null when the names are left out; [gap] lies between the bar and the system's own. */
internal fun circlesRoom(labelLine: Dp?, gap: Dp): BarRoom {
    val top = gap + circlesHeight(labelLine)
    return BarRoom(top, buttonBottom = top + AboveCircles, buttonHeight = BarCircle, above = AboveCircles, content = top + ContentAbove)
}

internal fun circlesHeight(labelLine: Dp?): Dp = BarCircle + BarLabelGap + (labelLine ?: LabelLine)

/** Room between the bar of circles and the system's own bar, which can be thin or missing. */
@Composable
internal fun barGap(): Dp = (EdgeGap - systemBar()).coerceAtLeast(0.dp)

/** The height of the system's own bar. */
@Composable
internal fun systemBar(): Dp = if (LocalOnDrawnPhone.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** True on the guide's drawn phone: the bars of the phone in the hand are not on it. */
internal val LocalOnDrawnPhone = staticCompositionLocalOf { false }

/** The height of a name's line under a circle, or null when the text is too large for one. */
@Composable
internal fun barLabelLine(): Dp? = lineHeight(MaterialTheme.typography.labelMedium).coerceAtLeast(LabelLine).takeIf { it <= TallestLabelLine }

@Suppress("UnusedReceiverParameter")
val MaterialTheme.barRoom: BarRoom
    @Composable
    get() = when (LocalFinoraStyle.current.bar) {
        BarLook.Pill -> PillRoom
        is BarLook.Circles -> circlesRoom(barLabelLine(), barGap())
    }
