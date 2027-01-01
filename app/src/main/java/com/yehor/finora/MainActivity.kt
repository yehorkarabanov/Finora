package com.yehor.finora

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.yehor.finora.data.capture.AppScreen
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.designsystem.motion.AnimationSpeed
import com.yehor.finora.designsystem.motion.LookChangeHost
import com.yehor.finora.designsystem.theme.FinoraTheme
import com.yehor.finora.domain.model.Animations
import com.yehor.finora.ui.navigation.FinoraShell
import com.yehor.finora.ui.payments.PaymentLinks
import com.yehor.finora.ui.security.AppLockGate
import com.yehor.finora.ui.settings.SettingsViewModel
import com.yehor.finora.ui.settings.StartLook
import com.yehor.finora.ui.update.UpdatePrompt
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appLock: AppLockRepository

    @Inject
    lateinit var paymentLinks: PaymentLinks

    @Inject
    lateinit var appScreen: AppScreen

    /** Reads the look the app is drawn in. */
    private val settings: SettingsViewModel by viewModels()
    private var waitedForLook by mutableStateOf(false)
    private var lookIsKnown = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleResolution.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        AnimationSpeed.readFrom(this)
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
        lifecycleScope.launch {
            delay(LOOK_WAIT_MS)
            waitedForLook = true
        }
        holdFirstFrame()
        AnimationSpeed.readFrom(this)
        // The composition of the window, and of everything that opens over it, runs at the speed the user wants.
        setContent(window.decorView.createLifecycleAwareWindowRecomposer(AnimationSpeed, lifecycle)) {
            val read by settings.look.collectAsStateWithLifecycle()
            val look = read ?: if (waitedForLook) StartLook() else null
            if (look != null) {
                SideEffect {
                    AnimationSpeed.isOff = look.shownAnimations == Animations.OFF
                    lookIsKnown = true
                }
                FinoraTheme(look.style, look.theme, look.shownAnimations) {
                    LookChangeHost {
                        AppLockGate {
                            FinoraShell()
                            UpdatePrompt()
                        }
                    }
                }
            }
        }
    }

    /** The phone's own start screen stays until the look is known, so the app is never seen in another one first. */
    private fun holdFirstFrame() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (lookIsKnown) content.viewTreeObserver.removeOnPreDrawListener(this)
                return lookIsKnown
            }
        })
    }
}

/** A store that does not answer in this time must not keep the app closed: it opens in the first look. */
private const val LOOK_WAIT_MS = 2_000L
