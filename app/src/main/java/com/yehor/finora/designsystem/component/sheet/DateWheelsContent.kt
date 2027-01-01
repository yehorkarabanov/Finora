package com.yehor.finora.designsystem.component.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.input.DateWheels
import com.yehor.finora.designsystem.component.input.DateWheelsLogic
import com.yehor.finora.designsystem.component.input.DayTimeWheels
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * [DateTimeSheet] in a look with dots: day, hours and minutes on one line. "Calendar" turns the same wheels into day, month
 * and year, for a date that is far away.
 */
@Composable
internal fun DateTimeWheelsContent(
    date: LocalDate,
    time: LocalTime,
    maxDate: LocalDate,
    now: LocalDateTime,
    onConfirm: (LocalDate, LocalTime) -> Unit,
    startsInCalendar: Boolean = false,
) {
    var pickedDate by rememberSaveable(date, maxDate) { mutableStateOf(minOf(date, maxDate)) }
    var pickedTime by rememberSaveable(time) { mutableStateOf(time.truncatedTo(ChronoUnit.MINUTES)) }
    var calendar by rememberSaveable { mutableStateOf(startsInCalendar) }
    val locale = LocalConfiguration.current.locales[0]
    val today = now.toLocalDate()
    val latest = minOf(today, maxDate)
    val near = DateWheelsLogic.isNear(pickedDate, today) || pickedDate == latest
    val reduceMotion = rememberReduceMotion()
    val future = isInFuture(pickedDate, pickedTime, now)

    Column(Modifier.padding(bottom = FinoraSpacing.lg)) {
        SheetHeader(
            if (near && !calendar) stringResource(R.string.date_when) else DateWheelsLogic.weekday(pickedDate, locale),
            trailing = {
                when {
                    calendar -> SheetAction(stringResource(R.string.date_to_time), onClick = { calendar = false }, icon = AppIcons.Back)
                    near -> SheetAction(stringResource(R.string.date_calendar), onClick = { calendar = true }, icon = AppIcons.Calendar)
                    else -> SheetAction(stringResource(R.string.range_today), onClick = { pickedDate = latest })
                }
            },
        )
        AnimatedContent(calendar, Modifier.padding(top = FinoraSpacing.sm), transitionSpec = { FinoraMotion.fadeThrough(reduceMotion) }, label = "dateWheels") { inCalendar ->
            if (inCalendar) {
                DateWheels(pickedDate, maxDate, onDate = { pickedDate = it })
            } else {
                DayTimeWheels(pickedDate, pickedTime, today, maxDate, onDate = { pickedDate = it }, onTime = { pickedTime = it })
            }
        }
        PrimaryButton(
            stringResource(if (future) R.string.date_time_future else R.string.selector_done),
            onClick = { onConfirm(pickedDate, pickedTime) },
            enabled = !future,
            modifier = Modifier.padding(top = FinoraSpacing.lg),
        )
    }
}

/** What a sheet says about the day on its wheels: a [note] under them, and the words of the button. */
internal class DateAnswer(val note: String?, val confirm: String)

/**
 * [DateSheet] in a look with dots. The day of the week is the title; a screen reader hears [title] before it. With an [answer]
 * the line for its note is always there, so that nothing moves while the wheels turn.
 */
@Composable
internal fun DateWheelsContent(
    title: String,
    date: LocalDate,
    maxDate: LocalDate?,
    today: LocalDate,
    answer: (@Composable (LocalDate) -> DateAnswer)? = null,
    onConfirm: (LocalDate) -> Unit,
) {
    var picked by rememberSaveable(date, maxDate) { mutableStateOf(if (maxDate != null) minOf(date, maxDate) else date) }
    val latest = if (maxDate != null) minOf(today, maxDate) else today
    val weekday = DateWheelsLogic.weekday(picked, LocalConfiguration.current.locales[0])
    Column(Modifier.padding(bottom = FinoraSpacing.lg)) {
        SheetHeader(
            title,
            trailing = { if (picked != latest) SheetAction(stringResource(R.string.range_today), onClick = { picked = latest }) },
            titleContent = { Text(weekday, Modifier.clearAndSetSemantics { contentDescription = "$title, $weekday" }) },
        )
        DateWheels(picked, maxDate, onDate = { picked = it }, Modifier.padding(top = FinoraSpacing.sm))
        val says = answer?.invoke(picked)
        if (says != null) {
            Text(
                says.note.orEmpty(),
                Modifier.fillMaxWidth().padding(top = FinoraSpacing.md).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        PrimaryButton(says?.confirm ?: stringResource(R.string.selector_done), onClick = { onConfirm(picked) }, modifier = Modifier.padding(top = if (says != null) FinoraSpacing.md else FinoraSpacing.lg))
    }
}
