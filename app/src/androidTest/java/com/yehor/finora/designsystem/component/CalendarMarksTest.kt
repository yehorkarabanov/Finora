package com.yehor.finora.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.CalendarMode
import com.yehor.finora.designsystem.component.input.CalendarPicker
import com.yehor.finora.designsystem.component.input.DayMarks
import com.yehor.finora.designsystem.component.input.LocalDayMarks
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Dots under the days that cost something. */
@RunWith(AndroidJUnit4::class)
class CalendarMarksTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.of(2026, 12, 27)
    private var picked by mutableStateOf(today)
    private val asked = mutableListOf<YearMonth>()

    /** The fifth day of every month. */
    private val fifth = DayMarks { month ->
        asked += month
        mapOf(month.atDay(5) to 1f)
    }

    private fun name(date: LocalDate): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(context.resources.configuration.locales[0]))

    private fun spent(date: LocalDate) = context.getString(R.string.calendar_day_spending, name(date))

    @Composable
    private fun Calendar() = CalendarPicker(CalendarMode.Single(picked), { picked = (it as CalendarMode.Single).date }, today = today)

    private fun show(style: StyleId, marks: DayMarks?) = rule.setContent {
        PreviewTheme(dark = true, style = style) { CompositionLocalProvider(LocalDayMarks provides marks) { Calendar() } }
    }

    /** Nothing waits for the marks. */
    @Test
    fun aDayOpensAtOnceWithoutMarks() {
        show(StyleId.NOTHING, marks = DayMarks { emptyMap() })
        rule.onNodeWithContentDescription(name(LocalDate.of(2026, 12, 5))).assertIsDisplayed().performClick()
        assertEquals(LocalDate.of(2026, 12, 5), picked)
    }

    @Test
    fun marksFollowTheMonth() {
        show(StyleId.NOTHING, fifth)
        rule.onNodeWithContentDescription(spent(LocalDate.of(2026, 12, 5))).assertIsDisplayed()
        rule.onNodeWithContentDescription(name(LocalDate.of(2026, 12, 6))).assertIsDisplayed()
        rule.onNodeWithContentDescription(context.getString(R.string.calendar_prev_month)).performClick()
        rule.onNodeWithContentDescription(spent(LocalDate.of(2026, 11, 5))).assertIsDisplayed()
    }

    @Test
    fun nothingChangesInFinora() {
        var marks by mutableStateOf<DayMarks?>(null)
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.FINORA) { CompositionLocalProvider(LocalDayMarks provides marks) { Calendar() } }
        }
        fun days() = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.ContentDescription) to it.size }
        val before = days()
        rule.runOnIdle { marks = fifth }
        assertEquals(before, days())
        assertEquals("not even asked for", emptyList<YearMonth>(), asked)
        rule.onNode(hasContentDescription(spent(LocalDate.of(2026, 12, 5)))).assertDoesNotExist()
    }
}
