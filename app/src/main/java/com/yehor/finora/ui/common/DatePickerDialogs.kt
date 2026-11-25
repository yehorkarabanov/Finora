package com.yehor.finora.ui.common

import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.theme.finance

/** Obsidian colors shared by every date picker: raised container, mint selection and "today" ring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun obsidianDatePickerColors(container: Color = MaterialTheme.colorScheme.surfaceContainer): DatePickerColors {
    val scheme = MaterialTheme.colorScheme
    return DatePickerDefaults.colors(
        containerColor = container,
        selectedDayContainerColor = scheme.primaryContainer,
        selectedDayContentColor = MaterialTheme.finance.onMint,
        todayContentColor = scheme.primary,
        todayDateBorderColor = scheme.primary,
        selectedYearContainerColor = scheme.primaryContainer,
        selectedYearContentColor = MaterialTheme.finance.onMint,
        dayInSelectionRangeContainerColor = scheme.primary.copy(alpha = 0.16f),
        dayInSelectionRangeContentColor = scheme.onSurface,
    )
}
