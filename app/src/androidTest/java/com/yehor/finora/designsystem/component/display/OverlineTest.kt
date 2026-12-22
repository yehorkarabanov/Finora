package com.yehor.finora.designsystem.component.display

import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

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
}
