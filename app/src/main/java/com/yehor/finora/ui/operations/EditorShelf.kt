package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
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
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.component.receipt.DetailsBarScrim
import com.yehor.finora.designsystem.component.receipt.DetailsLayer
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.component.receipt.rememberDetailsProgress
import com.yehor.finora.designsystem.component.receipt.rememberDetailsState
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.gesture.SwipeCommit
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.gesture.horizontalSwipe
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
 * [EditorLayout.amountTopPadding] sits above the calculator's expression line, which `AmountBlock` always reserves.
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
    details: DetailsState = rememberDetailsState(),
) {
    val open = stage == EditorStage.DETAILS
    val focusManager = LocalFocusManager.current
    // Leaving the shelf hides the keyboard of the note field.
    LaunchedEffect(open) { if (!open) focusManager.clearFocus() }
    val detailsProgress = rememberDetailsProgress(details, open)
    val backTarget = stageOnBack(stage, false)
    BackHandler(enabled = backTarget != null) { backTarget?.let(onStageChange) }

    Page(modifier.fillMaxSize()) {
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
                detailsProgress = detailsProgress,
                // The same scrim dims the status bar and top bar band behind ✕, the kind pill and the ⋯ menu,
                // so the screen is one even tone while those controls stay bright and usable.
                topBackdrop = {
                    AnimatedVisibility(open, enter = EnterTransition.None, exit = ExitTransition.None) {
                        DetailsBarScrim(details, statusTop + TopBarClearance) { onStageChange(EditorStage.AMOUNT) }
                    }
                },
            )

            AnimatedVisibility(open, enter = EnterTransition.None, exit = ExitTransition.None) {
                DetailsLayer(
                    state = details,
                    onClose = { onStageChange(EditorStage.AMOUNT) },
                    closeLabel = stringResource(R.string.editor_details),
                    // They start under the top bar so ✕, the kind pill and the ⋯ menu stay usable with the shelf up.
                    topClearance = statusTop + TopBarClearance,
                    sheetMaxHeight = shelfMaxHeight,
                    scroll = shelfScroll,
                    topBar = null,
                    header = { SheetHeader(stringResource(R.string.editor_details)) },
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
