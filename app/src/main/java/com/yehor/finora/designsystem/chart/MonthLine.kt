package com.yehor.finora.designsystem.chart

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.nothing.chart.MonthDots
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** A dot for every day of [day]'s month, [day] red; those before [today] are pale. Read as a whole, by its [description], or not at all when that is empty. */
@Composable
fun MonthLine(day: LocalDate, description: String, modifier: Modifier = Modifier, today: LocalDate = LocalDate.now()) {
    val scheme = MaterialTheme.colorScheme
    val month = YearMonth.from(day)
    Column(modifier.fillMaxWidth().clearAndSetSemantics { if (description.isNotEmpty()) contentDescription = description }) {
        MonthDots(day, today)
        val locale = LocalConfiguration.current.locales[0]
        val format = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale) }
        Row(Modifier.fillMaxWidth().padding(top = FinoraSpacing.xs), Arrangement.SpaceBetween) {
            listOf(month.atDay(1), month.atEndOfMonth()).forEach {
                Text(it.format(format), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A [day] to come, on a card: [title], how far it is ([note]) and its place in its month. A look without dots has [row], the
 * same in one line.
 */
@Composable
fun DayToCome(title: String, note: String, day: LocalDate, today: LocalDate, modifier: Modifier = Modifier, row: @Composable () -> Unit) {
    if (!hasDots()) {
        row()
        return
    }
    GroupedCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(FinoraSpacing.lg)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.md)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MonthLine(day, description = "", Modifier.padding(top = FinoraSpacing.md), today)
        }
    }
}
