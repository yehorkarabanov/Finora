package com.yehor.finora.designsystem.component.display

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlineTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun uppercasesWithTheAppLocale() {
        val turkish = Configuration().apply { setLocale(Locale.forLanguageTag("tr")) }
        rule.setContent {
            CompositionLocalProvider(LocalConfiguration provides turkish) {
                PreviewTheme(dark = false) { Overline("istanbul") }
            }
        }
        rule.onNodeWithText("İSTANBUL").assertIsDisplayed()
    }

    @Test
    fun headingIsAnnouncedOnlyWhenAsked() {
        rule.setContent {
            PreviewTheme(dark = false) {
                Overline("plain")
                Overline("title", heading = true)
            }
        }
        val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        rule.onNodeWithText("TITLE").assert(isHeading)
        rule.onNodeWithText("PLAIN").assert(!isHeading)
    }

    /** The second style has no small caps. A title is in the text colour, the label of a figure in the quieter one. */
    @Test
    fun theSecondStyleWritesOrdinaryTitles() {
        var text = Color.Unspecified
        var quiet = Color.Unspecified
        rule.setContent {
            PreviewTheme(dark = true, StyleId.NOTHING) {
                text = MaterialTheme.colorScheme.onSurface
                quiet = MaterialTheme.colorScheme.onSurfaceVariant
                Overline("Upcoming")
                Overline("Spent", quiet = true)
            }
        }
        assertEquals(text, colorOf("Upcoming"))
        assertEquals(quiet, colorOf("Spent"))
    }

    @Test
    fun finoraKeepsSmallCaps() {
        var quiet = Color.Unspecified
        rule.setContent {
            PreviewTheme(dark = true, StyleId.FINORA) {
                quiet = MaterialTheme.colorScheme.onSurfaceVariant
                Overline("Upcoming")
            }
        }
        assertEquals(quiet, colorOf("UPCOMING"))
    }

    private fun colorOf(text: String): Color {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single().layoutInput.style.color
    }
}
