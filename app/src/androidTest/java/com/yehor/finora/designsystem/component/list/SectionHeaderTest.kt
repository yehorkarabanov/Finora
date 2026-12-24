package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.analytics.StatsSectionTitle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SectionHeaderTest {
    @get:Rule
    val rule = createComposeRule()

    private var opened = 0
    private var rowTaps = 0

    private fun show(scale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Column(Modifier.padding(FinoraSpacing.huge)) { content() }
            }
        }
    }

    private fun height(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().height.value

    private fun assertLinksAddNoHeight(scale: Float) {
        show(scale) {
            SectionHeader("Debts", Modifier.testTag("plain"))
            SectionHeader("Debts", Modifier.testTag("link"), actionLabel = "All", onAction = {})
            StatsSectionTitle("Tags", Modifier.testTag("stats plain"))
            StatsSectionTitle("Tags", Modifier.testTag("stats link"), link = "All", onLink = {})
        }
        assertEquals(height("plain"), height("link"), 0.5f)
        assertEquals(height("stats plain"), height("stats link"), 0.5f)
    }

    @Test
    fun aLinkDoesNotMoveWhatIsAroundTheTitle() = assertLinksAddNoHeight(1f)

    @Test
    fun aLinkDoesNotMoveItAt200PercentEither() = assertLinksAddNoHeight(2f)

    @Test
    fun whatATitleIsAboutStandsRightUnderIt() {
        show {
            TitledSection("Debts", actionLabel = "All", onAction = {}) {
                Text("Denys")
                Text("Anna")
            }
        }
        fun bounds(text: String) = rule.onNodeWithText(text).getUnclippedBoundsInRoot()
        assertEquals(8f, (bounds("Denys").top - bounds("DEBTS").bottom).value, 0.5f)
        assertEquals(8f, (bounds("Anna").top - bounds("Denys").bottom).value, 0.5f)
    }

    @Test
    fun theWholeTargetOfTheLinkIsTheLink() {
        show {
            SectionHeader("Debts", actionLabel = "All", onAction = { opened++ })
            GroupedCard(Modifier.fillMaxWidth()) {
                ListRow(icon = {}, title = "Denys", subtitle = null, trailing = {}, onClick = { rowTaps++ })
            }
        }
        rule.onNodeWithText("All").assertHeightIsAtLeast(48.dp).performTouchInput {
            click(Offset(centerX, top + 1.dp.toPx()))
            click(Offset(centerX, bottom - 1.dp.toPx()))
        }
        rule.runOnIdle { assertEquals(2 to 0, opened to rowTaps) }
    }
}
