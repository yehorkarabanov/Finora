package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraNavBarTest {

    @get:Rule
    val rule = createComposeRule()

    private val ru = listOf("Обзор", "Транзакции", "Счета", "Статистика").map {
        NavBarItem(it, AppIcons.NavDashboard, AppIcons.NavDashboardSelected)
    }

    @Test
    fun everyTabShowsItsLabel() {
        rule.setContent { PreviewTheme(dark = false) { FinoraNavBar(ru, selectedIndex = 0, onSelect = {}) } }
        ru.forEach { rule.onNodeWithText(it.label).assertIsDisplayed() }
    }

    @Test
    fun longLabelsKeepTheBarAt56dp() {
        var insetBottom = 0.dp
        rule.setContent {
            insetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            PreviewTheme(dark = false) {
                Box(Modifier.width(360.dp)) {
                    FinoraNavBar(ru, 0, {}, Modifier.testTag("bar"))
                }
            }
        }
        // The tagged node includes the 16dp bottom margin and the system navigation-bar inset.
        rule.onNodeWithTag("bar").assertHeightIsEqualTo(56.dp + FinoraSpacing.lg + insetBottom)
    }

    @Test
    fun inactiveLabelIsReadOnce() {
        rule.setContent { PreviewTheme(dark = false) { FinoraNavBar(ru, 0, {}) } }
        rule.onAllNodesWithText("Счета").assertCountEquals(1)
        rule.onAllNodesWithContentDescription("Счета").assertCountEquals(0)
    }

    @Test
    fun longPressReportsTheIndex() {
        val longs = mutableListOf<Int>()
        val taps = mutableListOf<Int>()
        rule.setContent {
            PreviewTheme(dark = false) {
                FinoraNavBar(ru, 0, onSelect = { taps += it }, onLongSelect = { longs += it })
            }
        }
        rule.onNodeWithText("Счета").performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(listOf(2), longs)
            assertEquals(emptyList<Int>(), taps)
        }
    }

    @Test
    fun tapStillSelects() {
        val taps = mutableListOf<Int>()
        rule.setContent {
            PreviewTheme(dark = false) { FinoraNavBar(ru, 0, onSelect = { taps += it }, onLongSelect = {}) }
        }
        rule.onNodeWithText("Счета").performClick()
        rule.runOnIdle { assertEquals(listOf(2), taps) }
    }

    @Test
    fun itemsKeepTabRoleAndSelection() {
        rule.setContent { PreviewTheme(dark = false) { FinoraNavBar(ru, 0, onSelect = {}) } }
        rule.onNodeWithText("Обзор")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
    }

    @Test
    fun longPressLabelIsAnnounced() {
        val items = ru.mapIndexed { i, it -> if (i == 1) it.copy(longClickLabel = "Найти") else it }
        rule.setContent {
            PreviewTheme(dark = false) { FinoraNavBar(items, 0, onSelect = {}, onLongSelect = {}) }
        }
        rule.onNodeWithText("Транзакции").assert(
            SemanticsMatcher("OnLongClick labelled Найти") {
                it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Найти"
            },
        )
    }
}
