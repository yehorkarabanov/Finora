package com.yehor.finora.ui.data

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.BuildConfig
import com.yehor.finora.data.dataio.BackupException
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.di.DefaultDispatcher
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.ImportProblem
import com.yehor.finora.domain.dataio.StagingResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ExportState {
    data object Idle : ExportState
    data object Exporting : ExportState
    data class Done(val fileName: String, val sizeBytes: Long) : ExportState
    data class Failed(val message: String) : ExportState
}

sealed interface RestoreState {
    data object Idle : RestoreState
    data class Validating(val step: String) : RestoreState
    data class Rejected(
        val failure: ImportFailure,
        val problems: List<ImportProblem>,
        val totalProblems: Int,
    ) : RestoreState
    data class Preview(
        val ready: StagingResult.Ready,
        val currentSummary: DataSummary?,
        val backedUpFirst: Boolean = false,
    ) : RestoreState
    data object Restarting : RestoreState
}

/**
 * "Delete all data" asks twice: a first dialog whose Delete stays disabled for [WIPE_WAIT_SECONDS],
 * then a final "Are you sure?" without a timer. Only the second confirm deletes anything.
 */
sealed interface WipeState {
    data object Idle : WipeState
    /** First dialog; Delete is enabled once [secondsLeft] reaches 0. */
    data class Warning(val secondsLeft: Int) : WipeState
    data object FinalConfirm : WipeState
    data object Wiping : WipeState
    data object Failed : WipeState
}

data class DataUiState(
    val summary: DataSummary? = null,
    /** Income and expenses of each month; null until [DataViewModel.loadMonths] has read them. */
    val months: List<MonthCount>? = null,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val isBusy: Boolean = false,
    val exportState: ExportState = ExportState.Idle,
    val restoreState: RestoreState = RestoreState.Idle,
    val wipeState: WipeState = WipeState.Idle,
)

@HiltViewModel
class DataViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _state = MutableStateFlow(DataUiState())
    val state: StateFlow<DataUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var wipeJob: Job? = null

    private var monthsJob: Job? = null

    init {
        viewModelScope.launch {
            val summary = try {
                backupRepository.getLiveSummary()
            } catch (_: Exception) {
                null
            }
            _state.update { it.copy(summary = summary) }
        }
    }

    /** Reads the months the first time they are shown: it goes through the operations of two years, and only the figures in dots draw them. */
    fun loadMonths() {
        if (monthsJob != null) return
        monthsJob = viewModelScope.launch {
            val months = withContext(dispatcher) {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val from = today.withDayOfMonth(1).minusMonths(MONTHS_SHOWN - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
                runCatching { operationsByMonth(backupRepository.getOperationTimes(from), today, zone) }.getOrDefault(emptyList())
            }
            _state.update { it.copy(months = months) }
        }
    }

    fun exportBackup(destination: Uri, fileName: String) {
        if (_state.value.isBusy) return
        activeJob = viewModelScope.launch {
            _state.update { it.copy(isBusy = true, exportState = ExportState.Exporting) }
            val result = backupRepository.exportBackup(destination, fileName)
            _state.update {
                it.copy(
                    isBusy = false,
                    exportState = result.fold(
                        onSuccess = { res -> ExportState.Done(res.fileName, res.sizeBytes) },
                        onFailure = { err -> ExportState.Failed(err.message ?: "Unknown error") },
                    ),
                )
            }
        }
    }

    fun dismissExportResult() {
        _state.update { it.copy(exportState = ExportState.Idle) }
    }

    fun stageRestore(source: Uri) {
        if (_state.value.isBusy) return
        activeJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    restoreState = RestoreState.Validating("Copying"),
                )
            }

            val stagingResult = backupRepository.stageBackup(
                source = source,
                onProgress = { step ->
                    _state.update { it.copy(restoreState = RestoreState.Validating(step)) }
                },
            )

            when (stagingResult) {
                is StagingResult.Ready -> {
                    val current = try {
                        backupRepository.getLiveSummary()
                    } catch (_: Exception) {
                        null
                    }
                    _state.update {
                        it.copy(
                            isBusy = false,
                            restoreState = RestoreState.Preview(
                                ready = stagingResult,
                                currentSummary = current,
                            ),
                        )
                    }
                }
                is StagingResult.Rejected -> {
                    _state.update {
                        it.copy(
                            isBusy = false,
                            restoreState = RestoreState.Rejected(
                                failure = stagingResult.failure,
                                problems = stagingResult.problems,
                                totalProblems = stagingResult.totalProblems,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun cancelRestore() {
        activeJob?.cancel()
        _state.update { it.copy(isBusy = false, restoreState = RestoreState.Idle) }
    }

    fun backUpCurrentFirst(destination: Uri, fileName: String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true) }
            val res = backupRepository.exportBackup(destination, fileName)
            _state.update { current ->
                val updatedRestoreState = (current.restoreState as? RestoreState.Preview)?.copy(backedUpFirst = res.isSuccess)
                    ?: current.restoreState
                current.copy(
                    isBusy = false,
                    restoreState = updatedRestoreState,
                    exportState = if (res.isSuccess) ExportState.Done(fileName, 0L) else ExportState.Failed(res.exceptionOrNull()?.message ?: "Backup failed"),
                )
            }
        }
    }

    fun requestWipe() {
        if (_state.value.isBusy || _state.value.wipeState != WipeState.Idle) return
        wipeJob = viewModelScope.launch {
            for (left in WIPE_WAIT_SECONDS downTo 1) {
                _state.update { it.copy(wipeState = WipeState.Warning(left)) }
                delay(1_000)
            }
            _state.update { it.copy(wipeState = WipeState.Warning(0)) }
        }
    }

    /** First dialog's Delete: ignored until the wait is over. */
    fun continueWipe() {
        if (_state.value.wipeState != WipeState.Warning(0)) return
        _state.update { it.copy(wipeState = WipeState.FinalConfirm) }
    }

    /** Second dialog's Delete: nothing is deleted before this. */
    fun confirmWipe() {
        if (_state.value.wipeState != WipeState.FinalConfirm) return
        _state.update { it.copy(isBusy = true, wipeState = WipeState.Wiping) }
        wipeJob = viewModelScope.launch {
            backupRepository.wipeAllData().onFailure {
                _state.update { it.copy(isBusy = false, wipeState = WipeState.Failed) }
            }
        }
    }

    /** Cancel on either dialog, or acknowledging a failure. Too late once wiping has started. */
    fun dismissWipe() {
        if (_state.value.wipeState == WipeState.Wiping) return
        wipeJob?.cancel()
        _state.update { it.copy(wipeState = WipeState.Idle) }
    }

    fun confirmRestore() {
        val ready = (_state.value.restoreState as? RestoreState.Preview)?.ready ?: return
        _state.update { it.copy(isBusy = true, restoreState = RestoreState.Restarting) }
        viewModelScope.launch {
            backupRepository.commitBackup(ready).onFailure { err ->
                val failure = (err as? BackupException)?.failure ?: ImportFailure.UNREADABLE
                _state.update {
                    it.copy(
                        isBusy = false,
                        restoreState = RestoreState.Rejected(failure, emptyList(), 0),
                    )
                }
            }
        }
    }
}

const val WIPE_WAIT_SECONDS = 10
