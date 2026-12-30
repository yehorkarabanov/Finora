package com.yehor.finora.ui.navigation

import java.time.LocalDate
import java.time.Instant
import com.yehor.finora.data.repo.AnalyticsClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.cloudbackup.CloudRestoreFailure
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.ui.payments.PaymentLinks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the shell itself shows: the result of a restore, read once after the restart (design 6.5, Outcome), and counts. */
@HiltViewModel
class ShellViewModel @Inject constructor(
    backupRepository: BackupRepository,
    events: EventRepository,
    accounts: AccountRepository,
    transactions: TransactionRepository,
    links: PaymentLinks,
    clock: AnalyticsClock,
    private val cloudBackup: CloudBackup,
) : ViewModel() {
    /** Payments to open, from taps on their notifications. */
    val openedPayments: Flow<PaymentSuggestion> = links.opened

    val restoreOutcome: ImportOutcome? = backupRepository.consumeOutcome()

    /** Events with something left to split, for the count on their tile. */
    val openEvents: StateFlow<Int> = events.observeAll().map { list -> list.count { it.isOpen } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** One active account is enough for a transfer: the other side may be a new person. */
    val canTransfer: StateFlow<Boolean> = accounts.observeAll().map { list -> list.any { it.account.status == AccountStatus.ACTIVE } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** What "Repeat last" would write again, or null when there is nothing to repeat. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lastOperation: StateFlow<TransactionItem?> = transactions.observeLastRepeatable()
        .flatMapLatest { source -> source?.let { transactions.observeTransaction(it.operationId) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The day it is, for the months that "This month" and "Last month" name. */
    val today: StateFlow<LocalDate> = clock.days()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).toLocalDate())

    private val _cloudFailure = MutableStateFlow(cloudBackup.restoreFailure())

    /** Why the Google backup is not in the app, until the user decides what to do about it. */
    val cloudFailure: StateFlow<CloudRestoreFailure?> = _cloudFailure.asStateFlow()

    fun retryCloudRestore() = cloudBackup.retryRestore()

    fun startWithoutCloudBackup() {
        cloudBackup.giveUpRestore()
        _cloudFailure.value = null
    }
}
