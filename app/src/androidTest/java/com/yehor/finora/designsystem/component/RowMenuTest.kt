package com.yehor.finora.designsystem.component

import android.content.res.Configuration
import android.view.KeyEvent
import android.view.inspector.WindowInspector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The menu of a row in the look that lifts the row and shows its actions as tiles under it. */
@RunWith(AndroidJUnit4::class)
class RowMenuTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val more = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.action_more_options)
    private val labels = listOf("Операции", "Анализ", "Изменить", "Удалить")
    private val done = mutableListOf<String>()
    private val list = LazyListState()

    private val icon = ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f).build()
    private val actions = labels.map { MenuAction(it, icon, { done += it }, destructive = it == "Удалить") }

    @Composable
    private fun Rows() {
        LazyColumn(Modifier.fillMaxSize(), list) {
            items(ROWS) { i ->
                ListRow({ RoundIcon(AppIcons.Tag, MaterialTheme.colorScheme.primary) }, "Row $i", "28", { MoreMenuButton(actions) })
            }
        }
    }

    /** The size of the text is that of the activity: a dialog does not know what is overridden around it. */
    @Suppress("DEPRECATION")
    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit = { Rows() }) {
        rule.runOnUiThread {
            val resources = rule.activity.resources
            resources.updateConfiguration(Configuration(resources.configuration).apply { this.fontScale = fontScale }, resources.displayMetrics)
        }
        rule.setContent { PreviewTheme(dark = true, style = StyleId.NOTHING, content = content) }
    }

    private val inMenu = hasAnyAncestor(isDialog())
    private fun open(row: Int = 0) = rule.onAllNodes(hasContentDescription(more))[row].performClick()
    private fun tile(label: String) = rule.onNode(hasText(label) and inMenu)
    private fun menus() = rule.onAllNodes(isDialog()).fetchSemanticsNodes().size

    @Test
    fun aTileRunsItsActionOnce() {
        show()
        open()
        tile("Анализ").performTouchInput {
            click()
            click()
        }
        rule.waitForIdle()
        assertEquals(listOf("Анализ"), done)
        assertEquals(0, menus())
    }

    @Test
    fun aTapOutsideAndBackCloseIt() {
        show()
        open()
        rule.onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(centerX, bottom - 4f)) }
        rule.waitForIdle()
        assertEquals("a tap outside", 0, menus())
        open()
        assertEquals(1, menus())
        // A key goes to the window that has the focus.
        rule.waitUntil(5_000) { rule.runOnUiThread { WindowInspector.getGlobalWindowViews().last().hasWindowFocus() } }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { menus() == 0 }
        assertEquals(emptyList<String>(), done)
    }

    /** The last row of a full list with a large text: there is no room under it, so the whole group moves up. */
    @Test
    fun atTheBottomEverythingIsOnTheScreen() {
        show(fontScale = 2f)
        rule.runOnIdle { runBlocking { list.scrollToItem(ROWS - 1) } }
        val last = rule.onAllNodes(hasContentDescription(more)).fetchSemanticsNodes().size - 1
        open(last)
        rule.onNode(hasContentDescription("Row ${ROWS - 1}", substring = true) and inMenu).assertIsDisplayed()
        val screen = rule.onAllNodes(isRoot()).onLast().getBoundsInRoot().height
        labels.forEach {
            tile(it).assertIsDisplayed()
            val bounds = tile(it).getBoundsInRoot()
            assertTrue("$it ends at ${bounds.bottom} of $screen", bounds.bottom <= screen)
        }
    }

    @Test
    fun noWordIsBroken() = wordsAreWhole(fontScale = 1f)

    @Test
    fun noWordIsBrokenInALargeText() = wordsAreWhole(fontScale = 2f)

    /** The longest labels there are, each a single word. */
    private fun wordsAreWhole(fontScale: Float) {
        val long = listOf("Дублировать", "Transactions", "Архивировать")
        show(fontScale) { Box { MoreMenuButton(long.map { MenuAction(it, icon, {}) }) } }
        open()
        long.forEach { label ->
            val lines = mutableListOf<TextLayoutResult>()
            rule.onNode(hasText(label) and inMenu).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
            assertEquals("$label at ${lines.single().layoutInput.density.fontScale}", 1, lines.single().lineCount)
            assertEquals(fontScale, lines.single().layoutInput.density.fontScale)
        }
    }

    @Test
    fun theListDoesNotMove() {
        show()
        rule.runOnIdle { runBlocking { list.scrollToItem(3, 20) } }
        val before = rule.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        open(1)
        assertEquals(before, rule.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset })
        tile("Изменить").performClick()
        assertEquals(before, rule.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset })
    }

    @Test
    fun aTopBarMenuHasNoRow() {
        show { Box { MoreMenuButton(actions) } }
        open()
        labels.forEach { tile(it).assertIsDisplayed() }
        rule.onNode(hasContentDescription("Row", substring = true) and inMenu).assertDoesNotExist()
    }

    /** What the row says is read first, then the actions in the order they are given. */
    @Test
    fun theRowIsReadBeforeTheActions() {
        show()
        open(1)
        val row = rule.onNode(hasContentDescription("Row 1", substring = true) and inMenu).getBoundsInRoot()
        val tops = labels.map { tile(it).getBoundsInRoot() }
        assertTrue(tops.all { it.top >= row.bottom })
        assertEquals("in the order they are given", tops.take(3).sortedWith(compareBy({ it.top }, { it.left })), tops.take(3))
        assertTrue("Delete is under them", tops.take(3).all { tops.last().top >= it.bottom })
    }

    private companion object {
        const val ROWS = 30
    }
}
