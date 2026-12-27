package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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

    /** Hidden, it is out of the way, also for what lies under it: a tab of the bar, a row of the list. */
    @Test
    fun aHiddenAddButtonLetsTheTapThrough() {
        var under = 0
        var mode by mutableStateOf(FabMode.EXTENDED)
        rule.setContent {
            PreviewTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { under++ })
                    // As high as in the app, over the bar it slides down behind.
                    AddFab(mode, expanded = false, onToggle = { toggles++ }, label = "Add", speedDial = null, Modifier.padding(bottom = 96.dp))
                }
            }
        }
        rule.runOnIdle { mode = FabMode.HIDDEN }
        val place = rule.onNodeWithContentDescription("Add").fetchSemanticsNode().boundsInRoot.center
        rule.onNode(isRoot()).performTouchInput { click(place) }
        assertEquals(1, under)
        assertEquals(0, toggles)
    }
}
