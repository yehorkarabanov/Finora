package com.yehor.finora.ui.common

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.sheet.DateSheet
import com.yehor.finora.designsystem.component.sheet.DateTimeSheet
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Short time formatter that follows the system 12/24-hour setting, not just the locale. */
@Composable
fun rememberTimeFormatter(): DateTimeFormatter {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    return remember(locale, is24) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24) "Hm" else "hm"), locale)
    }
}

@Composable
fun DateField(
    date: LocalDate?,
    onDateChange: (LocalDate) -> Unit,
    maxDate: LocalDate,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.transaction_form_date),
    /** The month the picker opens on while [date] is empty. */
    emptyPickerDate: LocalDate = maxDate,
) {
    var showSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)).orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showSheet = true },
        )
    }

    if (showSheet) {
        DateSheet(
            title = label,
            date = date ?: emptyPickerDate,
            maxDate = maxDate,
            onDismiss = { showSheet = false },
            onConfirm = {
                onDateChange(it)
                showSheet = false
            },
        )
    }
}

/** Date and time sheet; [onPicked] receives the chosen date and time together. */
@Composable
fun DateTimePickerFlow(
    open: Boolean,
    date: LocalDate,
    time: LocalTime,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onPicked: (LocalDate, LocalTime) -> Unit,
) {
    if (open) DateTimeSheet(date, time, maxDate, onConfirm = onPicked, onDismiss = onDismiss)
}
