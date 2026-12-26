package com.yehor.finora.ui.navigation

import androidx.lifecycle.ViewModel
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.cloudbackup.CloudRestoreFailure
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.ui.payments.PaymentLinks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Reads the result of a restore once, on the first screen after the restart (design 6.5, Outcome). */
@HiltViewModel
class ShellViewModel @Inject constructor(
    backupRepository: BackupRepository,
    links: PaymentLinks,
    private val cloudBackup: CloudBackup,
) : ViewModel() {
    /** Payments to open, from taps on their notifications. */
    val openedPayments: Flow<PaymentSuggestion> = links.opened

    val restoreOutcome: ImportOutcome? = backupRepository.consumeOutcome()

    private val _cloudFailure = MutableStateFlow(cloudBackup.restoreFailure())

    /** Why the Google backup is not in the app, until the user decides what to do about it. */
    val cloudFailure: StateFlow<CloudRestoreFailure?> = _cloudFailure.asStateFlow()

    fun retryCloudRestore() = cloudBackup.retryRestore()

    fun startWithoutCloudBackup() {
        cloudBackup.giveUpRestore()
        _cloudFailure.value = null
    }
}
