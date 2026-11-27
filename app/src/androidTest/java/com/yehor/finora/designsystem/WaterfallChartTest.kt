package com.yehor.finora.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.yehor.finora.designsystem.chart.WaterfallChart
import com.yehor.finora.designsystem.chart.WaterfallKind
import com.yehor.finora.designsystem.chart.WaterfallStep
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WaterfallChartTest {
    @get:Rule val rule = createComposeRule()

    @Test fun crossesZeroLaysOutAndExposesRows() {
        var clicked = false
        rule.setContent {
            PreviewTheme(dark = false) {
                WaterfallChart(
                    listOf(
                        WaterfallStep("Start", "-5,00", -500L, WaterfallKind.TOTAL, Color.Gray, Color.Black),
                        WaterfallStep("Income", "+10,00", 1000L, WaterfallKind.DELTA, Color.Green, Color.Green),
                        WaterfallStep("Expenses", "-2,00", -200L, WaterfallKind.DELTA, Color.Red, Color.Red),
                        WaterfallStep("End", "3,00", 300L, WaterfallKind.TOTAL, Color.Blue, Color.Black, true) { clicked = true },
                    ),
                )
            }
        }
        rule.onNodeWithContentDescription("Start, -5,00").assertIsDisplayed()
        rule.onNodeWithContentDescription("Income, +10,00").assertIsDisplayed()
        rule.onNodeWithContentDescription("Expenses, -2,00").assertIsDisplayed()
        rule.onNodeWithContentDescription("End, 3,00").performClick()
        assertTrue(clicked)
    }
}
