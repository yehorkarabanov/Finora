package com.yehor.finora.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.domain.dataio.ImportOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the shell itself shows: the result of a restore, read once after the restart (design 6.5, Outcome), and counts. */
@HiltViewModel
class ShellViewModel @Inject constructor(
    backupRepository: BackupRepository,
    events: EventRepository,
) : ViewModel() {
    val restoreOutcome: ImportOutcome? = backupRepository.consumeOutcome()

    /** Events with something left to split, for the count on their tile. */
    val openEvents: StateFlow<Int> = events.observeAll().map { list -> list.count { it.isOpen } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
