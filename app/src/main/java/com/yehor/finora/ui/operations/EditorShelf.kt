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
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion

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
 */
internal fun editorLayoutFor(available: Dp): EditorLayout = when {
    available >= 660.dp -> EditorLayout(58.dp, true, 56.sp, 28.dp, 14.dp)
    available >= 600.dp -> EditorLayout(52.dp, true, 48.sp, 16.dp, 10.dp)
    else -> EditorLayout(48.dp, false, 44.sp, 8.dp, 8.dp)
}

/** Room kept above the shelf for the shrunken top bar, amount and account pill. */
private val ShelfTopClearance = 190.dp
/** Top spacer + 48dp top bar: the area the scrim leaves uncovered. */
private val TopBarClearance = 56.dp

/**
 * Stage [EditorStage.AMOUNT]: top bar, [amount] block, [keypad] and the Next CTA.
 * Stage [EditorStage.DETAILS]: the shelf slides up over the keypad behind a scrim while the amount block shrinks
 * to 85% and lifts by 24dp so it stays visible. Scrim tap, handle tap/drag-down and Back return to the keypad;
 * nothing typed is lost because every value lives in the view models.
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
) {
    val open = stage == EditorStage.DETAILS
    val reduceMotion = rememberReduceMotion()
    val focusManager = LocalFocusManager.current
    // Leaving the shelf hides the keyboard of the note field.
    LaunchedEffect(open) { if (!open) focusManager.clearFocus() }
    val backTarget = stageOnBack(stage, false)
    BackHandler(enabled = backTarget != null) { backTarget?.let(onStageChange) }

    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else FinoraMotion.sheet,
        label = "shelfProgress",
    )

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val shelfMaxHeight = (maxHeight - statusTop - ShelfTopClearance).coerceAtLeast(240.dp)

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
                amountProgress = { progress },
                // The same scrim dims the status bar and top bar band behind ✕, the kind pill and the ⋯ menu,
                // so the screen is one even tone while those controls stay bright and usable.
                topBackdrop = {
                    ShelfScrim(open, reduceMotion, Modifier.height(statusTop + TopBarClearance)) {
                        onStageChange(EditorStage.AMOUNT)
                    }
                },
            )

            // The scrim starts under the top bar so ✕, the kind pill and the ⋯ menu stay usable with the shelf up.
            ShelfScrim(open, reduceMotion, Modifier.padding(top = statusTop + TopBarClearance)) {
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
                    handleLabel = stringResource(R.string.editor_details),
                    maxHeight = shelfMaxHeight,
                    scroll = shelfScroll,
                    header = {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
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
    modifier: Modifier,
    onClick: () -> Unit
) {
    AnimatedVisibility(
        visible = open,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(FinoraMotion.editorExit()),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(FinoraMotion.fade()),
    ) {
        SheetScrim(onClick = onClick, modifier = modifier)
    }
}
