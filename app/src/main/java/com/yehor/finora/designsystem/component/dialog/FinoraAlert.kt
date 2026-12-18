package com.yehor.finora.designsystem.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * Confirmation dialog on [FinoraDialogFrame]. [text] and/or [body] scroll between the title and the
 * actions, so the buttons stay visible. A null [dismissLabel] drops the dismiss button;
 * [destructive] draws the confirm action and the optional [icon] in `error`. Back, an outside tap
 * and the dismiss button all call [onDismiss].
 */
@Composable
fun FinoraAlert(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissLabel: String? = stringResource(R.string.action_cancel),
    destructive: Boolean = false,
    icon: ImageVector? = null,
    body: (@Composable () -> Unit)? = null,
    /** False keeps the confirm action visible but inert (e.g. while a "wait before deleting" timer runs). */
    confirmEnabled: Boolean = true,
) {
    FinoraDialogFrame(onDismiss = onDismiss, modifier = modifier) {
        FinoraAlertContent(title, onConfirm, onDismiss, confirmLabel, Modifier, text, dismissLabel, destructive, icon, body, confirmEnabled)
    }
}

/** The alert layout without a window, so the catalog can draw it. */
@Composable
internal fun FinoraAlertContent(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissLabel: String? = stringResource(R.string.action_cancel),
    destructive: Boolean = false,
    icon: ImageVector? = null,
    body: (@Composable () -> Unit)? = null,
    /** False keeps the confirm action visible but inert (e.g. while a "wait before deleting" timer runs). */
    confirmEnabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        if (icon != null) {
            RoundIcon(icon, if (destructive) scheme.error else scheme.primary)
            Spacer(Modifier.height(FinoraSpacing.lg))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (text != null || body != null) {
            Spacer(Modifier.height(FinoraSpacing.md))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (text != null) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                body?.invoke()
            }
        }
        Spacer(Modifier.height(FinoraSpacing.xxl))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dismissLabel != null) TextAction(dismissLabel, onDismiss)
            TextAction(confirmLabel, onConfirm, destructive = destructive, enabled = confirmEnabled)
        }
    }
}
