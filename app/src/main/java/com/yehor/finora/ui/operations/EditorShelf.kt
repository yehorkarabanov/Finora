package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.SheetDragState
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.component.sheet.rememberSheetDragState
import com.yehor.finora.designsystem.gesture.SwipeCommit
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.gesture.horizontalSwipe
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

// The keypad screen and the details shelf that rises over it, shared by every mode of the editor.

/** Sizes of the keypad screen for the height it has. */
internal data class EditorLayout(
    val keyHeight: Dp,
    val showQuickAmounts: Boolean,
    val amountMaxFontSize: TextUnit,
    val amountTopPadding: Dp,
    val amountSpacing: Dp,
)

/**
 * Tall screens get the full layout; shorter ones shrink the keys (never below the 48dp touch target), the amount
 * and its spacing, and the shortest drop the quick-amount pills so Next always fits (e.g. 360×640 with 3-button nav).
 * [EditorLayout.amountTopPadding] sits above the calculator's expression line, which `EditorAmount` always reserves.
 */
internal fun editorLayoutFor(available: Dp): EditorLayout = when {
    available >= TallScreen -> EditorLayout(DefaultKeyHeight, true, LargeAmountSize, FinoraSpacing.xs, FinoraSpacing.md)
    available >= MediumScreen -> EditorLayout(MediumKeyHeight, true, MediumAmountSize, 0.dp, FinoraSpacing.sm)
    else -> EditorLayout(FinoraSize.touch, false, SmallAmountSize, 0.dp, FinoraSpacing.sm)
}

/** Room from which the full layout fits. */
private val TallScreen = 660.dp

/** Room from which the quick-amount pills still fit, over smaller keys. */
private val MediumScreen = 600.dp

/** Key height between the tall layout and the touch minimum. */
private val MediumKeyHeight = 52.dp

/** The editor's amount on a tall screen; long numbers step down from it, see `EditorAmount`. */
internal val LargeAmountSize = 56.sp

/** The amount on a medium screen. */
internal val MediumAmountSize = 48.sp

/** The amount on the shortest screens and in the details header. */
internal val SmallAmountSize = 44.sp

/** The shelf never gets shorter than this, however little room is left. */
private val ShelfMinHeight = 240.dp

/** Room kept above the shelf for the shrunken top bar, amount and account pill. */
private val ShelfTopClearance = 190.dp

/** Top spacer + 48dp top bar: the area the scrim leaves uncovered. */
internal val TopBarClearance = 56.dp

/**
 * Stage [EditorStage.AMOUNT]: top bar, [amount] block, [keypad] and the Next CTA.
 * Stage [EditorStage.DETAILS]: the shelf slides up over the keypad behind a scrim while the amount block shrinks
 * to 85% and lifts by 24dp so it stays visible. Scrim tap, handle tap/drag-down and Back return to the keypad;
 * nothing typed is lost because every value lives in the view models.
 * A left/right swipe on the keypad screen runs [kindSwipe] (stage AMOUNT only; null turns it off): the screen leans
 * with the finger and springs back, carrying the release velocity into the kind change.
 */
