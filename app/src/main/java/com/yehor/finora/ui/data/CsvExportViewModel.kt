package com.yehor.finora.ui.data

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.ui.navigation.DataCsv
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

data class CsvExportUiState(
    val filter: TransactionFilter = TransactionFilter(),
    val summary: ExportSummary = ExportSummary.EMPTY,
    val isBusy: Boolean = false,
    val exportResult: CsvExportResult? = null,
    val errorMessage: String? = null,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val tagUsage: Map<Long, Int> = emptyMap(),
)

@HiltViewModel(assistedFactory = CsvExportViewModel.Factory::class)
class CsvExportViewModel @AssistedInject constructor(
    @Assisted route: DataCsv,
    private val transactionRepository: TransactionRepository,
    private val backupRepository: BackupRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<DataCsv, CsvExportViewModel>

    private val initialFilter: TransactionFilter = FilterCodec.decode(route.filter)

    private val _state = MutableStateFlow(CsvExportUiState(filter = initialFilter))
    val state: StateFlow<CsvExportUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAll(),
                categoryRepository.observeAll(),
                tagRepository.observeAllWithUsage(),
            ) { accs, cats, tags ->
                Triple(accs.map { it.account }, cats, tags)
            }.collect { (accs, cats, tags) ->
                _state.update {
                    it.copy(
                        accounts = accs,
                        categories = cats,
                        tags = tags.map { t -> t.tag },
                        tagUsage = tags.associate { t -> t.tag.id to t.usageCount },
                    )
                }
            }
        }
        recalculateSummary(initialFilter)
    }

    fun onFilterChange(newFilter: TransactionFilter) {
        if (_state.value.isBusy) return
        _state.update { it.copy(filter = newFilter, exportResult = null, errorMessage = null) }
        recalculateSummary(newFilter)
    }

    private var summaryJob: Job? = null

    private fun recalculateSummary(filter: TransactionFilter) {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            val summary = try {
                transactionRepository.exportSummary(filter)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ExportSummary.EMPTY
            }
            _state.update { if (it.filter == filter) it.copy(summary = summary) else it }
        }
    }

    fun exportCsv(destination: Uri, fileName: String, zone: ZoneId = ZoneId.systemDefault()) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, exportResult = null) }
            val res = backupRepository.exportCsv(_state.value.filter, destination, fileName, zone)
            _state.update {
                it.copy(
                    isBusy = false,
                    exportResult = res.getOrNull(),
                    errorMessage = res.exceptionOrNull()?.message,
                )
            }
        }
    }
}
