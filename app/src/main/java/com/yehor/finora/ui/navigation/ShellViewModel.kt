package com.yehor.finora.ui.navigation

import androidx.lifecycle.ViewModel
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.ui.payments.PaymentLinks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Reads the result of a restore once, on the first screen after the restart (design 6.5, Outcome). */
@HiltViewModel
class ShellViewModel @Inject constructor(
    backupRepository: BackupRepository,
    links: PaymentLinks,
) : ViewModel() {
    /** Payments to open, from taps on their notifications. */
    val openedPayments: Flow<PaymentSuggestion> = links.opened

    val restoreOutcome: ImportOutcome? = backupRepository.consumeOutcome()
}
