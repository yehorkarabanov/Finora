package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalOnSheet
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.hairline
import androidx.compose.ui.input.nestedscroll.nestedScroll

private val SheetShape: Shape @Composable @ReadOnlyComposable get() = FinoraShape.sheetTop

/** Shadow of the sheet over the keypad behind it. */
private val SheetElevation = 16.dp

/** Tappable strip around the drag handle. */
private val HandleArea = 28.dp

/** Length of the drag handle. */
private val HandleWidth = 36.dp

/** Thickness of the drag handle. */
private val HandleThickness = 4.dp

/**
 * Bottom sheet with a drag handle, a [header] that is also a drag-to-dismiss zone, a scrolling [content] and a
 * pinned [footer]. Handle tap and dragging the header down (80dp, or a 440dp/s fling) ask [confirmDismiss]
 * first: true calls [onDismiss]; false keeps the sheet open and a drag springs back to place (reduce motion: snaps).
 * [handleLabel] is the accessibility label of the handle tap.
 *
 * The sheet follows the finger 1:1 down and with rubber-band resistance up ([OverscrollLimit]), and can be
 * grabbed again mid-animation. On release it keeps the finger's velocity: a dismissing drag flies off screen
 * first (at least [MinFlyOutVelocity]) and then calls [onDismiss], so the caller's exit plays off screen; a
 * kept one springs back. Pass the same [drag] to the [SheetScrim] so the scrim fades as the sheet goes down.
 */
@Composable
fun DetailsSheet(
    onDismiss: () -> Unit,
    handleLabel: String,
    maxHeight: Dp,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    confirmDismiss: () -> Boolean = { true },
    drag: SheetDragState = rememberSheetDragState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val dragger = rememberSheetDragger(drag, confirmDismiss, onDismiss)
    val fill = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = SheetShape,
        color = fill,
        border = hairline(),
        shadowElevation = SheetElevation,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .onSizeChanged { drag.heightPx = it.height.toFloat() }
            .graphicsLayer { translationY = drag.offset.value }
            // Pulled above rest, the sheet's fill continues below it, so no gap opens at the screen's bottom edge
            // (drawn over the bottom hairline, so the extension reads as the same sheet).
            .drawWithContent {
                drawContent()
                val lift = -drag.offset.value
                if (lift > 0f) {
                    val seam = FinoraSize.hairline.toPx()
                    drawRect(
                        fill,
                        topLeft = Offset(0f, size.height - seam),
                        size = Size(size.width, lift + seam)
                    )
                }
            },
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = FinoraSpacing.xl),
            ) {
                // Handle + header: tap or drag down to dismiss.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(dragger.handle),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(HandleArea)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = handleLabel,
                                onClick = { if (confirmDismiss()) onDismiss() }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(HandleWidth, HandleThickness)
                                .background(
                                    MaterialTheme.colorScheme.outlineVariant,
                                    PillShape
                                ),
                        )
                    }
                    header()
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .nestedScroll(dragger.content)
                        .verticalScroll(scroll),
                    content = content,
                )
                Column(Modifier.padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg), content = footer)
            }
        }
    }
}

/**
 * Dimmed full-size layer behind a [DetailsSheet]; a tap calls [onClick]. Callers add their own top padding.
 * With the sheet's [drag] it lightens as the sheet is dragged down, and is gone once the sheet is off screen.
 */
@Composable
fun SheetScrim(onClick: () -> Unit, modifier: Modifier = Modifier, drag: SheetDragState? = null) {
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - (drag?.dismissFraction ?: 0f) }
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = FinoraAlpha.SCRIM))
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    )
}
