package com.yehor.finora.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.dialog.FinoraAlert

/**
 * Decides whether a closing editor may leave at once. A clean form closes; a form with unsaved
 * changes shows the "Leave without saving?" question instead, and stays open until the user
 * answers it.
 */
@Stable
class CloseGuard(private val dialog: MutableState<Boolean>) {

    val dialogVisible: Boolean
        get() = dialog.value

    /** True when the caller may close now; false when the question is shown instead. */
    fun request(hasUnsavedChanges: Boolean): Boolean {
        if (!hasUnsavedChanges) return true
        dialog.value = true
        return false
    }

    /** The user chose to keep editing: hide the question and keep the form open. */
    fun keepEditing() {
        dialog.value = false
    }

    /** The user chose to drop their changes: hide the question, then close. */
    fun discard(onClose: () -> Unit) {
        dialog.value = false
        onClose()
    }
}

/** A [CloseGuard] whose question survives configuration changes such as rotation. */
@Composable
fun rememberCloseGuard(): CloseGuard {
    val dialog = rememberSaveable { mutableStateOf(false) }
    return remember(dialog) { CloseGuard(dialog) }
}

/** The "Leave without saving?" question, shown while [guard] holds it. */
@Composable
fun DiscardChangesAlert(guard: CloseGuard, onDiscard: () -> Unit) {
    if (!guard.dialogVisible) return
    FinoraAlert(
        title = stringResource(R.string.editor_discard_title),
        onConfirm = { guard.discard(onDiscard) },
        onDismiss = { guard.keepEditing() },
        confirmLabel = stringResource(R.string.editor_discard_confirm),
        dismissLabel = stringResource(R.string.editor_discard_keep),
        destructive = true,
    )
}
