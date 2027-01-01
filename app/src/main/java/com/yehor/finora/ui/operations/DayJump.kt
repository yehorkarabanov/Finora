package com.yehor.finora.ui.operations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import android.text.format.DateFormat
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.sheet.DateAnswer
import com.yehor.finora.designsystem.component.sheet.DateWheelsContent
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

/** The day to show for a chosen [day]: itself, or the nearest one with something on it, of two as near the earlier. */
internal fun nearestDay(day: LocalDate, lastBefore: LocalDate?, firstFrom: LocalDate?): LocalDate? = when {
    lastBefore == null || firstFrom == null -> firstFrom ?: lastBefore
    ChronoUnit.DAYS.between(lastBefore, day) <= ChronoUnit.DAYS.between(day, firstFrom) -> lastBefore
    else -> firstFrom
}

/** "12 December", with the year when it is not the one of [today]. */
internal fun dayName(day: LocalDate, today: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (day.year == today.year) "MMMMd" else "yMMMMd"), locale).format(day)

/**
 * Takes the list to a day, from [date] on. [nearest] is the day the list would show for a chosen one: when that is another, the
 * sheet says that there is nothing on the chosen day, and the button names the other.
 */
@Composable
internal fun DayJumpSheet(date: LocalDate, nearest: suspend (LocalDate) -> LocalDate?, onJump: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<Pair<LocalDate, LocalDate?>?>(null) }
    FinoraSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            DayJumpContent(date, onConfirm = { picked -> scope.launch { nearest(picked)?.let(onJump) } }) { picked ->
                LaunchedEffect(picked) { found = picked to nearest(picked) }
                found?.takeIf { it.first == picked }?.second
            }
        }
    }
}

@Composable
private fun DayJumpContent(date: LocalDate, onConfirm: (LocalDate) -> Unit, shown: @Composable (LocalDate) -> LocalDate?) {
    val today = remember { LocalDate.now() }
    val locale = LocalConfiguration.current.locales[0]
    DateWheelsContent(
        stringResource(R.string.transactions_jump), date, maxDate = null, today,
        answer = { picked ->
            val other = shown(picked)?.takeIf { it != picked }
            DateAnswer(
                note = other?.let { stringResource(R.string.transactions_jump_nothing, dayName(picked, today, locale)) },
                confirm = other?.let { stringResource(R.string.transactions_jump_to, dayName(it, today, locale)) } ?: stringResource(R.string.transactions_jump_show),
            )
        },
        onConfirm = onConfirm,
    )
}

@Preview
@Composable
internal fun DayJumpPreview() = DotsSheetPreview(dark = true) { DayJumpContent(LocalDate.of(2026, 12, 14), {}) { it.minusDays(2) } }

@Preview
@Composable
private fun DayJumpLightPreview() = DotsSheetPreview(dark = false) { DayJumpContent(LocalDate.of(2026, 12, 14), {}) { it } }
