package com.yehor.finora.ui.guide

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.LocalNoraPersonality
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.settings.StyleSwitcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The first screen anyone sees: its ways on have to be in sight on any phone, whatever the size of the text. */
private const val STYLES = "styles"

@RunWith(AndroidJUnit4::class)
class GuideWelcomeTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var end: WelcomeEnd? = null
    private var chosen by mutableStateOf(NoraPersonality.CLASSIC)
    private var look by mutableStateOf(StyleId.FINORA)

    private fun text(id: Int) = context.getString(id)

    private fun show(size: DpSize, fontScale: Float, style: StyleId = StyleId.FINORA) {
        look = style
        rule.setContent {
            PreviewTheme(dark = true, style = look) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalNoraPersonality provides chosen,
                ) {
                    Box(Modifier.requiredSize(size)) {
                        GuideWelcome(WelcomeState.SHOWN, onEnd = { end = it }, onChoosePersonality = { chosen = it }) {
                            Box(Modifier.testTag(STYLES)) { StyleSwitcher(look) { look = it } }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aSmallPhoneWithLargeTextShowsEveryButton() = everyButtonIsThere(StyleId.FINORA)

    /** The arch and the name in dots take room too. */
    @Test
    fun soItDoesInTheOtherLook() = everyButtonIsThere(StyleId.NOTHING)

    private fun everyButtonIsThere(style: StyleId) {
        show(DpSize(320.dp, 600.dp), fontScale = 2f, style)
        rule.onNodeWithText(text(R.string.guide_welcome_show)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.guide_welcome_skip)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.guide_welcome_show)).performClick()
        // Who she is can be chosen here, and need not be.
        rule.onNodeWithText(text(R.string.nora_name_tsundere)).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(NoraPersonality.TSUNDERE, chosen) }
        // So can the look of the app, and the page is the same one afterwards.
        val (other, name) = if (style == StyleId.FINORA) {
            StyleId.NOTHING to "${text(R.string.settings_style_second)}, ${text(R.string.settings_style_beta)}"
        } else {
            StyleId.FINORA to text(R.string.settings_style_first)
        }
        // The page up to the switch, then the switch sideways: with large text it is wider than the phone.
        rule.onNodeWithTag(STYLES).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription(name).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(other, look) }
        rule.onNodeWithText(text(R.string.guide_next)).assertIsDisplayed().performClick()
        // Leaving the story early still leads to the first account.
        rule.onNodeWithContentDescription(text(R.string.guide_welcome_skip)).performClick()
        rule.onNodeWithText(text(R.string.guide_welcome_restore)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.guide_welcome_look_around)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.accounts_add)).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(WelcomeEnd.ADD_ACCOUNT, end) }
    }

    @Test
    fun aPhoneOnItsSideShowsTheButtonsBesideNora() {
        show(DpSize(600.dp, 320.dp), fontScale = 1f)
        rule.onNodeWithText(text(R.string.guide_welcome_show)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.guide_welcome_skip)).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(WelcomeEnd.LOOK_AROUND, end) }
    }

    @Test
    fun theNextTopicSaysSo() {
        val seen = setOf(GuideTopic.shown.first())
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                GuideContent(seen, onBack = {}, onOpenTopic = {}, onChoosePersonality = {}, offersOn = true, onOffersChange = {})
            }
        }
        val next = context.getString(GuideTopic.shown[1].chapter.title)
        rule.onNode(hasText(next)).assertContentDescriptionEquals(text(R.string.guide_topic_next))
        rule.onAllNodes(hasContentDescription(text(R.string.guide_topic_next))).assertCountEquals(1)
    }
}
