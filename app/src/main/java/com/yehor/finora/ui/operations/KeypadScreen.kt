package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.theme.FinoraSpacing

private const val AMOUNT_SHRINK = 0.85f
/** How far the amount block rises while the shelf covers the keypad. */
private val AmountLift = 24.dp

/**
 * The opaque keypad screen: top bar, [amount] block, [keypad] and the CTA. [amountProgress] (0..1) shrinks the amount
 * block to 85% and lifts it by 24dp so it stays visible behind a sheet that rises over the screen.
 * [topBackdrop] is drawn under the top bar (behind its controls), so a scrim there dims the band without
 * covering ✕ or the kind pill.
 */
@Composable
internal fun KeypadScreen(
    topBar: @Composable () -> Unit,
    amount: @Composable ColumnScope.(EditorLayout) -> Unit,
    keypad: @Composable ColumnScope.(EditorLayout) -> Unit,
    ctaLabel: String,
    ctaEnabled: Boolean,
    onCta: () -> Unit,
    modifier: Modifier = Modifier,
    amountProgress: () -> Float = { 0f },
    topBackdrop: @Composable () -> Unit = {},
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val layout = editorLayoutFor(maxHeight - statusTop - navBottom)
            topBackdrop()

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = FinoraSpacing.xl),
            ) {
                Spacer(Modifier.height(FinoraSpacing.sm))
                topBar()
                // The amount takes what is left after the keypad and Next, so on short screens it is the amount
                // area that gives way, never the CTA.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = layout.amountTopPadding)
                        .graphicsLayer {
                            val progress = amountProgress()
                            val scale = 1f - (1f - AMOUNT_SHRINK) * progress
                            scaleX = scale
                            scaleY = scale
                            translationY = -AmountLift.toPx() * progress
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(layout.amountSpacing),
                ) { amount(layout) }
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { keypad(layout) }
                Spacer(Modifier.height(FinoraSpacing.md))
                PrimaryButton(ctaLabel, onClick = onCta, enabled = ctaEnabled)
                Spacer(Modifier.height(FinoraSpacing.lg))
            }
        }
    }
}
