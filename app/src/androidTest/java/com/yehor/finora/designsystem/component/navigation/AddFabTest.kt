package com.yehor.finora.designsystem.component.navigation

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddFabTest {

    @get:Rule
    val rule = createComposeRule()

    private var toggles = 0
    private var longClicks = 0

    private fun show(expanded: Boolean = false, onLongClick: (() -> Unit)? = { longClicks++ }, longClickLabel: String? = null) {
        rule.setContent {
            PreviewTheme(dark = false) {
                AddFab(
                    mode = FabMode.EXTENDED,
                    expanded = expanded,
                    onToggle = { toggles++ },
                    label = "Add",
                    speedDial = listOf(SpeedDialItem("Expense", AppIcons.Remove) {}),
                    onLongClick = onLongClick,
                    longClickLabel = longClickLabel,
                )
            }
        }
    }

    @Test
    fun longPressCallsOnLongClick() {
        show()
        rule.onNodeWithText("Add").performTouchInput { longClick() }
        assertEquals(1, longClicks)
        assertEquals(0, toggles)
    }

    @Test
    fun tapStillToggles() {
        show()
        rule.onNodeWithText("Add").performClick()
        assertEquals(1, toggles)
        assertEquals(0, longClicks)
    }

    @Test
    fun longPressWithoutHandlerActsAsTap() {
        show(onLongClick = null)
        rule.onNodeWithText("Add").performTouchInput { longClick() }
        assertEquals(1, toggles)
    }

    @Test
    fun longPressWhileOpenClosesTheDial() {
        show(expanded = true)
        rule.onNodeWithContentDescription("Add").performTouchInput { longClick() }
        assertEquals(1, toggles)
        assertEquals(0, longClicks)
    }

    @Test
    fun longClickLabelIsAnnounced() {
        show(longClickLabel = "Repeat")
        rule.onNodeWithText("Add").assert(
            SemanticsMatcher("long click label") { it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Repeat" },
        )
    }
}
