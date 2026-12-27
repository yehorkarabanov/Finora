package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.ui.accounts.ValuationCardState
import com.yehor.finora.ui.accounts.ValuationNotes
import com.yehor.finora.ui.analytics.ConversionInfo
import com.yehor.finora.ui.analytics.ConversionNote
import com.yehor.finora.ui.data.CloudBackupContent
import com.yehor.finora.ui.data.CloudBackupUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Small red letters are hard to read on the folds of a page: a warning that stands there is written in the colour of text. */
class ErrorsOnPageTest {

    @get:Rule
    val rule = createComposeRule()

    private val usd = Currency("USD", 2, "$", "US Dollar")

    @Test
    fun oldRatesAndTooLargeAmounts() = check(R.string.analytics_note_overflow, "Rates") {
        ConversionNote(ConversionInfo(converted = true, outdated = true, oldestFetchedAt = 0L, excluded = emptyList(), overflowed = true), CurrencyScope.Display(usd))
    }

    @Test
    fun oldRatesUnderTheTotalOfAccounts() = check(null, "Rates") {
        ValuationNotes(ValuationCardState(Estimate(100, usd, EstimateBasis(usesConversion = true, hasOutdatedRate = true)), excluded = emptyList(), oldestFetchedAt = 0L))
    }

    @Test
    fun aBackupThatDoesNotFit() = check(R.string.cloud_backup_too_large_help, null) {
        CloudBackupContent(CloudBackupUiState(CloudBackupStatus(enabled = true, tooLarge = true)), asTile = true, {}, {})
    }

    private fun check(whole: Int?, part: String?, content: @Composable () -> Unit) {
        rule.setContent { PreviewTheme(dark = true, style = StyleId.NOTHING) { Column { content() } } }
        whole?.let { assertNotRed(rule.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(it))) }
        part?.let { assertNotRed(rule.onNodeWithText(it, substring = true)) }
    }

    private fun assertNotRed(node: SemanticsNodeInteraction) {
        val pixels = node.captureToImage().toPixelMap()
        val red = (0 until pixels.width).sumOf { x -> (0 until pixels.height).count { y -> pixels[x, y].let { it.red - it.blue > 0.15f } } }
        assertEquals(0, red)
    }
}
