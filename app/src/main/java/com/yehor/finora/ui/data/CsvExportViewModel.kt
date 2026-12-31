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
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.FilterScope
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
import java.time.LocalDate
import java.time.ZoneId

data class CsvExportUiState(
    val filter: TransactionFilter = TransactionFilter(),
    val summary: ExportSummary = ExportSummary.EMPTY,
    /** False until the first [summary] is there; later the old one stays until the next is known. */
    val isCounted: Boolean = false,
    val isBusy: Boolean = false,
    val exportResult: CsvExportResult? = null,
    val errorMessage: String? = null,
    val accounts: List<Account> = emptyList(),
    /** How the account filter draws [accounts]. */
    val accountLayout: AccountLayout = AccountLayout(),
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val tagUsage: Map<Long, Int> = emptyMap(),
    /**
     * False until accounts, categories and tags have first emitted. Until then a filter id with no match in the
     * lists may just not be loaded yet, so the rows must not read "All …"; after it, [filter] holds only ids that exist.
     */
    val listsLoaded: Boolean = false,
    /** Date of the first transaction, the earliest year the date filter wheels offer. Null without data. */
    val firstDate: LocalDate? = null,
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

    // Declared before init: a later `= null` initializer would overwrite the job init launches.
    private var summaryJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAll(),
                categoryRepository.observeAll(),
                tagRepository.observeAllWithUsage(),
            ) { accs, cats, tags ->
                Triple(accs.map { it.account }, cats, tags)
            }.collect { (accs, cats, tags) ->
                // Drop ids of deleted (or never existing) accounts, categories and tags, so the rows and the
                // summary describe the same export the file will contain.
                var pruned: TransactionFilter? = null
                _state.update {
                    val filter = FilterScope.pruneMissing(
                        filter = it.filter,
                        existingAccountIds = accs.map { a -> a.id }.toSet(),
                        existingCategoryIds = cats.map { c -> c.id }.toSet(),
                        existingTagIds = tags.map { t -> t.tag.id }.toSet(),
                    )
                    pruned = filter.takeIf { f -> f != it.filter }
                    it.copy(
                        filter = filter,
                        accounts = accs,
                        categories = cats,
                        tags = tags.map { t -> t.tag },
                        tagUsage = tags.associate { t -> t.tag.id to t.usageCount },
                        listsLoaded = true,
                    )
                }
                pruned?.let { recalculateSummary(it) }
            }
        }
        viewModelScope.launch {
            accountRepository.observeLayout().collect { layout -> _state.update { it.copy(accountLayout = layout) } }
        }
        viewModelScope.launch {
            transactionRepository.observeFirstDate().collect { d -> _state.update { it.copy(firstDate = d) } }
        }
        recalculateSummary(initialFilter)
    }

    fun onFilterChange(newFilter: TransactionFilter) {
        if (_state.value.isBusy) return
        _state.update { it.copy(filter = newFilter, exportResult = null, errorMessage = null) }
        recalculateSummary(newFilter)
    }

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
            _state.update { if (it.filter == filter) it.copy(summary = summary, isCounted = true) else it }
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
