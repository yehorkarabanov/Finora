package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.dialog.DialogSurface
import com.yehor.finora.designsystem.component.dialog.FinoraAlertContent
import com.yehor.finora.designsystem.component.dialog.FinoraChoiceAlertContent
import com.yehor.finora.designsystem.icon.AppIcons

/** Dialogs drawn without a window: the alert content on the dialog surface. */
@Composable
internal fun DialogsSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dialogs", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        DialogSurface(Modifier.fillMaxWidth()) {
            FinoraAlertContent(
                title = "Discard changes?",
                onConfirm = {},
                onDismiss = {},
                confirmLabel = "Discard",
                text = "Your edits to this transaction will be lost.",
                dismissLabel = "Cancel",
            )
        }
        DialogSurface(Modifier.fillMaxWidth()) {
            FinoraAlertContent(
                title = "Delete account?",
                onConfirm = {},
                onDismiss = {},
                confirmLabel = "Delete",
                text = "The account and its transactions will be removed.",
                dismissLabel = "Cancel",
                destructive = true,
                icon = AppIcons.Delete,
            )
        }
        DialogSurface(Modifier.fillMaxWidth()) {
            FinoraAlertContent(
                title = "Backup restored",
                onConfirm = {},
                onDismiss = {},
                confirmLabel = "OK",
                text = "Your data is up to date.",
                dismissLabel = null,
            )
        }
        DialogSurface(Modifier.fillMaxWidth()) {
            FinoraChoiceAlertContent(
                title = "Finora 1.4.0 is out",
                text = "You have 1.3.0. Get the new version on GitHub.",
                primaryLabel = "Open release page",
                onPrimary = {},
                secondaryLabel = "Later",
                onSecondary = {},
                tertiaryLabel = "Don’t show again",
                onTertiary = {},
                icon = AppIcons.Update,
            )
        }
    }
}
