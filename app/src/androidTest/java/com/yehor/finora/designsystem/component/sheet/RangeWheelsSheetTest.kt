package com.yehor.finora.designsystem.component.sheet

import androidx.compose.ui.test.assertIsDisplayed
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
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

class RangeWheelsSheetTest {
    @get:Rule val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]
    private val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    private val today = LocalDate.of(2026, 11, 10)
    private val november = YearMonth.of(2026, 11)

    private fun nov(day: Int) = LocalDate.of(2026, 11, day)
    private fun cell(date: LocalDate) = rule.onNodeWithContentDescription(date.format(formatter))
    private fun applyText(days: Int) =
        context.getString(R.string.date_range_apply, context.resources.getQuantityString(R.plurals.date_range_days, days, days))

    private fun setContent(initial: DateRangeResult, showExactDates: Boolean, onConfirm: (DateRangeResult) -> Unit = {}) {
        rule.setContent {
            PreviewTheme(false) {
                RangeWheelsContent(
                    initial = initial,
                    today = today,
                    earliest = null,
                    quickOptions = emptyList(),
                    onConfirm = onConfirm,
                    showExactDates = showExactDates,
                )
            }
        }
    }

    @Test
    fun noExactDatesByDefault() {
        setContent(DateRangeResult.Months(november, november), showExactDates = false)
        rule.onNodeWithText(context.getString(R.string.range_exact_dates)).assertDoesNotExist()
    }

    @Test
    fun exactDatesConfirmsDays() {
        var result: DateRangeResult? = null
        setContent(DateRangeResult.Months(november, november), showExactDates = true) { result = it }
        rule.onNodeWithText(context.getString(R.string.range_exact_dates)).performClick()
        rule.waitForIdle()
        cell(nov(3)).performClick()
        cell(nov(5)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(applyText(3)).performClick()
        rule.waitForIdle()
        assertEquals(DateRangeResult.Days(nov(3), nov(5)), result)
    }

    @Test
    fun partialRangeOpensInCalendar() {
        var result: DateRangeResult? = null
        setContent(DateRangeResult.Days(nov(3), nov(9)), showExactDates = true) { result = it }
        rule.onNodeWithText(context.getString(R.string.range_by_months)).assertIsDisplayed().performClick()
        rule.waitForIdle()
        val label = Month.NOVEMBER.getDisplayName(TextStyle.SHORT, locale) + " 2026"
        rule.onNodeWithText(context.getString(R.string.range_show_one, label)).performClick()
        rule.waitForIdle()
        assertEquals(DateRangeResult.Months(november, november), result)
    }

    @Test
    fun startOnlyDisablesApply() {
        setContent(DateRangeResult.Days(nov(3), nov(9)), showExactDates = true)
        cell(nov(3)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(context.getString(R.string.calendar_choose_end)).assertIsNotEnabled()
    }
}
