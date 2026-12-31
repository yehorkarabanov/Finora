package com.yehor.finora.ui.data

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.DialogProperties
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudRestoreFailure
import com.yehor.finora.designsystem.component.dialog.FinoraChoiceAlertContent
import com.yehor.finora.designsystem.component.dialog.FinoraDialogFrame
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme

/**
 * The copy from the Google backup is on the phone but could not be opened. Only its two buttons close it: a new account
 * would be the start of a copy that replaces this one.
 */
@Composable
internal fun CloudRestoreFailedDialog(failure: CloudRestoreFailure, onRetry: () -> Unit, onGiveUp: () -> Unit) {
    FinoraDialogFrame(onDismiss = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        CloudRestoreFailedContent(failure, onRetry, onGiveUp)
    }
}

@Composable
private fun CloudRestoreFailedContent(failure: CloudRestoreFailure, onRetry: () -> Unit, onGiveUp: () -> Unit) {
    val reason = stringResource(
        when (failure) {
            CloudRestoreFailure.NEWER_VERSION -> R.string.cloud_restore_failed_newer
            CloudRestoreFailure.NO_SPACE -> R.string.cloud_restore_failed_no_space
            CloudRestoreFailure.UNREADABLE -> R.string.cloud_restore_failed_unreadable
        },
    )
    FinoraChoiceAlertContent(
        title = stringResource(R.string.cloud_restore_failed_title),
        text = reason + "\n\n" + stringResource(R.string.cloud_restore_failed_kept),
        primaryLabel = stringResource(R.string.cloud_restore_retry),
        onPrimary = onRetry,
        secondaryLabel = stringResource(R.string.cloud_restore_give_up),
        onSecondary = onGiveUp,
        tertiaryLabel = null,
        onTertiary = {},
    )
}

@Composable
private fun CloudRestoreFailedPreview(dark: Boolean) = PreviewTheme(dark) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(FinoraSpacing.xxl)) { CloudRestoreFailedContent(CloudRestoreFailure.NEWER_VERSION, {}, {}) }
    }
}

@Preview(name = "Restore failed light", widthDp = 340)
@Composable
internal fun CloudRestoreFailedLightPreview() = CloudRestoreFailedPreview(dark = false)

@Preview(name = "Restore failed dark", widthDp = 340)
@Composable
private fun CloudRestoreFailedDarkPreview() = CloudRestoreFailedPreview(dark = true)
