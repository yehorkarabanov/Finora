package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

private val Hours = (0..23).map { "%02d".format(it) }
private val Minutes = (0..59).map { "%02d".format(it) }

/** 24-hour time wheels: hours "00".."23", minutes "00".."59" in one selection band. */
@Composable
fun TimeWheel(
    hour: Int,
    minute: Int,
    onChange: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    WheelGroup(modifier) { TimeWheels(hour, minute, onChange) }
}

/** The two wheels of [TimeWheel], for a line that has more of them. */
@Composable
internal fun RowScope.TimeWheels(hour: Int, minute: Int, onChange: (hour: Int, minute: Int) -> Unit) {
    Wheel(
        items = Hours,
        selected = hour,
        onSelect = { onChange(it, minute) },
        modifier = Modifier.weight(1f),
        contentDescription = stringResource(R.string.time_wheel_hours),
        dots = FigureSize.Card,
    )
    Text(
        ":",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
    )
    Wheel(
        items = Minutes,
        selected = minute,
        onSelect = { onChange(hour, it) },
        modifier = Modifier.weight(1f),
        contentDescription = stringResource(R.string.time_wheel_minutes),
        dots = FigureSize.Card,
    )
}
