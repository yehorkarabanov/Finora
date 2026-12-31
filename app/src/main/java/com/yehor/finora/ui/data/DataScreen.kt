package com.yehor.finora.ui.data

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.icon.AppIcons

@Composable
fun DataScreen(
    onBack: () -> Unit,
    onOpenCsvExport: () -> Unit,
    viewModel: DataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val files = rememberBackupFiles(viewModel)

    DataContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onBackup = files.save,
        onRestore = files.bringBack,
        onOpenCsvExport = onOpenCsvExport,
        onDeleteAll = viewModel::requestWipe,
        onShowMonths = viewModel::loadMonths,
        cloudBackupSection = { CloudBackupSection(asTile = it) },
    )

    when (val wipe = state.wipeState) {
        is WipeState.Warning -> FinoraAlert(
            title = stringResource(R.string.data_wipe_confirm_title),
            text = stringResource(R.string.data_wipe_confirm_text),
            confirmLabel = if (wipe.secondsLeft > 0) {
                stringResource(R.string.data_wipe_wait_action, wipe.secondsLeft)
            } else {
                stringResource(R.string.action_delete)
            },
            confirmEnabled = wipe.secondsLeft == 0,
            onConfirm = viewModel::continueWipe,
            onDismiss = viewModel::dismissWipe,
            destructive = true,
            icon = AppIcons.Delete,
        )
        WipeState.FinalConfirm -> FinoraAlert(
            title = stringResource(R.string.data_wipe_final_title),
            text = stringResource(R.string.data_wipe_final_text),
            confirmLabel = stringResource(R.string.data_wipe_confirm_action),
            onConfirm = viewModel::confirmWipe,
            onDismiss = viewModel::dismissWipe,
            destructive = true,
        )
        WipeState.Wiping -> RestoreProgressDialog(
            title = stringResource(R.string.data_wipe_wiping),
            note = stringResource(R.string.data_wipe_wiping_note),
            onCancel = null,
        )
        WipeState.Failed -> {
            val message = stringResource(R.string.data_wipe_failed)
            LaunchedEffect(Unit) {
                viewModel.dismissWipe()
                snackbarHostState.showSnackbar(message)
            }
        }
        WipeState.Idle -> Unit
    }

    RestoreSteps(state.restoreState, files, viewModel)
}
