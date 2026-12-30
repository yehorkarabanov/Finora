package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.input.CalendarMode
import com.yehor.finora.designsystem.component.input.CalendarPicker
import com.yehor.finora.designsystem.component.input.TimeWheel
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

/** True when date+time is after [now] (minute precision). */
internal fun isInFuture(date: LocalDate, time: LocalTime, now: LocalDateTime): Boolean =
    LocalDateTime.of(date, time).truncatedTo(ChronoUnit.MINUTES)
        .isAfter(now.truncatedTo(ChronoUnit.MINUTES))

/** Date + time picker for a transaction in a bottom sheet. The caller dismisses the sheet in [onConfirm]. */
@Composable
fun DateTimeSheet(
    date: LocalDate,
    time: LocalTime,
    maxDate: LocalDate,
    onConfirm: (LocalDate, LocalTime) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FinoraSheet(onDismiss = onDismiss, modifier = modifier) {
        // Ticks on each minute boundary, so "Now" and the future check follow the clock while the sheet is open.
        val now by produceState(LocalDateTime.now()) {
            while (true) {
                val current = LocalDateTime.now()
                value = current
                delay(Duration.between(current, current.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)).toMillis() + 1)
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) { DateTimeContent(date, time, maxDate, now, onConfirm) }
    }
}

/** Body of [DateTimeSheet] without the modal window, for the catalog and tests. */
@Composable
internal fun DateTimeContent(
    date: LocalDate,
    time: LocalTime,
    maxDate: LocalDate,
    now: LocalDateTime,
    onConfirm: (LocalDate, LocalTime) -> Unit,
) {
    if (hasDots()) {
        DateTimeWheelsContent(date, time, maxDate, now, onConfirm)
        return
    }
    var pickedDate by rememberSaveable(date, maxDate) { mutableStateOf(if (date.isAfter(maxDate)) maxDate else date) }
    var pickedTime by rememberSaveable(time) { mutableStateOf(time.truncatedTo(ChronoUnit.MINUTES)) }
    val locale = LocalConfiguration.current.locales[0]
    val pattern = if (pickedDate.year == now.year) "d MMM, HH:mm" else "d MMM yyyy, HH:mm"
    val summary = remember(pickedDate, pickedTime, pattern, locale) {
        LocalDateTime.of(pickedDate, pickedTime).format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val future = isInFuture(pickedDate, pickedTime, now)

    Column {
        SheetHeader(
            stringResource(R.string.transaction_form_date_time),
            trailing = {
                TextAction(stringResource(R.string.date_time_now), onClick = {
                    pickedDate = if (now.toLocalDate().isAfter(maxDate)) maxDate else now.toLocalDate()
                    pickedTime = now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                })
            },
        )
        CalendarPicker(
            mode = CalendarMode.Single(pickedDate),
            onChange = { (it as? CalendarMode.Single)?.let { single -> pickedDate = single.date } },
            maxDate = maxDate,
            today = now.toLocalDate(),
        )
        Spacer(Modifier.height(FinoraSpacing.md))
        TimeWheel(
            hour = pickedTime.hour,
            minute = pickedTime.minute,
            onChange = { h, m -> pickedTime = LocalTime.of(h, m) },
        )
        Spacer(Modifier.height(FinoraSpacing.lg))
        PrimaryButton(
            text = if (future) stringResource(R.string.date_time_future) else stringResource(R.string.date_time_set, summary),
            onClick = { onConfirm(pickedDate, pickedTime) },
            enabled = !future,
        )
        Spacer(Modifier.height(FinoraSpacing.lg))
    }
}
