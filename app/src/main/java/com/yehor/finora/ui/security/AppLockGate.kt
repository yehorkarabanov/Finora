package com.yehor.finora.ui.security

import android.view.WindowManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.designsystem.component.dialog.LocalWindowCover
import com.yehor.finora.designsystem.component.display.LockNotice
import com.yehor.finora.designsystem.component.display.OpeningPadlock
import com.yehor.finora.designsystem.component.display.PadlockPlace
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.theme.PreviewTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class AppLockViewModel @Inject constructor(private val lock: AppLockRepository) : ViewModel() {

    val enabled: StateFlow<Boolean> = lock.enabled
    val locked: StateFlow<Boolean> = lock.locked

    /** The content was shown since the process started, so it has state worth keeping under the lock. */
    var opened = false
        private set

    private var asked = false

    fun canLock(): Boolean = lock.canLock()

    fun setEnabled(value: Boolean) = lock.setEnabled(value)

    fun onOpened() {
        opened = true
        asked = false
    }

    /** True once per lock: a prompt the user cancelled must not come back by itself, the button is there for that. */
    fun takeFirstAsk(): Boolean = !asked.also { asked = true }

    fun onPassed() = lock.onUnlocked()
}

/**
 * Shows [content], or the lock while the app is locked.
 *
 * At a cold start [content] is not composed until the first unlock. Later the lock is a window over everything, open
 * sheets and dialogs included, and [content] stays below with its state: an open form is still there after unlocking. A
 * sheet or dialog that would open meanwhile waits for that too ([LocalWindowCover]).
 */
@Composable
fun AppLockGate(
    viewModel: AppLockViewModel = hiltViewModel(),
    authentication: (title: String, onPassed: () -> Unit) -> Unit = rememberPhoneAuthentication()::ask,
    content: @Composable () -> Unit,
) {
    val locked by viewModel.locked.collectAsStateWithLifecycle()
    val padlock = remember { PadlockPlace() }
    if (!locked) SideEffect { viewModel.onOpened() }
    if (!locked || viewModel.opened) CompositionLocalProvider(LocalWindowCover provides viewModel.locked, content)
    if (locked) {
        val title = stringResource(R.string.app_lock_prompt_title)
        val ask = { authentication(title, viewModel::onPassed) }
        LifecycleResumeEffect(Unit) {
            if (viewModel.takeFirstAsk()) ask()
            onPauseOrDispose { }
        }
        LockWindow { LockScreen(padlock, onUnlock = ask) }
    } else {
        // The lock is gone and the app in use already; only the drawing of the padlock is left for a moment.
        OpeningPadlock(padlock)
    }
}

/** Back does nothing here: the way out is Home or the unlock button. */
@Composable
private fun LockWindow(content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            window ?: return@SideEffect
            // A fade-in would show what the lock is there to hide.
            window.setWindowAnimations(0)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightTheme
                isAppearanceLightNavigationBars = lightTheme
            }
        }
        content()
    }
}

@Composable
internal fun LockScreen(padlock: PadlockPlace = remember { PadlockPlace() }, onUnlock: () -> Unit) {
    Page(Modifier.fillMaxSize()) {
        LockNotice(
            title = stringResource(R.string.app_lock_locked_title),
            body = stringResource(R.string.app_lock_locked_body),
            actionLabel = stringResource(R.string.app_lock_unlock),
            onAction = onUnlock,
            padlock = padlock,
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun LockScreenLightPreview() {
    PreviewTheme(dark = false) { LockScreen {} }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun LockScreenDarkPreview() {
    PreviewTheme(dark = true) { LockScreen {} }
}
