package com.yehor.finora.designsystem.component.sheet

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class DateTimeSheetTest {
    @get:Rule val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]
    private val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)

    @Test
    fun futureTimeBlocksConfirm() {
        val today = LocalDate.of(2026, 11, 25)
        val yesterday = today.minusDays(1)
        var confirmed: Pair<LocalDate, LocalTime>? = null
        rule.setContent {
            PreviewTheme(false) {
                DateTimeContent(
                    date = today,
                    time = LocalTime.of(23, 59),
                    maxDate = today,
                    now = LocalDateTime.of(2026, 11, 25, 14, 0),
                    onConfirm = { d, t -> confirmed = d to t },
                )
            }
        }
        rule.onNodeWithText(context.getString(R.string.date_time_future)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(yesterday.format(formatter)).performClick()
        rule.waitForIdle()
        val set = rule.onNodeWithText("23:59", substring = true)
        set.assertIsEnabled()
        set.performClick()
        assertEquals(yesterday to LocalTime.of(23, 59), confirmed)
    }
}
