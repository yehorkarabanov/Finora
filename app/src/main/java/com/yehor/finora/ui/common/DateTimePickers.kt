package com.yehor.finora.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.yehor.finora.designsystem.component.sheet.DateTimeSheet
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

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
