package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.input.CalendarMode
import com.yehor.finora.designsystem.component.input.CalendarPicker
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import java.time.LocalDate

/** Single-date picker in a bottom sheet. The caller dismisses the sheet in [onConfirm]. */
@Composable
fun DateSheet(
    title: String,
    date: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxDate: LocalDate? = null,
) {
    FinoraSheet(onDismiss = onDismiss, modifier = modifier) {
        if (hasDots()) {
            Column(Modifier.verticalScroll(rememberScrollState())) { DateWheelsContent(title, date, maxDate, remember { LocalDate.now() }, onConfirm = onConfirm) }
            return@FinoraSheet
        }
        var picked by rememberSaveable(date, maxDate) {
            mutableStateOf(if (maxDate != null && date.isAfter(maxDate)) maxDate else date)
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetHeader(title)
            CalendarPicker(
                mode = CalendarMode.Single(picked),
                onChange = { (it as? CalendarMode.Single)?.let { single -> picked = single.date } },
                maxDate = maxDate,
            )
            Spacer(Modifier.height(FinoraSpacing.lg))
            PrimaryButton(stringResource(R.string.action_confirm), onClick = { onConfirm(picked) })
            Spacer(Modifier.height(FinoraSpacing.lg))
        }
    }
}
