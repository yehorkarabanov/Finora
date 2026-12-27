package com.yehor.finora.ui.security

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.data.security.AppLockStore
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLockGateTest {

    @get:Rule
    val rule = createComposeRule()

    private var now = 0L
    private var asked = 0
    private var pass: () -> Unit = {}

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val lockedTitle = context.getString(R.string.app_lock_locked_title)
    private val unlock = context.getString(R.string.app_lock_unlock)

    private fun show(enabled: Boolean, style: StyleId = StyleId.FINORA): AppLockRepository {
        val store = object : AppLockStore { override var enabled = enabled }
        val lock = AppLockRepository(store, { true }, { now })
        val viewModel = AppLockViewModel(lock)
        rule.setContent {
            PreviewTheme(dark = true, style = style) {
                AppLockGate(viewModel, authentication = { _, onPassed -> asked++; pass = onPassed }) {
                    var count by remember { mutableIntStateOf(0) }
                    Box(Modifier.fillMaxSize().background(Color.Black)) { Text("count $count", Modifier.clickable { count++ }) }
                }
            }
        }
        return lock
    }

    private fun AppLockRepository.leaveForAMinute() = rule.runOnIdle {
        onBackground()
        now += AppLockRepository.GRACE_MS
        onForeground()
    }

    @Test
    fun aColdStartShowsNoContentUntilTheCheckPasses() {
        show(enabled = true)
        rule.onNodeWithText(lockedTitle).assertIsDisplayed()
        rule.onNodeWithText("count 0").assertDoesNotExist()
        rule.runOnIdle { assertEquals("the phone's prompt comes by itself", 1, asked) }

        rule.runOnIdle { pass() }
        rule.onNodeWithText("count 0").assertIsDisplayed()
        rule.onNodeWithText(lockedTitle).assertDoesNotExist()
    }

    /** The padlock flies apart over an app that can be used; nothing of the app is there before it is unlocked. */
    @Test
    fun theOpeningPadlockIsNotInTheWay() = withAnimations(on = true) {
        show(enabled = true, StyleId.NOTHING)
        rule.onNodeWithText(lockedTitle).assertIsDisplayed()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithText("count 0").assertDoesNotExist()

        rule.mainClock.autoAdvance = false
        rule.runOnIdle { pass() }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText(lockedTitle).assertDoesNotExist()
        val opening = padlockPixels()
        assertTrue("the padlock is over the app", opening > 100)
        rule.onNodeWithText("count 0").performTouchInput { down(center); up() }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("count 1").assertIsDisplayed()
        assertEquals("the touch has ended it", 0, padlockPixels())
    }

    /** Light pixels in the middle of the window, where the test's content has none. */
    private fun padlockPixels(): Int {
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        return (pixels.height / 4 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels[x, y].let { it.alpha > 0.5f && it.red > 0.4f } } }
    }

    @Test
    fun theContentKeepsItsStateUnderTheLock() {
        val lock = show(enabled = false)
        rule.onNodeWithText("count 0").performClick()
        rule.runOnIdle { lock.setEnabled(true) }

        lock.leaveForAMinute()
        rule.onNodeWithText(lockedTitle).assertIsDisplayed()

        rule.runOnIdle { pass() }
        rule.onNodeWithText("count 1").assertIsDisplayed()
    }

    /** Two buttons' worth of state: a dialog that is open or not, and a file chooser that answers when told. */
    private var dialogs by mutableStateOf(emptySet<String>())
    private val picked = mutableListOf<Uri>()
    private var answer: (Uri) -> Unit = {}

    private fun showWithWindows(): AppLockRepository {
        val lock = AppLockRepository(object : AppLockStore { override var enabled = true }, { true }, { now })
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                answer = { dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(it)) }
            }
        }
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val viewModel = AppLockViewModel(lock)
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                PreviewTheme(dark = true) {
                    AppLockGate(viewModel, authentication = { _, onPassed -> pass = onPassed }) {
                        val chooser = rememberFileLauncher(ActivityResultContracts.OpenDocument()) { picked += it }
                        Text("choose", Modifier.clickable { chooser.launch(arrayOf("*/*")) })
                        dialogs.forEach { name -> key(name) { FinoraAlert(name, {}, {}, "OK") } }
                    }
                }
            }
        }
        rule.runOnIdle { pass() }
        return lock
    }

    @Test
    fun aDialogThatComesUnderTheLockWaitsForIt() {
        val lock = showWithWindows()
        rule.runOnIdle { dialogs = setOf("before") }
        rule.onNodeWithText("before").assertIsDisplayed()

        lock.leaveForAMinute()
        rule.runOnIdle { dialogs = setOf("before", "during") }
        rule.onNodeWithText(lockedTitle).assertIsDisplayed()
        rule.onNodeWithText("during").assertDoesNotExist()
        rule.onNodeWithText("before").assertExists("what was open stays below with its state")

        rule.runOnIdle { pass() }
        rule.onNodeWithText("during").assertIsDisplayed()
    }

    @Test
    fun aFileChosenWhileTheAppLockedIsUsedAfterUnlocking() {
        val lock = showWithWindows()
        rule.onNodeWithText("choose").performClick()
        lock.leaveForAMinute()
        val file = Uri.parse("content://files/backup.db")
        rule.runOnIdle { answer(file) }
        rule.runOnIdle { assertEquals("nothing happens behind the lock", emptyList<Uri>(), picked) }

        rule.runOnIdle { pass() }
        rule.runOnIdle { assertEquals(listOf(file), picked) }
    }

    @Test
    fun aCancelledPromptWaitsForTheButton() {
        show(enabled = true)
        rule.runOnIdle { assertEquals(1, asked) }
        rule.onNodeWithText(unlock).performClick()
        rule.runOnIdle { assertEquals(2, asked) }
    }
}
