package com.yehor.finora.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NAV_LABEL_TAG
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.barRoom
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.component.navigation.underBar
import com.yehor.finora.designsystem.icon.MaterialSymbols
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The bar of circles over a list, with what the shell puts on it. */
class CircleNavBarTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var bar: BarState
    private var selected by mutableIntStateOf(0)

    private fun items(vararg names: String) = names.map { NavBarItem(it, "Screen $it", MaterialSymbols.Dashboard.vector, MaterialSymbols.DashboardFilled.vector) }
    private val en = items("Home", "History", "Accounts", "Stats")
    private val ru = items("Обзор", "Операции", "Счета", "Отчёты")

    private fun show(items: List<NavBarItem> = en, rows: Int = 40, fontScale: Float = 1f, density: Float? = null, fab: Boolean = false) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(density ?: LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                bar = rememberBarState()
                Box(Modifier.requiredSize(360.dp, 640.dp).testTag("screen")) {
                    val clear = MaterialTheme.barRoom.content + if (fab) ShellFabClearance else 0.dp
                    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().underBar(bar, shown = true).testTag("list"), contentPadding = PaddingValues(bottom = clear)) {
                        items(rows) { Box(Modifier.fillMaxWidth().height(60.dp).testTag("row $it")) }
                    }
                    FinoraNavBar(items, selected, { selected = it }, Modifier.align(Alignment.BottomCenter).testTag("bar"), state = bar)
                    if (fab) AddFab(FabMode.COLLAPSED, expanded = false, {}, "Add", speedDial = null, bar = bar)
                    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = shellSnackbarBottom(fab)).size(200.dp, 48.dp).testTag("message"))
                }
            }
        }
    }

    private fun names() = rule.onAllNodesWithTag(NAV_LABEL_TAG, useUnmergedTree = true)

    private fun tab(name: String) = rule.onNodeWithContentDescription("Screen $name")

    private fun fold() {
        rule.onNodeWithTag("list").performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.3f) }
        rule.waitForIdle()
        assertTrue("folded", bar.folded)
    }

    @Test
    fun fourLabelsAreAlwaysThere() {
        // The density of a real phone: rounded to whole dp, letters come out wider.
        show(ru, density = 3f)
        names().assertCountEquals(4)
        ru.indices.forEach { index ->
            selected = index
            rule.waitForIdle()
            names().assertCountEquals(4)
        }
    }

    @Test
    fun atTwoTimesTheLabelsFitOrGo() {
        show(ru, fontScale = 2f)
        names().assertCountEquals(0)
        tab("Счета").performClick()
        tab("Счета").assertIsSelected()
    }

    @Test
    fun foldedItStillSaysItsNames() {
        show()
        fold()
        en.forEach { tab(it.label).assertIsDisplayed() }
    }

    @Test
    fun aTapOnAFoldedBarOpensTheTabAndUnfolds() {
        show()
        fold()
        tab("Accounts").performClick()
        tab("Accounts").assertIsSelected()
        rule.runOnIdle { assertFalse(bar.folded) }
    }

    @Test
    fun itUnfoldsOnTheWayUp() {
        show()
        fold()
        rule.onNodeWithTag("list").performTouchInput { swipeDown(startY = height * 0.4f, endY = height * 0.5f) }
        rule.runOnIdle { assertFalse(bar.folded) }
    }

    @Test
    fun aShortListNeverFolds() {
        show(rows = 3)
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        rule.runOnIdle { assertFalse(bar.folded) }
    }

    @Test
    fun nothingCoversTheLastRow() {
        show(fab = true)
        rule.onNodeWithTag("list").performScrollToIndex(39)
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        val row = rule.onNodeWithTag("row 39").getUnclippedBoundsInRoot()
        val button = rule.onNodeWithContentDescription("Add").getUnclippedBoundsInRoot()
        val message = rule.onNodeWithTag("message").getUnclippedBoundsInRoot()
        assertTrue("the button", row.bottom <= button.top)
        assertTrue("a message stands over the button", message.bottom <= button.top)
        assertTrue("and the button over the bar", button.bottom <= tab("Home").getUnclippedBoundsInRoot().top)
    }

    /** Whatever the system draws at the bottom, the names end above it, and 20dp over the edge at least. */
    @Test
    fun threeButtonNavigationHasRoom() {
        var inset = 0.dp
        rule.setContent {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(Modifier.requiredSize(360.dp, 640.dp).testTag("screen")) { FinoraNavBar(en, 0, {}, Modifier.align(Alignment.BottomCenter)) }
            }
        }
        val edge = rule.onNodeWithTag("screen").getUnclippedBoundsInRoot().bottom
        assertEquals(maxOf(inset, 20.dp).value, (edge - tab("Home").getUnclippedBoundsInRoot().bottom).value, 0.5f)
    }
}
