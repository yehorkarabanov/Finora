package com.yehor.finora.ui.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.designsystem.component.input.DayMarks
import com.yehor.finora.designsystem.component.input.WEAKEST_MARK
import com.yehor.finora.designsystem.component.input.dayMark
import com.yehor.finora.domain.analytics.Cell
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What a calendar shows under its days: how much was spent, against the most expensive day of the month. */
@HiltViewModel
class DayMarksViewModel @Inject constructor(private val spending: SpendingDays) : ViewModel() {
    fun marks(month: YearMonth): Flow<Map<LocalDate, Float>> = spending.observe(month).map { dayMarksOf(month, it) }
}

/** The strength of each day that has a dot; [cells] are the days of [month]. What has no rate was spent too: the weakest dot. */
internal fun dayMarksOf(month: YearMonth, cells: List<Cell>): Map<LocalDate, Float> {
    val largest = cells.maxOf { it.exactMinor() ?: 0L }
    return cells.mapIndexedNotNull { index, cell ->
        val mark = if (cell.partial) WEAKEST_MARK else dayMark(cell.exactMinor() ?: 0L, largest)
        if (mark > 0f) month.atDay(index + 1) to mark else null
    }.toMap()
}

/** The marks for every calendar of the app. A month is read when a calendar shows it. */
@Composable
internal fun rememberDayMarks(viewModel: DayMarksViewModel = hiltViewModel()): DayMarks = remember(viewModel) {
    DayMarks { month ->
        val marks by remember(month) { viewModel.marks(month) }.collectAsStateWithLifecycle(emptyMap())
        marks
    }
}
