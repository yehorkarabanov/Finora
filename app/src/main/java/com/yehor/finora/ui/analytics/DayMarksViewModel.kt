package com.yehor.finora.ui.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.designsystem.component.input.DayMarks
import com.yehor.finora.designsystem.component.input.dayMark
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What a calendar shows under its days: how much was spent, against the most expensive day of the month. */
@HiltViewModel
class DayMarksViewModel @Inject constructor(private val spending: SpendingDays) : ViewModel() {
    fun marks(month: YearMonth): Flow<Map<LocalDate, Float>> = spending.observe(month).map { cells ->
        val spent = cells.map { it.exactMinor() ?: 0L }
        val largest = spent.max()
        spent.mapIndexedNotNull { index, amount -> dayMark(amount, largest).takeIf { it > 0f }?.let { month.atDay(index + 1) to it } }.toMap()
    }
}

/** The marks for every calendar of the app. A month is read when a calendar shows it. */
@Composable
internal fun rememberDayMarks(viewModel: DayMarksViewModel = hiltViewModel()): DayMarks = remember(viewModel) {
    DayMarks { month ->
        val marks by remember(month) { viewModel.marks(month) }.collectAsStateWithLifecycle(emptyMap())
        marks
    }
}
