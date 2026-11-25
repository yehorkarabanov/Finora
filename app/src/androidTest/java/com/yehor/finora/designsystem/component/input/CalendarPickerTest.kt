package com.yehor.finora.designsystem.component.input

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

class CalendarPickerTest {
    @get:Rule val rule = createComposeRule()

    private val locale = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]
    private val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    private val maxDate = LocalDate.of(2026, 11, 25)

    private fun nov(day: Int) = LocalDate.of(2026, 11, day)
    private fun cell(date: LocalDate) = rule.onNodeWithContentDescription(date.format(formatter))
    private fun header(month: YearMonth) =
        rule.onNodeWithContentDescription(CalendarLogic.monthTitle(month, locale) + ", Choose month")

    @Test
    fun singleTapReportsDate() {
        var last: CalendarMode? = null
        rule.setContent {
            PreviewTheme(false) { CalendarPicker(CalendarMode.Single(nov(10)), { last = it }, maxDate = maxDate) }
        }
        cell(nov(12)).performClick()
        rule.waitForIdle()
        assertEquals(CalendarMode.Single(nov(12)), last)
    }

    @Test
    fun rangeTwoTaps() {
        var mode by mutableStateOf<CalendarMode>(CalendarMode.Range(nov(10), null))
        rule.setContent { PreviewTheme(false) { CalendarPicker(mode, { mode = it }, maxDate = maxDate) } }
        cell(nov(14)).performClick()
        rule.waitForIdle()
        assertEquals(CalendarMode.Range(nov(10), nov(14)), mode)
        cell(nov(10)).assertIsSelected()
        cell(nov(14)).assertIsSelected()
        cell(nov(12)).assertIsNotSelected()
    }

    @Test
    fun futureDayDisabled() {
        var last: CalendarMode? = null
        rule.setContent {
            PreviewTheme(false) { CalendarPicker(CalendarMode.Single(nov(10)), { last = it }, maxDate = maxDate) }
        }
        cell(nov(26)).assertIsNotEnabled()
        cell(nov(26)).performClick()
        rule.waitForIdle()
        assertNull(last)
    }

    @Test
    fun nextDisabledAtMaxMonth() {
        rule.setContent {
            PreviewTheme(false) { CalendarPicker(CalendarMode.Single(nov(10)), {}, maxDate = maxDate) }
        }
        rule.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous month").assertIsEnabled().performClick()
        rule.waitForIdle()
        header(YearMonth.of(2026, 10)).assertExists()
    }

    @Test
    fun monthGridRoundTrip() {
        rule.setContent {
            PreviewTheme(false) { CalendarPicker(CalendarMode.Single(nov(10)), {}, maxDate = maxDate) }
        }
        header(YearMonth.of(2026, 11)).performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Next year").assertIsNotEnabled()
        rule.onNodeWithText(shortMonth(Month.DECEMBER)).assertIsNotEnabled()
        rule.onNodeWithText(shortMonth(Month.MARCH)).performClick()
        rule.waitForIdle()
        header(YearMonth.of(2026, 3)).assertExists()
        cell(LocalDate.of(2026, 3, 1)).assertExists()
    }

    @Test
    fun followsExternalDateChange() {
        var mode by mutableStateOf<CalendarMode>(CalendarMode.Single(nov(10)))
        rule.setContent { PreviewTheme(false) { CalendarPicker(mode, { mode = it }, maxDate = maxDate) } }
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.waitForIdle()
        header(YearMonth.of(2026, 10)).assertExists()
        mode = CalendarMode.Single(nov(20))
        rule.waitForIdle()
        header(YearMonth.of(2026, 11)).assertExists()
        cell(nov(20)).assertIsSelected()
    }

    private fun shortMonth(month: Month) =
        month.getDisplayName(TextStyle.SHORT_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
}