@Composable
internal fun EditorScaffold(
    stage: EditorStage,
    onStageChange: (EditorStage) -> Unit,
    topBar: @Composable () -> Unit,
    amount: @Composable ColumnScope.(EditorLayout) -> Unit,
    keypad: @Composable ColumnScope.(EditorLayout) -> Unit,
    shelfScroll: ScrollState,
    shelfContent: @Composable ColumnScope.() -> Unit,
    shelfFooter: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
    /** False while the amount cannot be taken on (e.g. the calculator shows a division by zero). */
    ctaEnabled: Boolean = true,
    /** Runs when Next is pressed, before the shelf opens (e.g. to close the calculator). */
    onBeforeNext: () -> Unit = {},
    kindSwipe: KindSwipe? = null,
) {
    val open = stage == EditorStage.DETAILS
    val reduceMotion = rememberReduceMotion()
    val focusManager = LocalFocusManager.current
    // Leaving the shelf hides the keyboard of the note field.
    LaunchedEffect(open) { if (!open) focusManager.clearFocus() }
    // Shared by the shelf and its scrims, so the scrims lighten as the shelf is dragged down.
    val sheetDrag = rememberSheetDragState()
    LaunchedEffect(open) { if (open) sheetDrag.reset() }
    val backTarget = stageOnBack(stage, false)
    BackHandler(enabled = backTarget != null) { backTarget?.let(onStageChange) }

    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        // The same length and curve as the shelf's own slide each way, so the amount and the shelf move as one.
        animationSpec = when {
            reduceMotion -> snap()
            open -> FinoraMotion.editorEnter()
            else -> FinoraMotion.editorExit()
        },
        label = "shelfProgress",
    )

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val shelfMaxHeight = (maxHeight - statusTop - ShelfTopClearance).coerceAtLeast(ShelfMinHeight)

            KeypadScreen(
                topBar = topBar,
                amount = amount,
                keypad = keypad,
                ctaLabel = stringResource(R.string.editor_next),
                ctaEnabled = ctaEnabled,
                onCta = {
                    onBeforeNext()
                    onStageChange(EditorStage.DETAILS)
                },
                modifier = Modifier.horizontalSwipe(
                    onPrevious = { kindSwipe?.onSwipe?.invoke(SwipeDirection.PREVIOUS) },
                    onNext = { kindSwipe?.onSwipe?.invoke(SwipeDirection.NEXT) },
                    enabled = kindSwipe != null && stage == EditorStage.AMOUNT,
                    hasPrevious = kindSwipe?.hasPrevious ?: false,
                    hasNext = kindSwipe?.hasNext ?: false,
                    state = kindSwipe?.state,
                    // The kind changes in place: the lean flips so the new kind arrives from the side the finger pulled.
                    commit = SwipeCommit.MIRROR,
                ),
                // Dragging the shelf down grows the amount back in step with the finger (read in the layer: no recomposition).
                amountProgress = { progress * (1f - sheetDrag.dismissFraction) },
                // The same scrim dims the status bar and top bar band behind ✕, the kind pill and the ⋯ menu,
                // so the screen is one even tone while those controls stay bright and usable.
                topBackdrop = {
                    ShelfScrim(
                        open,
                        reduceMotion,
                        sheetDrag,
                        Modifier.height(statusTop + TopBarClearance)
                    ) {
                        onStageChange(EditorStage.AMOUNT)
                    }
                },
            )

            // The scrim starts under the top bar so ✕, the kind pill and the ⋯ menu stay usable with the shelf up.
            ShelfScrim(
                open,
                reduceMotion,
                sheetDrag,
                Modifier.padding(top = statusTop + TopBarClearance)
            ) {
                onStageChange(EditorStage.AMOUNT)
            }

            AnimatedVisibility(
                visible = open,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (reduceMotion) fadeIn(FinoraMotion.reducedFade()) else slideInVertically(FinoraMotion.editorEnter()) { it },
                exit = if (reduceMotion) fadeOut(FinoraMotion.reducedFade()) else slideOutVertically(FinoraMotion.editorExit()) { it },
            ) {
                DetailsSheet(
                    onDismiss = { onStageChange(EditorStage.AMOUNT) },
                    drag = sheetDrag,
                    handleLabel = stringResource(R.string.editor_details),
                    maxHeight = shelfMaxHeight,
                    scroll = shelfScroll,
                    header = {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = FinoraSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.editor_details),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                    footer = shelfFooter,
                    content = shelfContent,
                )
            }

            Box(Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()) { overlay() }
        }
    }
}

@Composable
private fun ShelfScrim(
    open: Boolean,
    reduceMotion: Boolean,
    drag: SheetDragState,
    modifier: Modifier,
    onClick: () -> Unit
) {
    AnimatedVisibility(
        visible = open,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(FinoraMotion.scrimIn()),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(FinoraMotion.fade()),
    ) {
        SheetScrim(onClick = onClick, modifier = modifier, drag = drag)
    }
}
