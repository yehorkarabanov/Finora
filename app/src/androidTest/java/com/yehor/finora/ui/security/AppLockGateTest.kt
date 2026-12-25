package com.yehor.finora.ui.security

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.data.security.AppLockStore
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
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

    private fun show(enabled: Boolean): AppLockRepository {
        val store = object : AppLockStore { override var enabled = enabled }
        val lock = AppLockRepository(store, { true }, { now })
        val viewModel = AppLockViewModel(lock)
        rule.setContent {
            PreviewTheme(dark = true) {
                AppLockGate(viewModel, authentication = { _, onPassed -> asked++; pass = onPassed }) {
                    var count by remember { mutableIntStateOf(0) }
                    Text("count $count", Modifier.clickable { count++ })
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

    @Test
    fun aCancelledPromptWaitsForTheButton() {
        show(enabled = true)
        rule.runOnIdle { assertEquals(1, asked) }
        rule.onNodeWithText(unlock).performClick()
        rule.runOnIdle { assertEquals(2, asked) }
    }
}
