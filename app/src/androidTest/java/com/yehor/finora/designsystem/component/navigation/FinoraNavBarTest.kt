package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.yehor.finora.designsystem.theme.PreviewTheme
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
        // The tagged node includes the 14dp bottom margin and the system navigation-bar inset.
        rule.onNodeWithTag("bar").assertHeightIsEqualTo(56.dp + 14.dp + insetBottom)
    }

    @Test
    fun inactiveLabelIsReadOnce() {
        rule.setContent { PreviewTheme(dark = false) { FinoraNavBar(ru, 0, {}) } }
        rule.onAllNodesWithText("Счета").assertCountEquals(1)
        rule.onAllNodesWithContentDescription("Счета").assertCountEquals(0)
    }
}
