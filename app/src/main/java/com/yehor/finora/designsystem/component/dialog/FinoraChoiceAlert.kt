package com.yehor.finora.designsystem.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.component.button.ButtonTone
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * Dialog with two or three choices, stacked at full width because their labels are too long for the button row
 * of [FinoraAlert]; a null [tertiaryLabel] drops the third. [text] and/or [body] scroll, the actions stay visible. [destructive] draws the first action in `error`. Back and an outside tap call [onDismiss].
 */
@Composable
fun FinoraChoiceAlert(
    title: String,
    text: String?,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    tertiaryLabel: String?,
    onTertiary: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    body: (@Composable () -> Unit)? = null,
) {
    FinoraDialogFrame(onDismiss = onDismiss, modifier = modifier) {
        FinoraChoiceAlertContent(
            title, text, primaryLabel, onPrimary, secondaryLabel, onSecondary, tertiaryLabel, onTertiary, icon = icon,
            destructive = destructive, body = body,
        )
    }
}

/** The layout without a window, so the catalog can draw it. */
@Composable
internal fun FinoraChoiceAlertContent(
    title: String,
    text: String?,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    tertiaryLabel: String?,
    onTertiary: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    body: (@Composable () -> Unit)? = null,
) {
    Column(modifier) {
        DialogHeader(title, icon)
        Spacer(Modifier.height(FinoraSpacing.md))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (text != null) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            body?.invoke()
        }
        Spacer(Modifier.height(FinoraSpacing.xxl))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            PrimaryButton(primaryLabel, onPrimary, tone = if (destructive) ButtonTone.Destructive else ButtonTone.Accent)
            SecondaryButton(secondaryLabel, onSecondary, Modifier.fillMaxWidth())
            if (tertiaryLabel != null) TextAction(tertiaryLabel, onTertiary, Modifier.fillMaxWidth())
        }
    }
}
