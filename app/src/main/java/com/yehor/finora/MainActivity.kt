package com.yehor.finora

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import com.yehor.finora.data.settings.LocaleResolution
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.yehor.finora.data.capture.AppScreen
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.ui.navigation.FinoraShell
import com.yehor.finora.ui.payments.PaymentLinks
import com.yehor.finora.ui.security.AppLockGate
import com.yehor.finora.ui.settings.SettingsViewModel
import com.yehor.finora.ui.update.UpdatePrompt
import com.yehor.finora.designsystem.theme.FinoraTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appLock: AppLockRepository

    @Inject
    lateinit var paymentLinks: PaymentLinks

    @Inject
    lateinit var appScreen: AppScreen

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleResolution.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        appScreen.started = true
        appLock.onForeground()
        // Before the first frame: the lock's own window needs one more to appear.
        showContent(!appLock.locked.value)
        // Re-check staleness when the app returns to the foreground.
        val app = application as FinoraApp
        app.rates.requestRefresh()
        app.recurring.requestGenerate()
    }

    override fun onStop() {
        appScreen.started = false
        // A rotation is not leaving the app.
        if (!isChangingConfigurations) appLock.onBackground()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        paymentLinks.onIntent(intent)
    }

    private fun showContent(visible: Boolean) {
        findViewById<View>(android.R.id.content).visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only when it starts: a rotation has the same intent and must not open the form again.
        if (savedInstanceState == null) paymentLinks.onIntent(intent)
        lifecycleScope.launch { appLock.locked.collect { showContent(!it) } }
        // With the lock on, the list of recent apps shows no amounts either.
        lifecycleScope.launch { appLock.enabled.collect { setRecentsScreenshotEnabled(!it) } }
        val style = startStyle(intent.getStringExtra(STYLE_EXTRA), BuildConfig.STYLE_TRIAL)
        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val state by settingsViewModel.state.collectAsStateWithLifecycle()
            FinoraTheme(style, themeMode = state.themeMode) {
                AppLockGate {
                    FinoraShell()
                    UpdatePrompt()
                }
            }
        }
    }
}

/** The name of a [StyleId] in the intent that starts a trial build. */
private const val STYLE_EXTRA = "style"

/** The look the app starts in: in a [trial] build the one that is named, if there is such a one. */
internal fun startStyle(name: String?, trial: Boolean): StyleId =
    StyleId.entries.find { trial && it.name == name } ?: StyleId.FINORA
