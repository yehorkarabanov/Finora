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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.component.receipt.BehindDetails
import com.yehor.finora.designsystem.component.receipt.behindDetails
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.pageMargin

/**
 * The opaque keypad screen: top bar, [amount] block, [keypad] and the CTA. [detailsProgress]
 * (0..1) is how far the details that rise over the screen have come.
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
    detailsProgress: () -> Float = { 0f },
    topBackdrop: @Composable () -> Unit = {},
) {
    Page(modifier.fillMaxSize()) {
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
                    .padding(horizontal = pageMargin),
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
                        .behindDetails(BehindDetails.AMOUNT, detailsProgress),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(layout.amountSpacing),
                ) { amount(layout) }
                val keys = Modifier.behindDetails(BehindDetails.KEYS, detailsProgress)
                Column(
                    keys.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { keypad(layout) }
                Spacer(Modifier.height(FinoraSpacing.md))
                PrimaryButton(ctaLabel, onClick = onCta, modifier = keys, enabled = ctaEnabled)
                Spacer(Modifier.height(FinoraSpacing.lg))
            }
        }
    }
}
